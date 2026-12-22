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
import android.os.Looper;
import android.view.MotionEvent;
import android.widget.GridView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.R;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Feature: pinch in the gallery shows bigger or smaller photos, 1 to 10 per row; the size is
 * remembered and the default stays what it was.
 */
@RunWith(RobolectricTestRunner.class)
// a 1080 px wide window, so the numbers are easy to follow
@Config(sdk = 29, qualifiers = "w1080dp-h1920dp-mdpi")
public class GalleryZoomControllerTest {
    private static final int WIDTH = 1080;

    private Activity activity;
    private GridView grid;
    private int lastCellWidth = -1;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        grid = new GridView(activity);
        grid.setNumColumns(GridView.AUTO_FIT);
    }

    @Test
    public void default_isTheOldCellWidth() {
        startController();
        int defaultCell = Math.round(activity.getResources().getDimension(R.dimen.grid_cell_width));
        assertEquals(WIDTH / defaultCell, grid.getNumColumns());
        assertEquals("the adapter learns the cell width", WIDTH / grid.getNumColumns(), lastCellWidth);
    }

    @Test
    public void rememberedCellWidth_isUsed() {
        activity.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit()
                .putFloat("cellWidthPx", WIDTH / 3f).commit();
        startController();
        assertEquals(3, grid.getNumColumns());
    }

    @Test
    public void spreadingFingers_showsBiggerPhotos_andIsRemembered() {
        activity.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit()
                .putFloat("cellWidthPx", WIDTH / 4f).commit();
        startController();
        assertEquals(4, grid.getNumColumns());

        pinch(300, 200);
        layout();
        int columns = grid.getNumColumns();
        assertTrue("fewer columns: " + columns, columns < 4);
        assertTrue("at least one", columns >= 1);
        float stored = activity.getSharedPreferences("gallery", Context.MODE_PRIVATE).getFloat("cellWidthPx", 0);
        assertEquals("the new size is remembered", WIDTH / (float) columns, stored, 0.5f);
    }

    private void startController() {
        new GalleryZoomController(grid, new GalleryZoomController.Listener() {
            @Override
            public void onCellWidthChanged(int cellWidthPx) {
                lastCellWidth = cellWidthPx;
            }
        });
        activity.setContentView(grid);
        layout();
    }

    /** lets the window lay the grid out, run the posted column change, and lay it out again */
    private void layout() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        grid.requestLayout();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    /** two fingers around the middle, moving from startGap to startGap + spread apart */
    private void pinch(int startGap, int spread) {
        long time = 0;
        int center = WIDTH / 2;
        touch(MotionEvent.ACTION_DOWN, time, center - startGap / 2);
        touch(MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), time,
                center - startGap / 2, center + startGap / 2);
        for (int step = 1; step <= 20; step++) {
            time += 16;
            int gap = startGap + spread * step / 20;
            touch(MotionEvent.ACTION_MOVE, time, center - gap / 2, center + gap / 2);
        }
        int gap = startGap + spread;
        touch(MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), time,
                center - gap / 2, center + gap / 2);
        touch(MotionEvent.ACTION_UP, time, center - gap / 2);
    }

    private void touch(int action, long time, int... xs) {
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[xs.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[xs.length];
        for (int i = 0; i < xs.length; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = i;
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = xs[i];
            coords[i].y = 900;
        }
        MotionEvent event = MotionEvent.obtain(0, time, action, xs.length, properties, coords,
                0, 0, 1f, 1f, 0, 0, 0, 0);
        grid.dispatchTouchEvent(event);
        event.recycle();
    }
}
