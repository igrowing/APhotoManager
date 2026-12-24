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
package com.simplytools.simplyphotos.android.widget;

import android.preference.PreferenceManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import java.util.Arrays;

import com.simplytools.simplyphotos.FotoGalleryActivity;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.GalleryFilterParameter;
import com.simplytools.simplyphotos.lib.io.VISIBILITY;
import com.simplytools.simplyphotos.locationmap.MapFilter;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Feature: the star of the gallery toolbar shows only the favorites of the selected folder. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class FavoritesFilterTest {
    private static final String FAVORITES = "%;favorite;%";

    private ActivityController<FotoGalleryActivity> controller;
    /** has access to the protected members that the gallery inherits */
    private BaseQueryActivity gallery;

    @Before
    public void setUp() {
        controller = Robolectric.buildActivity(FotoGalleryActivity.class).setup();
        gallery = controller.get();
    }

    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    /** opens the gallery with the folder that was shown the last time */
    private void openWithFolder(String folder) {
        GalleryFilterParameter filter = new GalleryFilterParameter();
        filter.setFolderAndBelow(folder);
        PreferenceManager.getDefaultSharedPreferences(gallery).edit()
                .putString("subFilter", filter.toString()).putInt("currentSubFilterMode", 0).commit();
        controller = Robolectric.buildActivity(FotoGalleryActivity.class).setup();
        gallery = controller.get();
        // the empty database of the test has made the gallery leave the folder
        gallery.mGalleryQueryParameter.getCurrentSubFilterSettings().setFolderAndBelow(folder);
    }

    private String getFilter() {
        QueryParameter query = gallery.mGalleryQueryParameter.calculateEffectiveGalleryContentQuery();
        return query.toAndroidWhere() + Arrays.toString(query.toAndroidParameters());
    }

    @Test
    public void star_filtersTheSearchResult_andBackEndsBothOneByOne() {
        gallery.search("dog");
        String title = gallery.getTitle().toString();

        gallery.findViewById(R.id.bar_favorites).performClick();
        assertEquals("\u2605 " + title, gallery.getTitle().toString());
        assertTrue(getFilter(), getFilter().contains(FAVORITES) && getFilter().contains("%dog%"));

        gallery.onBackPressed();
        assertTrue(getFilter(), getFilter().contains(FAVORITES) && !getFilter().contains("%dog%"));
        gallery.onBackPressed();
        assertFalse(getFilter(), getFilter().contains(FAVORITES));
        assertFalse(gallery.isFinishing());
        gallery.onBackPressed();
        assertTrue(gallery.isFinishing());
    }

    @Test
    public void secondTap_showsAllPhotosAgain() {
        String before = getFilter();
        gallery.findViewById(R.id.bar_favorites).performClick();
        gallery.findViewById(R.id.bar_favorites).performClick();
        assertEquals(before, getFilter());
    }

    /** without favorites the gallery used to leave a folder that has no photos to show */
    @Test
    public void folderWithoutFavorites_staysSelected() {
        openWithFolder("/DCIM/Trip");
        assertTrue(getFilter(), getFilter().contains("Trip"));
        gallery.findViewById(R.id.bar_favorites).performClick();
        gallery.setResultCount(0);

        assertEquals(gallery.getString(R.string.favorites_none), ShadowToast.getTextOfLatestToast());
        assertTrue(getFilter(), getFilter().contains("Trip") && getFilter().contains(FAVORITES));
        assertNotNull(gallery.mGalleryQueryParameter.getCurrentSubFilterSettings().getPath());
    }

    private String getMapLabels() {
        StringBuilder labels = new StringBuilder();
        for (MapFilter filter : gallery.getMapFilters()) {
            labels.append(filter.kind).append('=').append(filter.label).append(' ');
        }
        return labels.toString();
    }

    /** Bug: the map did not tell that the gallery shows only some of the photos */
    @Test
    public void mapGetsEveryFilterOfTheGallery() {
        assertEquals("all photos", "", getMapLabels());

        gallery.search("dog");
        gallery.findViewById(R.id.bar_favorites).performClick();
        assertEquals("SEARCH=dog FAVORITES=Favorites ", getMapLabels());
    }

    @Test
    public void mapGetsTheNameOfTheFolder() {
        openWithFolder("/DCIM/Trip");
        assertEquals("FOLDER=Trip ", getMapLabels());
    }

    /** a pin of the map opens a gallery that is limited to an area */
    @Test
    public void mapGetsTheAreaOfAPin() {
        QueryParameter area = FotoSql.getQuery(FotoSql.QUERY_TYPE_DEFAULT);
        area = new QueryParameter(area);
        FotoSql.setWhereVisibility(area, VISIBILITY.DEFAULT);
        FotoSql.addWhereFilterLatLon(area, 1.0, 2.0, 3.0, 4.0);
        gallery.mGalleryQueryParameter.mGalleryContentBaseQuery = area;
        assertEquals("AREA=Map area ", getMapLabels());
    }

    @Test
    public void filterSurvivesARotation() {
        gallery.findViewById(R.id.bar_favorites).performClick();
        controller.recreate();
        gallery = controller.get();
        assertTrue(getFilter(), getFilter().contains(FAVORITES));
    }
}
