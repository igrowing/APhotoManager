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

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public class ModelInputTest {
    private static final int PIXELS = ModelInput.SIZE * ModelInput.SIZE;

    @Test
    public void colorsAreSeparated_andScaled() {
        int[] red = new int[300 * 400];
        Arrays.fill(red, 0xffff0000);
        float[] input = ModelInput.fromPixels(red, 300, 400);

        assertEquals(3 * PIXELS, input.length);
        assertEquals((1 - 0.48145466) / 0.26862954, input[0], 1e-4);
        assertEquals((1 - 0.48145466) / 0.26862954, input[PIXELS - 1], 1e-4);
        assertEquals(-0.4578275 / 0.26130258, input[PIXELS], 1e-4);
        assertEquals(-0.40821073 / 0.27577711, input[3 * PIXELS - 1], 1e-4);
    }

    /** black and white columns become gray, not one of both */
    @Test
    public void neighboursAreAveraged() {
        int width = 2 * ModelInput.SIZE;
        int[] stripes = new int[width * ModelInput.SIZE];
        for (int i = 0; i < stripes.length; i++) stripes[i] = (i % 2 == 0) ? 0xff000000 : 0xffffffff;
        assertEquals((0.5 - 0.48145466) / 0.26862954,
                ModelInput.fromPixels(stripes, width, ModelInput.SIZE)[100], 1e-4);
    }

    @Test
    public void wholePhotoIsUsed_alsoATinyOne() {
        float[] input = ModelInput.fromPixels(new int[]{0xffffffff, 0xff000000}, 2, 1);
        assertEquals((1 - 0.48145466) / 0.26862954, input[0], 1e-4);
        assertEquals(-0.48145466 / 0.26862954, input[ModelInput.SIZE - 1], 1e-4);
    }

    @Test(expected = IllegalArgumentException.class)
    public void missingPixels() {
        ModelInput.fromPixels(new int[10], 4, 4);
    }
}
