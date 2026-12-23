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

import android.view.Menu;
import android.view.MenuItem;
import android.widget.PopupMenu;
import android.widget.TextView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPopupMenu;

import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The sort button of the gallery toolbar shows what the gallery is sorted by (label) and in which
 * direction (icon, spoken description). Earlier bug: the sort title kept the sort restored at
 * start whatever sort was chosen afterwards, although the gallery was sorted right.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class SortTitleTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void sortButton_followsTheChosenSort() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();

        chooseSort(gallery, R.id.cmd_sort_location);
        assertSortButton(gallery, gallery.getString(R.string.sort_by_place));

        chooseSort(gallery, R.id.cmd_sort_date);
        assertSortButton(gallery, gallery.getString(R.string.sort_by_date));

        chooseSort(gallery, R.id.cmd_sort_file_len);
        assertSortButton(gallery, gallery.getString(R.string.sort_by_file_size));
        assertEquals(gallery.getString(R.string.sort_button_ascending, gallery.getString(R.string.sort_by_file_size)),
                sortButton(gallery).getContentDescription());

        // the same sort again flips the direction
        chooseSort(gallery, R.id.cmd_sort_file_len);
        assertSortButton(gallery, gallery.getString(R.string.sort_by_file_size));
        assertEquals(gallery.getString(R.string.sort_button_descending, gallery.getString(R.string.sort_by_file_size)),
                sortButton(gallery).getContentDescription());
    }

    @Test
    public void sortChoice_checksTheCurrentSort() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        chooseSort(gallery, R.id.cmd_sort_rating);

        sortButton(gallery).performClick();
        Menu menu = ShadowPopupMenu.getLatestPopupMenu().getMenu();
        assertTrue(menu.findItem(R.id.cmd_sort_rating).isChecked());
        assertFalse(menu.findItem(R.id.cmd_sort_date).isChecked());
    }

    @Test
    public void sortIsNoLongerInTheAppBarMenu() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();
        Menu menu = Shadows.shadowOf(gallery).getOptionsMenu();
        assertNotNull("the gallery menu must exist", menu);
        assertNull(menu.findItem(R.id.cmd_sort));
        assertNull(menu.findItem(R.id.action_slideshow));
    }

    private static TextView sortButton(FotoGalleryActivity gallery) {
        return (TextView) gallery.findViewById(R.id.bar_sort);
    }

    /** taps the sort button, then the sort in the list it opens */
    private static void chooseSort(FotoGalleryActivity gallery, int sortItemId) {
        sortButton(gallery).performClick();
        PopupMenu popup = ShadowPopupMenu.getLatestPopupMenu();
        assertNotNull("the sort button opens the list of sorts", popup);
        MenuItem item = popup.getMenu().findItem(sortItemId);
        Shadows.shadowOf(popup).getOnMenuItemClickListener().onMenuItemClick(item);
        ShadowLooper.idleMainLooper();
    }

    private static void assertSortButton(FotoGalleryActivity gallery, String sortName) {
        String label = sortButton(gallery).getText().toString();
        assertEquals("the sort button shows what the gallery is sorted by", sortName, label);
    }
}
