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

import android.content.Intent;
import android.view.View;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.imagedetail.ImageDetailActivityViewPager;
import com.simplytools.simplyphotos.locationmap.PhotoMapActivity;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Feature: Slideshow, Show on map and Sort move from the app bar to a toolbar at the bottom of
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
    public void toolbarShowsItsThreeButtons() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();

        assertEquals(View.VISIBLE, gallery.findViewById(R.id.gallery_bar).getVisibility());
        for (int button : new int[]{R.id.bar_slideshow, R.id.bar_map, R.id.bar_sort}) {
            assertEquals(View.VISIBLE, gallery.findViewById(button).getVisibility());
        }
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
