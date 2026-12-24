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
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AbsListView;

/**
 * Overlay scrollbar for a GridView: a half transparent track on the right, a
 * fixed size handle that can be dragged to jump anywhere in the list, and a
 * label on the left of the handle showing the sort value of the photo under
 * the middle of the screen.
 *
 * It is added on top of the content view, is GONE until the list scrolls, and
 * only consumes touches inside the right strip, so the grid keeps working.
 */
public class FastScrollOverlay extends View {
    public interface ScrollCallback {
        void onScrollStateChanged(int scrollState);
    }

    public interface LabelProvider {
        /** label for the item at index, in the current sort order */
        String getLabel(int index);
    }

    private static final int HIDE_DELAY_MS = 1500;

    private final AbsListView mList;
    private final LabelProvider mLabelProvider;
    private final Paint mTrack = new Paint();
    private final Paint mHandle = new Paint();
    private final Paint mLabelBg = new Paint();
    private final TextPaint mLabelText = new TextPaint();
    private final RectF mHandleRect = new RectF();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final int mBarWidth;
    private final int mHandleHeight;
    private final Paint mHandleBorder = new Paint();
    private final float mDensity;

    private boolean mDragging = false;
    private float mRatio = 0f;
    private String mLabel = "";
    private int mLabelIndex = 0;
    private int mTotal = 0;
    private ScrollCallback mScrollCallback = null;

    public void setScrollCallback(ScrollCallback callback) {
        mScrollCallback = callback;
    }

    private final Runnable mHide = new Runnable() {
        @Override
        public void run() {
            if (!mDragging) setVisibility(GONE);
        }
    };

    public FastScrollOverlay(Context context, AbsListView list, LabelProvider labelProvider) {
        super(context);
        mList = list;
        mLabelProvider = labelProvider;
        mDensity = context.getResources().getDisplayMetrics().density;
        // 1/10 of the screen width, as requested
        mBarWidth = Math.max((int) (24 * mDensity),
                context.getResources().getDisplayMetrics().widthPixels / 10);
        // half of the previous 88dp handle
        mHandleHeight = (int) (44 * mDensity);

        mTrack.setColor(0x40FFFFFF);
        // 0xB3 alpha = 30% transparent, exactly as specified; a light fill makes the
        // transparency readable over both dark and bright photos
        mHandle.setColor(0xB3FFFFFF);
        mHandleBorder.setColor(0x99000000);
        mHandleBorder.setStyle(Paint.Style.STROKE);
        mHandleBorder.setStrokeWidth(1.5f * mDensity);
        mHandleBorder.setAntiAlias(true);
        mLabelBg.setColor(0xB3000000);
        mLabelText.setColor(Color.WHITE);
        // 1.5 x the previous 13dp label
        mLabelText.setTextSize(19.5f * mDensity);
        mLabelText.setAntiAlias(true);

        setVisibility(GONE);
        setClickable(false);

        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
                if (mScrollCallback != null) mScrollCallback.onScrollStateChanged(scrollState);
                if (scrollState == SCROLL_STATE_IDLE) {
                    mHandler.removeCallbacks(mHide);
                    mHandler.postDelayed(mHide, HIDE_DELAY_MS);
                } else {
                    show();
                }
            }

            @Override
            public void onScroll(AbsListView view, int firstVisible, int visibleCount, int total) {
                if (!mDragging) updateFromScroll(firstVisible, visibleCount, total);
            }
        });
    }

    private void show() {
        mHandler.removeCallbacks(mHide);
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
    }

    private void updateFromScroll(int firstVisible, int visibleCount, int total) {
        mTotal = total;
        int span = Math.max(1, total - visibleCount);
        mRatio = (total <= visibleCount) ? 0f : Math.min(1f, (float) firstVisible / span);
        setLabelFor(midScreenIndex(firstVisible, visibleCount, total), total);
        invalidate();
    }

    /** Call when the label provider has new labels while the list stands still. */
    public void refreshLabel() {
        setLabelFor(mLabelIndex, mList.getCount());
    }

    private void setLabelFor(int index, int total) {
        mLabelIndex = index;
        String label = "";
        if ((mLabelProvider != null) && (index >= 0) && (index < total)) {
            label = mLabelProvider.getLabel(index);
        }
        if (label == null) label = "";
        if (!label.equals(mLabel)) {
            mLabel = label;
            invalidate();
        }
    }

    /** the item in the middle of the screen, given the first visible one */
    static int midScreenIndex(int firstVisible, int visibleCount, int total) {
        if (total <= 0) return 0;
        int mid = firstVisible + Math.max(0, visibleCount / 2);
        return Math.max(0, Math.min(total - 1, mid));
    }

    /** index the handle currently points at */
    private int indexForRatio(float ratio) {
        int total = mList.getCount();
        if (total <= 0) return 0;
        return Math.max(0, Math.min(total - 1, Math.round(ratio * (total - 1))));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if ((w <= 0) || (h <= 0) || (mList.getCount() <= 0)) return;

        float barLeft = w - mBarWidth;
        canvas.drawRect(barLeft, 0, w, h, mTrack);

        float travel = Math.max(1, h - mHandleHeight);
        float top = mRatio * travel;
        mHandleRect.set(barLeft, top, w, top + mHandleHeight);
        canvas.drawRoundRect(mHandleRect, 6 * mDensity, 6 * mDensity, mHandle);
        canvas.drawRoundRect(mHandleRect, 6 * mDensity, 6 * mDensity, mHandleBorder);

        if (mLabel.length() > 0) {
            float pad = 8 * mDensity;
            float right = mHandleRect.left - 8 * mDensity;
            // long names would run off the left edge at this font size: shorten in the
            // middle so both the folder and the file extension stay readable
            float maxTextWidth = Math.max(0, right - 2 * pad - 8 * mDensity);
            String text = TextUtils.ellipsize(mLabel, mLabelText, maxTextWidth,
                    TextUtils.TruncateAt.MIDDLE).toString();
            float textWidth = mLabelText.measureText(text);
            float left = right - textWidth - 2 * pad;
            float centreY = top + mHandleHeight / 2f;
            float boxTop = centreY - (mLabelText.getTextSize() + 2 * pad) / 2f;
            float boxBottom = boxTop + mLabelText.getTextSize() + 2 * pad;
            canvas.drawRoundRect(new RectF(left, boxTop, right, boxBottom), 6 * mDensity, 6 * mDensity, mLabelBg);
            canvas.drawText(text, left + pad, boxBottom - pad - mLabelText.descent(), mLabelText);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getX() < getWidth() - mBarWidth - 8 * mDensity) return false;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                mDragging = true;
                show();
                float travel = Math.max(1, getHeight() - mHandleHeight);
                mRatio = Math.max(0f, Math.min(1f, (event.getY() - mHandleHeight / 2f) / travel));
                int index = indexForRatio(mRatio);
                mList.setSelection(index);
                // setSelection puts index in the top row: label the photo mid-screen, as
                // scrolling does, not the one at the top
                setLabelFor(midScreenIndex(index, mList.getChildCount(), mList.getCount()),
                        mList.getCount());
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mDragging = false;
                mHandler.removeCallbacks(mHide);
                mHandler.postDelayed(mHide, HIDE_DELAY_MS);
                return true;
        }
        return true;
    }
}
