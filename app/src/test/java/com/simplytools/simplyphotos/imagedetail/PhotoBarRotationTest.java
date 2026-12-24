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
import android.os.Parcelable;
import android.util.SparseArray;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.R;

/**
 * Bug: rotating a single photo from portrait to landscape returned to the gallery. The photo
 * toolbar is another kind of view in each orientation and crashed on the other one's state.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, qualifiers = "port")
public class PhotoBarRotationTest {
    @Test
    public void portraitStateDoesNotCrashLandscape() {
        SparseArray<Parcelable> state = new SparseArray<>();
        inflateBar().saveHierarchyState(state);

        RuntimeEnvironment.setQualifiers("+land");

        inflateBar().restoreHierarchyState(state);
    }

    @Test
    public void landscapeStateDoesNotCrashPortrait() {
        RuntimeEnvironment.setQualifiers("+land");
        SparseArray<Parcelable> state = new SparseArray<>();
        inflateBar().saveHierarchyState(state);

        RuntimeEnvironment.setQualifiers("+port");

        inflateBar().restoreHierarchyState(state);
    }

    private static View inflateBar() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        return LayoutInflater.from(activity).inflate(R.layout.bar_photo, new FrameLayout(activity), false);
    }
}
