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

package com.simplytools.simplyphotos.imagedetail;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.R;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Feature: a "Histogram" checkbox in the photo menu, off by default, shows an RGBY histogram
 * over the lower third (portrait) or the left third (landscape) of the photo.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class HistogramControllerTest {
    private Activity activity;
    private View overlay;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setContentView(R.layout.activity_image_view_pager);
        overlay = activity.findViewById(R.id.histogram_overlay);
    }

    @Test
    public void offByDefault_thenRemembered() {
        HistogramController histogram = new HistogramController(activity);
        histogram.onPhotoChanged("/sdcard/DCIM/a.jpg");
        assertFalse("off by default", histogram.isEnabled());
        assertEquals(View.GONE, overlay.getVisibility());

        histogram.setEnabled(true);
        assertEquals("turned on it shows", View.VISIBLE, overlay.getVisibility());
        assertTrue("the choice is remembered", new HistogramController(activity).isEnabled());
    }

    @Test
    public void videosGetNoHistogram() {
        HistogramController histogram = new HistogramController(activity);
        histogram.setEnabled(true);
        histogram.onPhotoChanged("/sdcard/DCIM/clip.mp4");
        assertEquals(View.GONE, overlay.getVisibility());
    }

    @Test
    @Config(qualifiers = "port")
    public void portrait_lowerThird() {
        assertEquals(LinearLayout.VERTICAL, ((LinearLayout) overlay).getOrientation());
        assertEquals("the histogram comes after the 2/3 spacer", R.id.histogram,
                ((LinearLayout) overlay).getChildAt(1).getId());
    }

    @Test
    @Config(qualifiers = "land")
    public void landscape_leftThird() {
        assertEquals(LinearLayout.HORIZONTAL, ((LinearLayout) overlay).getOrientation());
        assertEquals("the histogram comes first", R.id.histogram, ((LinearLayout) overlay).getChildAt(0).getId());
    }
}
