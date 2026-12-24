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

package com.simplytools.simplyphotos.locationmap;

import android.app.ActionBar;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.Toast;

import org.osmdroid.views.MapView;

import com.simplytools.simplyphotos.Common;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.android.osmdroid.OsmdroidUtil;
import com.simplytools.simplyphotos.android.util.IntentUtil;
import com.simplytools.simplyphotos.android.util.LocationAccess;
import com.simplytools.simplyphotos.android.widget.LocalizedActivity;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.geo.PlaceSearch;
import com.simplytools.simplyphotos.lib.io.GeoRectangle;
import com.simplytools.simplyphotos.lib.io.IGeoRectangle;
import com.simplytools.simplyphotos.queries.FotoSql;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Where the photos of the gallery were taken: pins with the number of photos they stand for,
 * which never overlap. Only two buttons: back in the app bar and "my location" over the map.
 * The search field in the app bar moves the map to a town, region or country.
 * Labels in the lower left corner tell which filters of the gallery limit the photos; a tap
 * switches the filter off for the map, not for the gallery.
 * Tap a pin to open the photos it stands for, long-press it for more choices.
 */
public class PhotoMapActivity extends LocalizedActivity {
    private static final String LOG_TAG = "PhotoMapActivity";
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();

    /** what the map does when it gets other photos */
    private enum Area {ALL_PHOTOS, KEEP}

    private LocationMapFragment mMap;
    /** null if the caller did not tell the filters */
    private MapFilterLabels mFilterLabels = null;

    /**
     * Shows the photos of the query on the map, zoomed so that all of them can be seen.
     *
     * @param filters what limits the photos of the query; the user can switch them off
     */
    public static void showActivity(String debugContext, Activity context, QueryParameter query,
                                    List<MapFilter> filters) {
        if (query == null) {
            throw new IllegalArgumentException("query must not be null");
        }
        Intent intent = new Intent(context, PhotoMapActivity.class);
        intent.putExtra(Common.EXTRA_QUERY, query.toReParseableString());
        MapFilter.putInto(intent, filters);
        IntentUtil.startActivity(debugContext, context, 0, intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String querySql = getIntent().getStringExtra(Common.EXTRA_QUERY);
        final QueryParameter query = (querySql == null) ? null : QueryParameter.parse(querySql);
        if (query == null) {
            Log.e(LOG_TAG, "started without a valid query: " + querySql);
            Toast.makeText(this, R.string.photo_map_err_no_query, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_photo_map);
        ActionBar bar = getActionBar();
        if (bar != null) {
            bar.setDisplayHomeAsUpEnabled(true);
            bar.setTitle(R.string.photo_map_title);
            addPlaceSearch(bar);
        }

        mMap = findMapFragment();
        mMap.hideZoomControls();
        mMap.openGalleryOnMarkerClick();
        findViewById(R.id.cmd_my_location).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onMyLocation();
            }
        });

        List<MapFilter> filters = MapFilter.getFrom(getIntent());
        if (!filters.isEmpty()) {
            mFilterLabels = new MapFilterLabels((ViewGroup) findViewById(R.id.map_filters), filters,
                    savedInstanceState, new MapFilterLabels.Listener() {
                @Override
                public void onFiltersChanged() {
                    showPhotos(getShownQuery(query), Area.KEEP);
                }
            });
        }

        // after a rotation the map keeps its view; else it shows all the photos at first
        final Area area = (savedInstanceState == null) ? Area.ALL_PHOTOS : Area.KEEP;
        mMap.mMapView.addOnFirstLayoutListener(new MapView.OnFirstLayoutListener() {
            @Override
            public void onFirstLayout(View v, int left, int top, int right, int bottom) {
                showPhotos(getShownQuery(query), area);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mFilterLabels != null) mFilterLabels.saveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (mFilterLabels != null) mFilterLabels.stop();
        super.onDestroy();
    }

    /** the search field takes the place of the title */
    private void addPlaceSearch(ActionBar bar) {
        bar.setCustomView(R.layout.bar_place_search);
        bar.setDisplayShowTitleEnabled(false);
        // without title and icon the back arrow would be too narrow to tap
        bar.setIcon(R.drawable.space_beside_back);
        bar.setDisplayShowHomeEnabled(true);
        bar.setDisplayShowCustomEnabled(true);
        new PlaceSearchBox((AutoCompleteTextView) bar.getCustomView().findViewById(R.id.place_search),
                new PlaceSearchBox.Listener() {
            @Override
            public void onPlaceSelected(PlaceSearch.Place place) {
                mMap.zoomToBoundingBox("place search", place.getArea(), OsmdroidUtil.NO_ZOOM);
            }
        });
    }

    /** @return the photos of the gallery without the filters that the user has switched off */
    private QueryParameter getShownQuery(QueryParameter galleryQuery) {
        return (mFilterLabels == null) ? galleryQuery : MapFilter.createQuery(mFilterLabels.getActive());
    }

    // the map is a platform fragment like everywhere in this app: androidx.fragment is not a dependency
    @SuppressWarnings("deprecation")
    private LocationMapFragment findMapFragment() {
        return (LocationMapFragment) getFragmentManager().findFragmentById(R.id.fragment_map);
    }

    /** the area of the photos is read in the background, then the map shows them */
    private void showPhotos(final QueryParameter query, final Area show) {
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                IGeoRectangle area = FotoSql.execGetGeoRectangle(null, query, null, LOG_TAG, "showPhotos");
                final GeoRectangle rectangle = (area == null) ? null : new GeoRectangle().get(area);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (rectangle == null) {
                            Toast.makeText(PhotoMapActivity.this, R.string.photo_map_no_location,
                                    Toast.LENGTH_LONG).show();
                        }
                        mMap.defineNavigation(query, null, (show == Area.ALL_PHOTOS) ? rectangle : null,
                                OsmdroidUtil.NO_ZOOM, null, null, false);
                    }
                });
            }
        });
    }

    private void onMyLocation() {
        if (LocationAccess.getGranted(this) == LocationAccess.Precision.NONE) {
            LocationAccess.request(this);
        } else {
            showMyLocation();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != LocationAccess.REQUEST_LOCATION) return;

        showMyLocation();
    }

    /** says exactly why there is no position: no access, location switched off, or not found yet */
    private void showMyLocation() {
        switch (LocationAccess.getAvailability(this)) {
            case DENIED:
                Toast.makeText(this, R.string.my_location_denied, Toast.LENGTH_LONG).show();
                return;
            case TURNED_OFF:
                Toast.makeText(this, R.string.my_location_turned_off, Toast.LENGTH_LONG).show();
                return;
            default:
                boolean known = mMap.showMyLocation(
                        LocationAccess.getLocationSources(LocationAccess.getGranted(this)));
                if (!known) {
                    Toast.makeText(this, R.string.my_location_waiting, Toast.LENGTH_SHORT).show();
                }
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
