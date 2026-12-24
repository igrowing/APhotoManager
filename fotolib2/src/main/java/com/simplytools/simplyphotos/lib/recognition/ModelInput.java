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
package com.simplytools.simplyphotos.lib.recognition;

/** Turns the pixels of a photo into what the image recognition model TinyCLIP expects. */
public final class ModelInput {
    /** width and height of the picture that the model gets */
    public static final int SIZE = 224;
    private static final int CHANNELS = 3;

    /** average and spread of red, green, blue in the photos that the model was trained with */
    private static final float[] MEAN = {0.48145466f, 0.4578275f, 0.40821073f};
    private static final float[] DEVIATION = {0.26862954f, 0.26130258f, 0.27577711f};

    private ModelInput() {
    }

    /**
     * Shrinks the whole photo to a square: distorted, but nothing at the edges is lost.
     *
     * @param argb the pixels row by row
     * @return all red values, then all green, then all blue
     */
    public static float[] fromPixels(int[] argb, int width, int height) {
        if ((width <= 0) || (height <= 0) || (argb.length < width * height)) {
            throw new IllegalArgumentException("no picture: " + width + "x" + height + ", " + argb.length + " pixels");
        }
        float[] result = new float[CHANNELS * SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            int top = y * height / SIZE;
            int bottom = Math.max(top + 1, (y + 1) * height / SIZE);
            for (int x = 0; x < SIZE; x++) {
                int left = x * width / SIZE;
                int right = Math.max(left + 1, (x + 1) * width / SIZE);
                setAverage(result, y * SIZE + x, argb, width, left, top, right, bottom);
            }
        }
        return result;
    }

    private static void setAverage(float[] result, int index, int[] argb, int width,
                                   int left, int top, int right, int bottom) {
        int red = 0;
        int green = 0;
        int blue = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int pixel = argb[y * width + x];
                red += (pixel >> 16) & 0xff;
                green += (pixel >> 8) & 0xff;
                blue += pixel & 0xff;
            }
        }
        float scale = 255f * (right - left) * (bottom - top);
        result[index] = (red / scale - MEAN[0]) / DEVIATION[0];
        result[SIZE * SIZE + index] = (green / scale - MEAN[1]) / DEVIATION[1];
        result[2 * SIZE * SIZE + index] = (blue / scale - MEAN[2]) / DEVIATION[2];
    }
}
