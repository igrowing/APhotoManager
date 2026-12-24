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
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.GridView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

/** Bug: "Space between photos" also kept the outer photos away from the edges of the screen. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class PhotoSpacingTest {
    @Test
    public void spaceIsOnlyBetweenPhotos() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        GridView grid = new GridView(activity);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setNumColumns(3);
        grid.setAdapter(new ArrayAdapter<Integer>(activity, 0, Arrays.asList(1, 2, 3, 4, 5, 6)) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View cell = new View(getContext());
                cell.setMinimumHeight(100);
                return cell;
            }
        });

        GalleryCursorFragment.applyPhotoSpacing(grid, 30);
        grid.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
        grid.layout(0, 0, 360, 600);

        View first = grid.getChildAt(0);
        View second = grid.getChildAt(1);
        assertEquals("left edge", 0, first.getLeft());
        assertEquals("top edge", 0, first.getTop());
        assertEquals("right edge", 360, grid.getChildAt(2).getRight());
        assertEquals("between columns", 30, second.getLeft() - first.getRight());
        assertEquals("between rows", 30, grid.getChildAt(3).getTop() - first.getBottom());
    }
}
