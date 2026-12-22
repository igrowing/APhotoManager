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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import com.simplytools.simplyphotos.lib.media.Histogram;

/**
 * Draws the red, green, blue (filled, half transparent) and luminance (white line) histograms
 * of the current photo. Touches go through to the photo below.
 */
public class HistogramView extends View {
    private final Paint mRedPaint = fill(Color.argb(110, 255, 60, 60));
    private final Paint mGreenPaint = fill(Color.argb(110, 60, 255, 60));
    private final Paint mBluePaint = fill(Color.argb(110, 80, 120, 255));
    private final Paint mLuminancePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();

    private Histogram mHistogram = null;

    public HistogramView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mLuminancePaint.setStyle(Paint.Style.STROKE);
        mLuminancePaint.setColor(Color.argb(220, 255, 255, 255));
        mLuminancePaint.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
    }

    /** @param histogram null draws nothing */
    public void setHistogram(Histogram histogram) {
        mHistogram = histogram;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mHistogram == null) return;
        drawChannel(canvas, mRedPaint, Channel.RED);
        drawChannel(canvas, mGreenPaint, Channel.GREEN);
        drawChannel(canvas, mBluePaint, Channel.BLUE);
        drawChannel(canvas, mLuminancePaint, Channel.LUMINANCE);
    }

    private enum Channel { RED, GREEN, BLUE, LUMINANCE }

    private void drawChannel(Canvas canvas, Paint paint, Channel channel) {
        final float left = getPaddingLeft();
        final float bottom = getHeight() - getPaddingBottom();
        final float width = getWidth() - getPaddingLeft() - getPaddingRight();
        final float height = bottom - getPaddingTop();
        if ((width <= 0) || (height <= 0)) return;

        final float max = mHistogram.getScaleMax();
        final boolean filled = (paint.getStyle() == Paint.Style.FILL);
        mPath.reset();
        if (filled) mPath.moveTo(left, bottom);
        for (int bin = 0; bin < Histogram.BINS; bin++) {
            float x = left + width * bin / (Histogram.BINS - 1);
            // clipped black/white bins may exceed the scale: cut them at the top
            float y = bottom - height * Math.min(1f, count(channel, bin) / max);
            if (!filled && (bin == 0)) {
                mPath.moveTo(x, y);
            } else {
                mPath.lineTo(x, y);
            }
        }
        if (filled) {
            mPath.lineTo(left + width, bottom);
            mPath.close();
        }
        canvas.drawPath(mPath, paint);
    }

    private int count(Channel channel, int bin) {
        switch (channel) {
            case RED:
                return mHistogram.getRed(bin);
            case GREEN:
                return mHistogram.getGreen(bin);
            case BLUE:
                return mHistogram.getBlue(bin);
            default:
                return mHistogram.getLuminance(bin);
        }
    }

    private static Paint fill(int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        return paint;
    }
}
