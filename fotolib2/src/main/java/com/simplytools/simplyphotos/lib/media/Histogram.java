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

/**
 * Red, green, blue and luminance (Y) histograms of a picture: how many pixels have each of
 * the {@link #BINS} brightness values. Immutable.
 */
public final class Histogram {
    public static final int BINS = 256;

    private final int[] red;
    private final int[] green;
    private final int[] blue;
    private final int[] luminance;

    private Histogram(int[] red, int[] green, int[] blue, int[] luminance) {
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.luminance = luminance;
    }

    /**
     * @param argbPixels pixels as packed 0xAARRGGBB ints, as an Android Bitmap returns them.
     *                   Alpha is ignored.
     */
    public static Histogram fromArgbPixels(int[] argbPixels) {
        if (argbPixels == null) throw new IllegalArgumentException("argbPixels must not be null");
        int[] r = new int[BINS];
        int[] g = new int[BINS];
        int[] b = new int[BINS];
        int[] y = new int[BINS];
        for (int pixel : argbPixels) {
            int red = (pixel >> 16) & 0xff;
            int green = (pixel >> 8) & 0xff;
            int blue = pixel & 0xff;
            r[red]++;
            g[green]++;
            b[blue]++;
            y[luminance(red, green, blue)]++;
        }
        return new Histogram(r, g, b, y);
    }

    /** Rec. 601 luma, as cameras show it: 0.299 R + 0.587 G + 0.114 B, rounded */
    static int luminance(int red, int green, int blue) {
        return (299 * red + 587 * green + 114 * blue + 500) / 1000;
    }

    public int getRed(int bin) {
        return red[bin];
    }

    public int getGreen(int bin) {
        return green[bin];
    }

    public int getBlue(int bin) {
        return blue[bin];
    }

    public int getLuminance(int bin) {
        return luminance[bin];
    }

    /**
     * The tallest bar to scale the drawing to. The pure black and pure white bins are left out:
     * a clipped sky or a black border would otherwise flatten every other value to nothing.
     *
     * @return at least 1
     */
    public int getScaleMax() {
        int max = 1;
        for (int bin = 1; bin < BINS - 1; bin++) {
            max = Math.max(max, Math.max(Math.max(red[bin], green[bin]), Math.max(blue[bin], luminance[bin])));
        }
        return max;
    }
}
