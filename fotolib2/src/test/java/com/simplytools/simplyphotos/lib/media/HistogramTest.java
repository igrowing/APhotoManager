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

package com.simplytools.simplyphotos.lib.media;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class HistogramTest {
    @Test
    public void countsEveryChannel() {
        Histogram h = Histogram.fromArgbPixels(new int[]{
                0xffff0000, // red
                0xff00ff00, // green
                0x800000ff, // blue, half transparent: alpha is ignored
                0xff808080, // gray
        });

        assertEquals(1, h.getRed(255));
        assertEquals(2, h.getRed(0));
        assertEquals(1, h.getRed(128));
        assertEquals(1, h.getGreen(255));
        assertEquals(1, h.getBlue(255));
        assertEquals("gray has the same luminance as its channels", 1, h.getLuminance(128));
        assertEquals("pure red", 1, h.getLuminance(76));
        assertEquals("pure green", 1, h.getLuminance(150));
        assertEquals("pure blue", 1, h.getLuminance(29));
    }

    @Test
    public void luminance_coversTheFullRange() {
        assertEquals(0, Histogram.luminance(0, 0, 0));
        assertEquals(255, Histogram.luminance(255, 255, 255));
    }

    @Test
    public void scaleMax_ignoresClippedBlackAndWhite() {
        int[] pixels = new int[110];
        for (int i = 0; i < 100; i++) pixels[i] = 0xff000000; // a black border
        for (int i = 100; i < 110; i++) pixels[i] = 0xff404040;

        assertEquals(10, Histogram.fromArgbPixels(pixels).getScaleMax());
    }

    @Test
    public void scaleMax_isAtLeastOne() {
        assertEquals(1, Histogram.fromArgbPixels(new int[0]).getScaleMax());
    }

    @Test(expected = IllegalArgumentException.class)
    public void nullPixels_areRejected() {
        Histogram.fromArgbPixels(null);
    }
}
