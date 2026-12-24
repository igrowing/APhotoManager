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
package com.simplytools.simplyphotos.locationmap;

import android.app.Activity;
import android.view.inputmethod.EditorInfo;
import android.widget.AutoCompleteTextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.List;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.geo.PlaceSearch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Feature: the user enters the name of an area and the map moves there. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class PlaceSearchBoxTest {
    private static final long TIMEOUT_MILLIS = 20000;

    private Activity activity;
    private AutoCompleteTextView text;
    private final List<PlaceSearch.Place> selected = new ArrayList<>();

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setContentView(R.layout.bar_place_search);
        text = activity.findViewById(R.id.place_search);
        new PlaceSearchBox(text, new PlaceSearchBox.Listener() {
            @Override
            public void onPlaceSelected(PlaceSearch.Place place) {
                selected.add(place);
            }
        });
    }

    private void search(String name) throws InterruptedException {
        text.setText(name);
        text.onEditorAction(EditorInfo.IME_ACTION_SEARCH);
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (selected.isEmpty() && (ShadowToast.getLatestToast() == null) && (System.currentTimeMillis() < end)) {
            Thread.sleep(20);
            ShadowLooper.idleMainLooper();
        }
    }

    @Test
    public void searchKey_takesTheBestPlace() throws InterruptedException {
        search("siena");
        assertEquals(1, selected.size());
        assertTrue(text.getText().toString(), text.getText().toString().startsWith("Siena, "));
    }

    @Test
    public void unknownPlace_isTold() throws InterruptedException {
        search("qqqqxyz");
        assertTrue(selected.isEmpty());
        assertEquals("Place not found: qqqqxyz", ShadowToast.getTextOfLatestToast());
    }
}
