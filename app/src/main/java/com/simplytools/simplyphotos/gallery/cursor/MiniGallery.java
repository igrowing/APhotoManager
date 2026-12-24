/*
 * Copyright (c) 2026 by the SimplyPhoto authors.
 *
 * This file is part of SimplyPhoto.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.simplytools.simplyphotos.gallery.cursor;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.OperationCanceledException;
import android.util.Log;
import android.view.View;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.GridView;
import android.widget.TextView;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.android.util.PhotoChangeNotifyer;
import com.simplytools.simplyphotos.imagedetail.ImageDetailActivityViewPager;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.VISIBILITY;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.tagDB.TagSql;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Photos without toolbars, stars and selection, for the search screen: shows what a search text
 * finds. A tap opens the photo, and the other found photos are beside it.
 */
public class MiniGallery {
    /** so not every typed character starts a search */
    private static final int TYPING_DELAY_MS = 300;

    private final Activity mActivity;
    private final GridView mGrid;
    private final TextView mMessage;
    private final QueryParameter mAllPhotos;
    private final Runnable mScrollStarted;
    private final PhotosAdapter mAdapter;

    private final ExecutorService mWorker = Executors.newSingleThreadExecutor();
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mShowTyped = new Runnable() {
        @Override
        public void run() {
            show(mTypedText);
        }
    };

    private String mTypedText = null;
    /** the text of the last started search, or null */
    private String mText = null;
    /** the query of the photos that the grid shows */
    private QueryParameter mShownQuery = null;
    /** stops the running query, or null */
    private CancellationSignal mRunning = null;
    private long mUpdateId = 0;

    /**
     * @param message       is shown instead of the grid if there are no photos
     * @param allPhotos     what an empty text shows, in the order to show
     * @param scrollStarted is called when the user starts to scroll
     */
    public MiniGallery(Activity activity, GridView grid, TextView message, QueryParameter allPhotos,
                       Runnable scrollStarted) {
        mActivity = activity;
        mGrid = grid;
        mMessage = message;
        mAllPhotos = allPhotos;
        mScrollStarted = scrollStarted;
        mAdapter = new PhotosAdapter(activity);
        mAdapter.setMissingMediaListener(new PhotoChangeNotifyer.PhotoChangedListener() {
            @Override
            public void onNotifyPhotoChanged() {
                reload();
            }
        });
        grid.setAdapter(mAdapter);
        grid.setEmptyView(message);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                ImageDetailActivityViewPager.showActivity("search", mActivity, mAdapter.getUri(id), position,
                        mShownQuery, ImageDetailActivityViewPager.ACTIVITY_ID);
            }
        });
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
                boolean scrolling = (scrollState != SCROLL_STATE_IDLE);
                mAdapter.setScrolling(scrolling);
                // the cells that were passed by have only a soft thumbnail
                if (!scrolling) mGrid.invalidateViews();
                if (scrollState == SCROLL_STATE_TOUCH_SCROLL) mScrollStarted.run();
            }

            @Override
            public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                // only the start and the end of scrolling matter
            }
        });
    }

    /** Shows the photos of the text as soon as the user stops typing. */
    public void showWhenTyped(String text) {
        mTypedText = text;
        mUiHandler.removeCallbacks(mShowTyped);
        mUiHandler.postDelayed(mShowTyped, TYPING_DELAY_MS);
    }

    /** Shows the photos of the text from the first one on. */
    public void show(String text) {
        show(text, 0);
    }

    /** @param position the first photo to show */
    public void show(String text, int position) {
        String words = text.trim();
        if (!words.equals(mText)) {
            mText = words;
            load(position);
        }
    }

    /** the photos may have changed on another screen */
    public void reloadIfChanged() {
        if ((mText != null) && FotoSql.getMediaDBApi().mustRequery(mUpdateId)) reload();
    }

    private void reload() {
        load(AdapterView.INVALID_POSITION);
    }

    /** @param position the first photo to show, or INVALID_POSITION to stay there */
    private void load(final int position) {
        if (mWorker.isShutdown()) return;
        if (mRunning != null) mRunning.cancel();
        final CancellationSignal signal = new CancellationSignal();
        mRunning = signal;
        mUpdateId = FotoSql.getMediaDBApi().getCurrentUpdateId();
        final String text = mText;
        final QueryParameter query = createQuery(text);
        mWorker.execute(new Runnable() {
            @Override
            public void run() {
                Cursor cursor = null;
                String message = mActivity.getString(R.string.image_err_not_found_format, text.isEmpty() ? "*" : text);
                try {
                    signal.throwIfCanceled();
                    cursor = FotoSql.getMediaDBApi().createCursorForQuery(null, "mini gallery", query, null, signal);
                    // reads the first photos here and not on the ui thread
                    if (cursor != null) cursor.getCount();
                } catch (OperationCanceledException ex) {
                    // a newer text is searched for
                    if (cursor != null) cursor.close();
                    return;
                } catch (RuntimeException ex) {
                    Log.e(Global.LOG_CONTEXT, "cannot load the photos of the search: " + query.toSqlString(), ex);
                    if (cursor != null) cursor.close();
                    cursor = null;
                    message = mActivity.getString(R.string.global_err_sql_message_format, ex.getMessage(),
                            query.toSqlString());
                }
                postResult(signal, query, cursor, message, position);
            }
        });
    }

    private void postResult(final CancellationSignal signal, final QueryParameter query, final Cursor cursor,
                            final String message, final int position) {
        mUiHandler.post(new Runnable() {
            @Override
            public void run() {
                if (mRunning != signal) {
                    if (cursor != null) cursor.close();
                    return;
                }
                mRunning = null;
                mShownQuery = query;
                mMessage.setText(message);
                mAdapter.changeCursor(cursor);
                if (position != AdapterView.INVALID_POSITION) mGrid.setSelection(position);
            }
        });
    }

    private QueryParameter createQuery(String text) {
        QueryParameter query = new QueryParameter(mAllPhotos);
        TagSql.addFilterAny(query, text);
        query.replaceFrom(FotoSql.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE.toString());
        return FotoSql.setWhereVisibility(query, VISIBILITY.DEFAULT);
    }

    /** Frees the photos. Nothing can be shown afterwards. */
    public void close() {
        mUiHandler.removeCallbacks(mShowTyped);
        if (mRunning != null) mRunning.cancel();
        mRunning = null;
        mWorker.shutdown();
        mAdapter.changeCursor(null);
    }

    private static class PhotosAdapter extends GalleryCursorAdapter {
        PhotosAdapter(Activity context) {
            super(context, null, "mini");
        }

        @Override
        public void bindView(View view, Context context, Cursor cursor) {
            super.bindView(view, context, cursor);
            ((GridCellViewHolder) view.getTag()).star.setVisibility(View.GONE);
        }
    }
}
