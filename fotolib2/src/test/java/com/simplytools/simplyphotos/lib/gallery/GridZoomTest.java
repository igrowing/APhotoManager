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

package com.simplytools.simplyphotos.lib.gallery;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GridZoomTest {
    /** bug: scrolling got slow because two columns on a phone decoded 1024 px per photo */
    @Test
    public void decodeSize_growsOnlyWhenTheSmallerOneWouldBeBlurry() {
        int[] sizes = {512, 1024, 2048};
        assertEquals("two columns on a 1080 px phone", 0, GridZoom.decodeSizeIndex(540, sizes));
        assertEquals(0, GridZoom.decodeSizeIndex(768, sizes));
        assertEquals("one column", 1, GridZoom.decodeSizeIndex(1080, sizes));
        assertEquals(2, GridZoom.decodeSizeIndex(2000, sizes));
        assertEquals("never past the biggest", 2, GridZoom.decodeSizeIndex(9000, sizes));
    }

    @Test
    public void smallPinch_doesNothing() {
        assertEquals(0, new GridZoom().onScale(1.1f));
    }

    @Test
    public void spreadingFingers_meansFewerColumns_closingMeansMore() {
        assertEquals(-1, new GridZoom().onScale(1.25f));
        assertEquals(+1, new GridZoom().onScale(0.8f));
    }

    @Test
    public void scaleAddsUpOverEvents() {
        GridZoom zoom = new GridZoom();
        assertEquals(0, zoom.onScale(1.1f));
        assertEquals("1.1 * 1.1 = 1.21", -1, zoom.onScale(1.1f));
    }

    @Test
    public void wideGesture_decelerates() {
        GridZoom zoom = new GridZoom();
        int steps = 0;
        // a very wide spread: the fingers move from 1 cm to 6 cm apart in small moves
        for (int i = 0; i < 180; i++) steps -= zoom.onScale(1.01f);
        assertTrue("some steps", steps >= 2);
        assertTrue("but not from one end to the other: " + steps, steps < GridZoom.MAX_COLUMNS - 1);
    }

    @Test
    public void newGesture_startsEasyAgain() {
        GridZoom zoom = new GridZoom();
        assertEquals("testers asked for a first step at a 15% spread", -1, zoom.onScale(1.15f));
        assertEquals("second step of a pinch needs more", 0, zoom.onScale(1.15f));
        zoom.onGestureEnd();
        assertEquals(-1, zoom.onScale(1.15f));
    }

    @Test
    public void columnsFor_matchesTheOldAutoFit() {
        assertEquals("360dp phone with 130dp cells: 2 as before", 2, GridZoom.columnsFor(360f, 130f));
        assertEquals("width / (width / 3) is 3 again", 3, GridZoom.columnsFor(1080f, 1080f / 3));
        assertEquals("never more than the max", GridZoom.MAX_COLUMNS, GridZoom.columnsFor(1080f, 10f));
        assertEquals("never less than one", 1, GridZoom.columnsFor(100f, 500f));
        assertEquals("not measured yet", 1, GridZoom.columnsFor(0f, 130f));
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidFactor_isRejected() {
        new GridZoom().onScale(0f);
    }
}
