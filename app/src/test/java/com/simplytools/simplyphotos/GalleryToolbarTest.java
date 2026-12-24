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

package com.simplytools.simplyphotos;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.imagedetail.ImageDetailActivityViewPager;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.locationmap.PhotoMapActivity;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Feature: Slideshow, Show on map, Search and Sort move from the app bar to a toolbar at the bottom of
 * the gallery; the app bar keeps only the folder and the menu button.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class GalleryToolbarTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void toolbarShowsItsButtons() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();

        assertEquals(View.VISIBLE, gallery.findViewById(R.id.gallery_bar).getVisibility());
        for (int button : new int[]{R.id.bar_slideshow, R.id.bar_map, R.id.bar_favorites, R.id.bar_search,
                R.id.bar_sort}) {
            assertEquals(View.VISIBLE, gallery.findViewById(button).getVisibility());
        }
    }

    @Test
    public void favoritesAndSearchAreBetweenMapAndSort_andNoLongerInTheMenu() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        ViewGroup bar = gallery.findViewById(R.id.gallery_bar);
        int search = bar.indexOfChild(gallery.findViewById(R.id.bar_search));

        assertEquals(bar.indexOfChild(gallery.findViewById(R.id.bar_map)) + 2, search);
        assertEquals(bar.indexOfChild(gallery.findViewById(R.id.bar_favorites)) + 1, search);
        assertEquals(bar.indexOfChild(gallery.findViewById(R.id.bar_sort)) - 1, search);
        assertNull(Shadows.shadowOf(gallery).getOptionsMenu().findItem(R.id.cmd_searchbar));
    }

    @Test
    public void searchResultIsShown_andBackEndsTheSearch() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        String titleBefore = gallery.getTitle().toString();
        searchFor(gallery, "dog beach");
        assertEquals("?dog beach", gallery.getTitle().toString());

        gallery.findViewById(R.id.bar_search).performClick();
        Intent again = Shadows.shadowOf(gallery).getNextStartedActivity();
        assertEquals("the search can be changed", "dog beach", SearchActivity.getSearchText(again));

        gallery.onBackPressed();
        assertFalse(gallery.isFinishing());
        assertEquals(titleBefore, gallery.getTitle().toString());
        gallery.onBackPressed();
        assertTrue("without a search back leaves the gallery", gallery.isFinishing());
    }

    /** "Search all words" searches all photos, whatever the gallery shows */
    @Test
    public void searchIgnoresFilterAndFavorites_untilBack() {
        QueryParameter filter = new QueryParameter(FotoSql.queryDetail).addWhere("_id > 4711");
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class,
                new Intent().putExtra(Common.EXTRA_QUERY, filter.toReParseableString())).setup().get();
        gallery.findViewById(R.id.bar_favorites).performClick();
        String before = shownQuery(gallery);
        assertTrue(before, before.contains("4711") && before.contains("favorite"));

        searchFor(gallery, "dog");
        String search = shownQuery(gallery);
        assertTrue(search, search.contains("%dog%"));
        assertFalse(search, search.contains("4711") || search.contains("favorite"));

        gallery.onBackPressed();
        assertEquals(before, shownQuery(gallery));
    }

    /** @return the query of the photos in the gallery: the map gets the same */
    private static String shownQuery(FotoGalleryActivity gallery) {
        gallery.findViewById(R.id.bar_map).performClick();
        return Shadows.shadowOf(gallery).getNextStartedActivity().getStringExtra(Common.EXTRA_QUERY);
    }

    @Test
    public void emptySearchTextEndsTheSearch() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        String titleBefore = gallery.getTitle().toString();
        searchFor(gallery, "dog");
        searchFor(gallery, "");
        assertEquals(titleBefore, gallery.getTitle().toString());
    }

    /** opens the search screen from the toolbar, types text and searches */
    private static void searchFor(FotoGalleryActivity gallery, String text) {
        gallery.findViewById(R.id.bar_search).performClick();
        Intent started = Shadows.shadowOf(gallery).getNextStartedActivity();
        assertEquals(SearchActivity.class.getName(), started.getComponent().getClassName());

        SearchActivity screen = Robolectric.buildActivity(SearchActivity.class, started).setup().get();
        ((TextView) screen.findViewById(R.id.search_text)).setText(text);
        screen.findViewById(R.id.search_go).performClick();
        assertTrue(screen.isFinishing());
        Shadows.shadowOf(gallery).receiveResult(started, Activity.RESULT_OK,
                Shadows.shadowOf(screen).getResultIntent());
    }

    @Test
    public void slideshowButton_startsTheSlideshow() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        gallery.findViewById(R.id.bar_slideshow).performClick();

        Intent started = Shadows.shadowOf(gallery).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(ImageDetailActivityViewPager.class.getName(), started.getComponent().getClassName());
        assertTrue(started.getBooleanExtra(ImageDetailActivityViewPager.EXTRA_START_SLIDESHOW, false));
    }

    @Test
    public void mapButton_showsTheGalleryOnTheMap() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        gallery.findViewById(R.id.bar_map).performClick();

        Intent started = Shadows.shadowOf(gallery).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(PhotoMapActivity.class.getName(), started.getComponent().getClassName());
        assertNotNull("the map gets the photos of the gallery", started.getStringExtra(Common.EXTRA_QUERY));
    }
}
