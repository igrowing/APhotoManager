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

/**
 * Pinch zoom of the gallery grid: turns the scale factors of one pinch into steps of one
 * column more or less, between {@link #MIN_COLUMNS} and {@link #MAX_COLUMNS}.
 *
 * <p>Steps decelerate: every further step within the same pinch needs a larger pinch than the
 * one before, so one wide gesture moves a few steps instead of jumping from one end to the
 * other.</p>
 */
public final class GridZoom {
    public static final int MIN_COLUMNS = 1;
    public static final int MAX_COLUMNS = 10;

    /** tuned by testers: twice 20% more sensitive than the first setting (first step 1.2, then +0.15) */
    private static final float SENSITIVITY = 1.2f * 1.2f;
    /** how far fingers must spread (or close) for the first step of a pinch */
    static final float FIRST_STEP_SCALE = 1f + 0.2f / SENSITIVITY;
    /** what each further step of the same pinch needs on top */
    static final float STEP_SCALE_INCREASE = 0.15f / SENSITIVITY;

    /** product of the scale factors since the last step */
    private float mScale = 1f;
    private int mStepsInGesture = 0;

    /**
     * @param factor scale change since the last call, > 1 when the fingers spread
     * @return -1 for one column less (bigger photos), +1 for one column more, 0 for no change yet
     */
    public int onScale(float factor) {
        if (!(factor > 0f)) throw new IllegalArgumentException("scale factor must be positive: " + factor);
        mScale *= factor;
        float needed = FIRST_STEP_SCALE + STEP_SCALE_INCREASE * mStepsInGesture;
        if (mScale >= needed) {
            mScale = 1f;
            mStepsInGesture++;
            return -1;
        }
        if (mScale <= 1f / needed) {
            mScale = 1f;
            mStepsInGesture++;
            return +1;
        }
        return 0;
    }

    /** the fingers left the screen: the next pinch starts with an easy first step again */
    public void onGestureEnd() {
        mScale = 1f;
        mStepsInGesture = 0;
    }

    /**
     * @param width     width of the grid
     * @param cellWidth wanted width of one cell, in the same unit
     * @return how many columns of about cellWidth fit, within the limits
     */
    public static int columnsFor(float width, float cellWidth) {
        if ((width <= 0f) || (cellWidth <= 0f)) return MIN_COLUMNS;
        // the small addition absorbs float error: width / (width / n) must give n again
        return limit((int) Math.floor(width / cellWidth + 0.01f));
    }

    /** a decoded photo may be enlarged this much in its cell before the next size is needed */
    private static final float MAX_UPSCALE = 1.5f;

    /**
     * A bigger decode costs about four times the time and memory, so it is only taken when the
     * smaller one would look blurry.
     *
     * @param cellWidthPx width of one grid cell
     * @param decodeSizes the sizes photos can be decoded at, ascending, not empty
     * @return index of the size to decode at
     */
    public static int decodeSizeIndex(int cellWidthPx, int[] decodeSizes) {
        int index = 0;
        while ((index < decodeSizes.length - 1) && (decodeSizes[index] * MAX_UPSCALE < cellWidthPx)) index++;
        return index;
    }

    public static int limit(int columns) {
        return Math.max(MIN_COLUMNS, Math.min(MAX_COLUMNS, columns));
    }
}
