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

import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.Menu;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Bug: the Sort item sits in the app bar, and its title kept the sort restored at start
 * ("Sort: Place") whatever sort was chosen afterwards, although the gallery was sorted right.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class SortTitleTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void sortTitle_followsTheChosenSort() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();

        Shadows.shadowOf(gallery).clickMenuItem(R.id.cmd_sort_location);
        ShadowLooper.idleMainLooper();
        assertTitleContains(gallery, gallery.getString(R.string.sort_by_place));

        Shadows.shadowOf(gallery).clickMenuItem(R.id.cmd_sort_date);
        ShadowLooper.idleMainLooper();
        assertTitleContains(gallery, gallery.getString(R.string.sort_by_date));

        Shadows.shadowOf(gallery).clickMenuItem(R.id.cmd_sort_file_len);
        ShadowLooper.idleMainLooper();
        assertTitleContains(gallery, gallery.getString(R.string.sort_by_file_size));
        assertTitleContains(gallery, "\u2191");

        // the same sort again flips the direction
        Shadows.shadowOf(gallery).clickMenuItem(R.id.cmd_sort_file_len);
        ShadowLooper.idleMainLooper();
        assertTitleContains(gallery, gallery.getString(R.string.sort_by_file_size) + " \u2193");

        // testers found the arrow too small to read
        CharSequence title = Shadows.shadowOf(gallery).getOptionsMenu().findItem(R.id.cmd_sort).getTitle();
        assertTrue("the title keeps its styling", title instanceof Spanned);
        Spanned styled = (Spanned) title;
        ImageSpan[] arrows = styled.getSpans(title.length() - 1, title.length(), ImageSpan.class);
        assertTrue("the arrow is drawn as an icon", arrows.length == 1);
        assertTrue("bigger than the text", arrows[0].getDrawable().getBounds().height()
                > gallery.getResources().getDisplayMetrics().density * 20);
    }

    private static void assertTitleContains(FotoGalleryActivity gallery, String sortName) {
        Menu menu = Shadows.shadowOf(gallery).getOptionsMenu();
        assertNotNull("the gallery menu must exist", menu);
        String title = menu.findItem(R.id.cmd_sort).getTitle().toString();
        assertTrue("app bar shows '" + title + "', expected the sort " + sortName, title.contains(sortName));
    }
}
