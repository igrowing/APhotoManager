/*
 * Copyright (c) 2015-2020 by k3b.
 *
 * This file is part of AndroFotoFinder / #APhotoManager.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>
 */
 
package com.simplytools.simplyphotos.gallery.cursor;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CursorAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.simplytools.simplyphotos.AffUtils;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.ThumbNailUtils;
import com.simplytools.simplyphotos.imagedetail.HugeImageLoader;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.queries.MissingMediaCleaner;
import com.simplytools.simplyphotos.android.util.DBUtils;
import com.simplytools.simplyphotos.android.util.PhotoChangeNotifyer;
import com.simplytools.simplyphotos.android.util.VideoFrames;
import com.simplytools.simplyphotos.lib.gallery.GridZoom;
import com.simplytools.simplyphotos.lib.io.collections.SelectedFiles;
import com.simplytools.simplyphotos.lib.io.collections.SelectedItems;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesUtil;
import com.simplytools.simplyphotos.lib.tagDB.TagConverter;
import com.simplytools.simplyphotos.tagDB.TagSql;

/**
 * CursorAdapter that queries MediaStore.Images.Media.EXTERNAL_CONTENT_URI
 * for a GridViewItem (gridCell).
 *
* In android displaying an item with an image in a list or grid works like this (example):
* 
*     The grid needs to display item that is at position 35
*     The grid asks its adapter for a filled griditemview for the item that is at position 35
*     griditemview is either recycled from an old griditemview that is not visible any more or a new griditemview is created
*     each griditemview has a corresponding viewHolder with imageID and a bitmap-gui element
*     the image in the griditemview is initally loaded with a placeholder-image that will be visible until the imagload is complete.
*     the adapter initiates loading the image in the background (async-task) that gets the viewHolder with imageID.
*     when loading of the image in the background is finished the viewholder-gui element gets the loaded image.
* 
 * Created by k3b on 02.06.2015.
 */
public class GalleryCursorAdapter extends CursorAdapter implements PhotoChangeNotifyer.PhotoChangedListener {
    private static final int MAX_IMAGE_DIMENSION = HugeImageLoader.getMaxTextureSize();

    /**
     * Decode sizes, see {@link GridZoom#decodeSizeIndex}. A cell is a few hundred px, so decoding
     * at texture size made scrolling crawl; zoomed in to one column it is the screen width.
     */
    private static final int[] DECODE_SIZES = new int[]{512, 1024, 2048};

    /** index into {@link #DECODE_SIZES}; part of the cache key, so a zoom never shows a blurry cell */
    private int mDecodeSizeIndex = 0;

    /** @param cellWidthPx width of one grid cell, after a zoom or a rotation */
    public void setCellWidth(int cellWidthPx) {
        mDecodeSizeIndex = GridZoom.decodeSizeIndex(cellWidthPx, DECODE_SIZES);
    }

    private static long cacheKey(long imageId, int decodeSizeIndex) {
        return imageId * DECODE_SIZES.length + decodeSizeIndex;
    }

    /** decodes run off the ui thread so scrolling never waits for a jpeg */
    private static final java.util.concurrent.ExecutorService sDecodePool =
            java.util.concurrent.Executors.newFixedThreadPool(2);
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    /** true while the grid is being flung or dragged: no decodes are started */
    private volatile boolean mScrolling = false;

    public void setScrolling(boolean scrolling) {
        mScrolling = scrolling;
    }

    /** told to requery after entries whose file is gone were removed from the db */
    private PhotoChangeNotifyer.PhotoChangedListener mMissingMediaListener = null;

    public void setMissingMediaListener(PhotoChangeNotifyer.PhotoChangedListener listener) {
        mMissingMediaListener = listener;
    }

    /** decoded cells, so scrolling back over a photo does not decode it again */
    private static final LruCache<Long, Bitmap> sCellCache =
            new LruCache<Long, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 8 / 1024)) {
                @Override
                protected int sizeOf(Long key, Bitmap value) {
                    return Math.max(1, value.getByteCount() / 1024);
                }
            };

    // Identifies a particular Loader or a LoaderManager being used in this component
    protected final Activity mContext;
    protected final SelectedItems mSelectedItems;

    /** by image id: tags that changed after the cursor was loaded */
    private final Map<Long, List<String>> mChangedTags = new HashMap<>();

    // for debugging
    private static int id = 1;
    protected final String mDebugPrefix;

    // for debugging: counts how many cell elements were created
    protected StringBuffer mStatus = null;

    public GalleryCursorAdapter(final Activity context, SelectedItems selectedItems, String name) {
        super(context, null, false); // no cursor yet; no auto-requery
        mContext = context;
        mSelectedItems = selectedItems;

        mDebugPrefix = "GalleryCursorAdapter#" + (id++) + "@" + name + " ";
        Global.debugMemory(mDebugPrefix, "ctor");

        if (Global.debugEnabled) {
            Log.i(Global.LOG_CONTEXT, mDebugPrefix + "()");
        }
    }

    /**
     * Get the type of View that will be created by {@link #getView} for the specified item.
     *
     * @param position The position of the item within the adapter's data set whose view type we
     *                 want.
     * @return An integer representing the type of View. Two views should share the same type if one
     * can be converted to the other in {@link #getView}. Note: Integers must be in the
     * range 0 to {@link #getViewTypeCount} - 1. {@link #IGNORE_ITEM_VIEW_TYPE} can
     * also be returned.
     * @see #IGNORE_ITEM_VIEW_TYPE
     */
    @Override
    public int getItemViewType(int position) {
        return R.layout.grid_item_gallery;
    }

    /** create new empty gridview cell */
    @Override
    public View newView(Context context, Cursor cursor, ViewGroup parent) {
        View iView = View.inflate(context, R.layout.grid_item_gallery, null);
        GridCellViewHolder holder = new GridCellViewHolder(iView);
        iView.setTag(holder);

        // iView.setLayoutParams(new GridView.LayoutParams(200, 200));
        if (Global.debugEnabledViewItem) Log.i(Global.LOG_CONTEXT, mDebugPrefix + "newView " + holder);
        return iView;
    }

    @Override
    public Cursor swapCursor(Cursor newCursor) {
        mChangedTags.clear();
        return super.swapCursor(newCursor);
    }

    /** shows the tags of a photo without loading the whole gallery again */
    public void setTags(long imageID, List<String> tags) {
        mChangedTags.put(imageID, tags);
        notifyDataSetChanged();
    }

    private List<String> getTags(Cursor cursor, long imageID) {
        List<String> changed = mChangedTags.get(imageID);
        if (changed != null) return changed;
        return TagConverter.fromString(DBUtils.getString(cursor, TagSql.SQL_COL_EXT_TAGS, null));
    }

    /** load data from cursor-position into gridview cell */
    @Override
    public void bindView(View view, Context context, Cursor cursor) {
        final GridCellViewHolder holder = (GridCellViewHolder) view.getTag();

        long count = DBUtils.getLong(cursor, FotoSql.SQL_COL_COUNT, 0);
        boolean gps = !DBUtils.isNull(cursor,FotoSql.SQL_COL_GPS,true);

        // new col id for with since ver 0.6.3
        long imageSize = DBUtils.getLong(cursor, FotoSql.SQL_COL_WIDTH, 0);
        if (imageSize == 0) {
            // backward compatibility old col id for with before ver 0.6.3
            imageSize = DBUtils.getLong(cursor, FotoSql.SQL_COL_SIZE, 0);
        }

        holder.filter = DBUtils.getString(cursor, FotoSql.SQL_COL_WHERE_PARAM, null);

        String description = DBUtils.getString(cursor, FotoSql.SQL_COL_DISPLAY_TEXT, "");
        String uri = DBUtils.getString(cursor, FotoSql.SQL_COL_PATH, null);
        long imageID = DBUtils.getLong(cursor, FotoSql.SQL_COL_PK, 0);
        if (count > 1) description += " (" + count + ")";
        if (gps) description += "#";
        holder.description.setText(description);
        // photo rows have no count column; only group rows (albums/dates/places) keep a
        // label, so the file name no longer overlays every thumbnail
        holder.description.setVisibility((count > 0) ? View.VISIBLE : View.GONE);

        holder.icon.setVisibility(((mSelectedItems != null) && (mSelectedItems.contains(imageID))) ? View.VISIBLE : View.GONE);
        holder.imageID = imageID;
        holder.path = uri;
        // only photos have a star, not the groups (albums/dates/places)
        holder.star.setVisibility((count > 0) ? View.GONE : View.VISIBLE);
        holder.showTags(getTags(cursor, imageID));

        if (uri != null) {

            // Two tiers: the soft thumbnail appears immediately (disk cache, async) and
            // the real photo replaces it once decoding finished. While the user scrolls
            // or drags the fast-scroll handle no decode is started at all, because those
            // cells are never seen; the visible cells are rebound when scrolling stops.
            final int rotationAngle = PhotoPropertiesUtil.exifOrientationCode2RotationDegrees(
                    DBUtils.getInt(cursor, FotoSql.SQL_COL_ORIENTATION, 0),
                    DBUtils.getInt(cursor, FotoSql.SQL_COL_ORIENTATION, 0));

            final boolean isVideo = PhotoPropertiesUtil.isVideo(uri);
            holder.videoBadge.setVisibility(isVideo ? View.VISIBLE : View.GONE);

            final long cacheKey = cacheKey(imageID, mDecodeSizeIndex);
            final int decodeSize = DECODE_SIZES[mDecodeSizeIndex];
            Bitmap cached = sCellCache.get(cacheKey);
            if (cached != null) {
                holder.image.setRotation(rotationAngle);
                holder.image.setImageBitmap(cached);
            } else {
                holder.image.setRotation(0);
                if (isVideo) {
                    holder.image.setImageDrawable(null);
                } else {
                    ThumbNailUtils.getThumb(uri, holder.image);
                }

                if (!mScrolling) {
                    final long requestedId = imageID;
                    final String requestedPath = uri;
                    final GridCellViewHolder requestedHolder = holder;
                    final Context appContext = mContext.getApplicationContext();
                    final PhotoChangeNotifyer.PhotoChangedListener missingMediaListener = mMissingMediaListener;
                    try {
                        sDecodePool.execute(new Runnable() {
                            @Override
                            public void run() {
                                final Bitmap decoded = isVideo
                                        ? VideoFrames.loadFrame(requestedPath, decodeSize)
                                        : HugeImageLoader.loadImage(new File(requestedPath), decodeSize, decodeSize);
                                if (decoded == null) {
                                    // deleted by another app: drop the entry instead of a placeholder
                                    MissingMediaCleaner.onLoadFailed(appContext, requestedId,
                                            requestedPath, missingMediaListener);
                                    return;
                                }
                                sCellCache.put(cacheKey, decoded);
                                sUiHandler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        // the view may have been recycled meanwhile
                                        if (requestedHolder.imageID == requestedId) {
                                            requestedHolder.image.setRotation(rotationAngle);
                                            requestedHolder.image.setImageBitmap(decoded);
                                        }
                                    }
                                });
                            }
                        });
                    } catch (OutOfMemoryError err) {
                        // safety net only: the thumbnail stays visible
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        // pool shutting down: the thumbnail stays visible
                    }
                }
            }
            if (Global.debugEnabledViewItem)
                Log.i(Global.LOG_CONTEXT, mDebugPrefix + "bindView for " + holder);
        } else {
            Log.w(Global.LOG_CONTEXT, mDebugPrefix + "bindView for " + holder + ": no uri found in col " + FotoSql.SQL_COL_PATH);
        }
    }

    @Override
    public String toString() {
        return mDebugPrefix;
    }

    /** converts imageID to uri */
    public Uri getUri(long imageID) {
        return FotoSql.getUri(imageID);
    }

    /** data belonging to gridview element */
    static class GridCellViewHolder {
        /** used to create a debug-instance name. +=1 for every new instance */
        private static int lastInstanceNo = 0;
        private final String debugPrefix;

        final public ImageView image;
        final public ImageView icon;
        final public ImageView videoBadge;
        final public ImageView star;
        final public TextView description;

        /** onClick add this as sql-where-filter */
        public String filter;

        /** for delay loading */
        public long imageID = 0;

        /** for delay loading */
        public String url = null;

        /** full path of the photo */
        public String path = null;

        /** the user's tags of the photo, or null */
        public List<String> tags = null;

        GridCellViewHolder(View parent) {
            lastInstanceNo++;
            debugPrefix = "Holder@" + lastInstanceNo + "#";

            this.description = (TextView) parent.findViewById(R.id.text);
            this.image = (ImageView) parent.findViewById(R.id.image);
            this.icon = (ImageView) parent.findViewById(R.id.icon);
            this.videoBadge = (ImageView) parent.findViewById(R.id.video_badge);
            this.star = (ImageView) parent.findViewById(R.id.star);
        }

        /** the star is lit when the photo is a favorite or has any other tag of the user */
        void showTags(List<String> tags) {
            this.tags = tags;
            boolean lit = (tags != null) && !tags.isEmpty();
            star.setImageResource(lit ? R.drawable.ic_star_lit : R.drawable.ic_star_empty);
            star.setContentDescription(star.getContext().getString(lit ? R.string.star_lit : R.string.star_empty));
        }

        @Override
        public String toString() {
            return debugPrefix + this.imageID;
        }
    }

    public SelectedFiles createSelectedFiles(Context context, SelectedItems items) {
        return AffUtils.querySelectedFiles(context, items);
    }

    public String getFullFilePath(int position) {
        Cursor cursor = getCursorAt(position);
        return DBUtils.getString(cursor,FotoSql.SQL_COL_DISPLAY_TEXT, null);
    }

    /** internal helper. return null if position is not available */
    private Cursor getCursorAt(int position) {
        return (Cursor) getItem(position);
    }

    /** translates offset in adapter to id of image */
    public long getImageId(int position) {
        Cursor cursor = getCursorAt(position);
        return DBUtils.getLong(cursor, FotoSql.SQL_COL_PK, 0);
    }

    /**
     * PhotoChangeNotifyer.PhotoChangedListener
     **/
    @Override
    public void onNotifyPhotoChanged() {
        notifyDataSetChanged();
    }

}
