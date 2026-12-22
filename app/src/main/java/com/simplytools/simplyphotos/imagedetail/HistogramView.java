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

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws the red, green, blue and luminance (Y) histograms of the current photo as lines, so
 * none hides another. Each can be switched off. Touches go through to the photo below.
 */
public class HistogramView extends View {
    public enum Channel { RED, GREEN, BLUE, LUMINANCE }

    /** luminance first, so the colour lines are drawn over it */
    private static final Channel[] DRAW_ORDER = {Channel.LUMINANCE, Channel.RED, Channel.GREEN, Channel.BLUE};

    private final Map<Channel, Paint> mPaints = new EnumMap<>(Channel.class);
    private final Map<Channel, Boolean> mVisible = new EnumMap<>(Channel.class);
    private final Path mPath = new Path();

    private Histogram mHistogram = null;

    public HistogramView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float lineWidth = 2 * getResources().getDisplayMetrics().density;
        mPaints.put(Channel.RED, line(Color.argb(230, 255, 70, 70), lineWidth));
        mPaints.put(Channel.GREEN, line(Color.argb(230, 70, 235, 70), lineWidth));
        mPaints.put(Channel.BLUE, line(Color.argb(230, 90, 140, 255), lineWidth));
        mPaints.put(Channel.LUMINANCE, line(Color.argb(200, 255, 255, 255), lineWidth));
        for (Channel channel : Channel.values()) mVisible.put(channel, Boolean.TRUE);
    }

    /** @param histogram null draws nothing */
    public void setHistogram(Histogram histogram) {
        mHistogram = histogram;
        invalidate();
    }

    public void setChannelVisible(Channel channel, boolean visible) {
        mVisible.put(channel, visible);
        invalidate();
    }

    public boolean isChannelVisible(Channel channel) {
        return mVisible.get(channel);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mHistogram == null) return;
        for (Channel channel : DRAW_ORDER) {
            if (isChannelVisible(channel)) drawChannel(canvas, channel);
        }
    }

    private void drawChannel(Canvas canvas, Channel channel) {
        final float left = getPaddingLeft();
        final float bottom = getHeight() - getPaddingBottom();
        final float width = getWidth() - getPaddingLeft() - getPaddingRight();
        final float height = bottom - getPaddingTop();
        if ((width <= 0) || (height <= 0)) return;

        final float max = mHistogram.getScaleMax();
        mPath.reset();
        for (int bin = 0; bin < Histogram.BINS; bin++) {
            float x = left + width * bin / (Histogram.BINS - 1);
            // clipped black/white bins may exceed the scale: cut them at the top
            float y = bottom - height * Math.min(1f, count(channel, bin) / max);
            if (bin == 0) {
                mPath.moveTo(x, y);
            } else {
                mPath.lineTo(x, y);
            }
        }
        canvas.drawPath(mPath, mPaints.get(channel));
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

    private static Paint line(int color, float width) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        return paint;
    }
}
