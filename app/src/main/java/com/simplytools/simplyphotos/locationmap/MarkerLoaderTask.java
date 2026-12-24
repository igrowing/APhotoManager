/*
 * Copyright (c) 2015-2019 by k3b.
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
 
package com.simplytools.simplyphotos.locationmap;

import android.app.Activity;
import android.database.Cursor;
import android.graphics.drawable.BitmapDrawable;
import android.os.AsyncTask;
import android.util.Log;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.DefaultOverlayManager;
import org.osmdroid.views.overlay.OverlayManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.android.osmdroid.ClickableIconOverlay;
import com.simplytools.simplyphotos.android.osmdroid.IconFactory;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.geo.MapMarkerMerger;

/**
 * Load Marker Overlays in a Background Task.<br>
 * Example usage
 * <pre>
 MarkerLoaderTask loader = new MarkerLoaderTask(getActivity(), "MyLoader") {
 // This is called when doInBackground() is finished
 protected void onPostExecute(OverlayManager result) {
 updateGui(result);
 }

 // This is called each time you call publishProgress()
 protected void onProgressUpdate(Integer... progress) {
 setStatus("Loaded " + progress[0] + "/" + progress[1]);
 }
 };
 loader.execute(parameters);
 </pre>
 *
 * Created by k3b on 16.07.2015.
 */
public abstract class MarkerLoaderTask<MARKER extends ClickableIconOverlay> extends AsyncTask<QueryParameter, Integer, OverlayManager> {
    public static final int NO_MARKER_COUNT_LIMIT = 0;
    // every 500 items the progress indicator is advanced
    private static final int PROGRESS_INCREMENT = 500;
    /** pins closer than this are merged: more than the size of a pin (40 x 50 dp), so that the map stays clear */
    private static final int PIN_SPACING_DP = 53;

    private final Activity mContext;
    protected final String mDebugPrefix;
    private final IconFactory mIconFactory;
    private final int mMarkerCountLimit;
    protected HashMap<Integer, MARKER> mOldItems;
    protected StringBuffer mStatus = null;
    private int mStatisticsRecycled = 0;
    private final int mPinSpacingPx;
    /** width of the whole world map in pixels; 0: markers are not merged */
    private double mMergeMapSizePx = 0;
    /** half the size of the cells that the query groups photos into */
    private double mCellHalfSizeDegrees = 0;

    public MarkerLoaderTask(Activity context, String debugPrefix, HashMap<Integer, MARKER> oldItems, int markerCountLimit) {
        mMarkerCountLimit = markerCountLimit;
        if (Global.debugEnabledSql || Global.debugEnabled) {
            mStatus = new StringBuffer();
        }

        Global.debugMemory(debugPrefix, "ctor");
        this.mContext = context;
        this.mDebugPrefix = debugPrefix;
        mOldItems = oldItems;
        mIconFactory = new IconFactory(context.getResources());
        mPinSpacingPx = Math.round(PIN_SPACING_DP * context.getResources().getDisplayMetrics().density);
    }

    protected abstract MARKER createMarker();

    /**
     * Markers that are close together are merged into one that carries the sum of the counts.
     * Must be called before execute(), on the ui thread.
     *
     * @param mapSizePx width of the whole world map in pixels at the zoom level of the query
     * @param cellHalfSizeDegrees half the size of the cells that the query groups photos into
     */
    public void mergeNearbyMarkers(double mapSizePx, double cellHalfSizeDegrees) {
        if (!(mapSizePx > 0)) {
            throw new IllegalArgumentException("mapSizePx must be positive, was " + mapSizePx);
        }
        mMergeMapSizePx = mapSizePx;
        mCellHalfSizeDegrees = cellHalfSizeDegrees;
    }

    @Override
    protected OverlayManager doInBackground(QueryParameter... queryParameter) {
        if (queryParameter.length != 1) throw new IllegalArgumentException();

        QueryParameter queryParameters = queryParameter[0];

        Cursor cursor = null;
        try {
            cursor = FotoSql.getMediaDBApi().createCursorForQuery(
                    null, "MakerLoader",
                    queryParameters, null, null);

            int itemCount = cursor.getCount();
            final int expectedCount = itemCount + itemCount;

            publishProgress(itemCount, expectedCount);
            if (this.mStatus != null) {
                this.mStatus.append("'").append(itemCount).append("' rows found for query \n\t").append(queryParameters.toSqlString());
            }
            OverlayManager result = new DefaultOverlayManager(null);

            int colCount = cursor.getColumnIndex(FotoSql.SQL_COL_COUNT);
            int colIconID = cursor.getColumnIndex(FotoSql.SQL_COL_PK);

            int colLat = cursor.getColumnIndex(FotoSql.SQL_COL_LAT);
            int colLon = cursor.getColumnIndex(FotoSql.SQL_COL_LON);

            if ((colIconID == -1) || (colLat == -1) || (colLon == -1)) {
                throw new IllegalArgumentException("Missing SQL Column " + FotoSql.SQL_COL_LON +
                        "," + FotoSql.SQL_COL_LAT +
                        " or " + FotoSql.SQL_COL_PK);
            }
            List<MapMarkerMerger.Marker> markers = new ArrayList<>(itemCount);
            int increment = PROGRESS_INCREMENT;
            while (cursor.moveToNext()) {
                int count = (colCount != -1) ? cursor.getInt(colCount) : 1;
                markers.add(new MapMarkerMerger.Marker(cursor.getInt(colIconID),
                        cursor.getDouble(colLat), cursor.getDouble(colLon), Math.max(1, count),
                        mCellHalfSizeDegrees));

                itemCount++;
                if ((--increment) <= 0) {
                    publishProgress(itemCount, expectedCount);
                    increment = PROGRESS_INCREMENT;

                    // Escape early if cancel() is called
                    if (isCancelled()) break;
                }

                if ((mMarkerCountLimit != NO_MARKER_COUNT_LIMIT) && (itemCount >=mMarkerCountLimit))
                {
                    break;
                }
            }

            if (mMergeMapSizePx > 0) {
                markers = MapMarkerMerger.mergeOverlapping(markers, mMergeMapSizePx,
                        mPinSpacingPx, mPinSpacingPx);
            }

            for (MapMarkerMerger.Marker data : markers) {
                int id = data.getId();
                MARKER marker = mOldItems.get(id);
                if ((marker != null) && data.equals(marker.getData())) {
                    // recycle existing with same content: same place, same count
                    mOldItems.remove(id);
                    mStatisticsRecycled ++;
                } else {
                    marker = createMarker();
                    GeoPoint point = new GeoPoint(data.getLatitude(), data.getLongitude());
                    String markerItemCount = (colCount != -1) ? MapMarkerMerger.countLabel(data.getCount()) : null;
                    BitmapDrawable icon = createIcon(markerItemCount);
                    marker.set(id, point, icon, data);
                }

                result.add(marker);
            }
            if (this.mStatus != null) {
                this.mStatus.append("\n\tRecycled : ").append(mStatisticsRecycled);
                // Log.i(Global.LOG_CONTEXT, debugPrefix + itemCount + this.mStatus);
            }

            return result;
        } catch (Exception ex){
            if (this.mStatus != null) {
                this.mStatus.append("\n\texception : ").append(ex.getMessage());
                Log.e(Global.LOG_CONTEXT, mDebugPrefix + "doInBackground : "
                    + this.mStatus.toString(), ex);
            } else {
                Log.e(Global.LOG_CONTEXT, mDebugPrefix
                    + "doInBackground (settings[debug(sql)] disabled) : "
                    + ex.getMessage(), ex);
            }

            throw ex;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    protected BitmapDrawable createIcon(String iconText) {
        return mIconFactory.createIcon(iconText);
    }

}
