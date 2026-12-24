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
package com.simplytools.simplyphotos.android.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ImageView;

/** An icon in the corner of a gallery cell that grows and shrinks with the cell. */
public class CornerIconView extends ImageView {
    private static final float PART_OF_CELL = 0.3f;
    private static final int MIN_DP = 18;
    private static final int MAX_DP = 48;

    public CornerIconView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // with wrap_content the offered size is the size of the cell
        float density = getResources().getDisplayMetrics().density;
        float wanted = MeasureSpec.getSize(widthMeasureSpec) * PART_OF_CELL;
        int size = Math.round(Math.max(MIN_DP * density, Math.min(MAX_DP * density, wanted)));
        setMeasuredDimension(size, size);
    }
}
