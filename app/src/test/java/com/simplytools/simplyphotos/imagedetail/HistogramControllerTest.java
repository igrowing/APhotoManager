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
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;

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
    public void channelCheckboxes_startOn_switchLines_andAreRemembered() {
        new HistogramController(activity);
        HistogramView view = (HistogramView) activity.findViewById(R.id.histogram);
        CheckBox luminance = (CheckBox) activity.findViewById(R.id.histogram_luminance);
        for (int id : new int[]{R.id.histogram_red, R.id.histogram_green, R.id.histogram_blue}) {
            assertTrue("on by default", ((CheckBox) activity.findViewById(id)).isChecked());
        }
        assertTrue(luminance.isChecked());
        assertTrue(view.isChannelVisible(HistogramView.Channel.LUMINANCE));

        luminance.setChecked(false);
        assertFalse("unchecking hides the line", view.isChannelVisible(HistogramView.Channel.LUMINANCE));
        assertTrue("the others stay", view.isChannelVisible(HistogramView.Channel.RED));

        Activity again = Robolectric.buildActivity(Activity.class).setup().get();
        again.setContentView(R.layout.activity_image_view_pager);
        new HistogramController(again);
        assertFalse("the choice is remembered",
                ((CheckBox) again.findViewById(R.id.histogram_luminance)).isChecked());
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
        assertEquals("the histogram comes after the 2/3 spacer", R.id.histogram_panel,
                ((LinearLayout) overlay).getChildAt(1).getId());
    }

    /** Bug: the "Y" of the last switch touched the right edge of the screen and looked cut off */
    @Test
    @Config(qualifiers = "port")
    public void portrait_lastSwitchKeepsADistanceToTheEdge() {
        View channels = (View) activity.findViewById(R.id.histogram_luminance).getParent();
        assertTrue("padding " + channels.getPaddingEnd(), channels.getPaddingEnd() > 0);
    }

    @Test
    @Config(qualifiers = "land")
    public void landscape_leftThird() {
        assertEquals(LinearLayout.HORIZONTAL, ((LinearLayout) overlay).getOrientation());
        assertEquals("the histogram comes first", R.id.histogram_panel, ((LinearLayout) overlay).getChildAt(0).getId());

        // the app bar covers the top on every touch: the switches stand in a column left of the chart
        LinearLayout channels = (LinearLayout) activity.findViewById(R.id.histogram_channels);
        assertEquals(LinearLayout.VERTICAL, channels.getOrientation());
        assertEquals("four switches", 4, channels.getChildCount());
        RelativeLayout.LayoutParams chart = (RelativeLayout.LayoutParams)
                activity.findViewById(R.id.histogram).getLayoutParams();
        assertEquals("the chart is right of them", R.id.histogram_channels,
                chart.getRules()[RelativeLayout.RIGHT_OF]); // "end of", resolved for left-to-right
    }
}
