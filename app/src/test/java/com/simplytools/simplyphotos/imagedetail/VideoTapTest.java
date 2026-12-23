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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.R;

import static org.junit.Assert.assertEquals;

/**
 * Bug: in landscape the video controls appeared only when the video picture itself was tapped,
 * not the black bars beside it. A tap anywhere on the page must pause and show them.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class VideoTapTest {
    @Test
    public void tapBesideThePicture_pausesAndShowsTheControls() {
        View page = playingVideoPage();

        page.performClick();
        assertEquals(View.VISIBLE, page.findViewById(R.id.controls).getVisibility());

        page.performClick();
        assertEquals("a second tap plays on", View.GONE, page.findViewById(R.id.controls).getVisibility());
    }

    private static View playingVideoPage() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout pager = new FrameLayout(activity);
        activity.setContentView(pager);
        View page = LayoutInflater.from(activity).inflate(R.layout.pager_item_video, pager, false);
        pager.addView(page);
        new VideoPageController(page, "/sdcard/DCIM/clip.mp4", null).play();
        assertEquals("setup: playing shows no controls", View.GONE, page.findViewById(R.id.controls).getVisibility());
        return page;
    }
}
