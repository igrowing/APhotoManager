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
package de.k3b.android.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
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
    private final Paint mLabelText = new Paint();
    private final RectF mHandleRect = new RectF();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final int mHandleSize;
    private final int mStripWidth;
    private final float mDensity;

    private boolean mDragging = false;
    private float mRatio = 0f;
    private String mLabel = "";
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
        mHandleSize = (int) (44 * mDensity);
        mStripWidth = (int) (96 * mDensity);

        mTrack.setColor(0x55FFFFFF);
        mHandle.setColor(0xB3000000);
        mLabelBg.setColor(0xB3000000);
        mLabelText.setColor(Color.WHITE);
        mLabelText.setTextSize(13 * mDensity);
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
        setLabelFor(firstVisible + Math.max(0, visibleCount / 2), total);
        invalidate();
    }

    private void setLabelFor(int index, int total) {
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

        float trackX = w - 3 * mDensity;
        canvas.drawRect(trackX, 0, trackX + 2 * mDensity, h, mTrack);

        float travel = Math.max(1, h - mHandleSize);
        float top = mRatio * travel;
        mHandleRect.set(w - mHandleSize - 4 * mDensity, top, w - 4 * mDensity, top + mHandleSize);
        canvas.drawRoundRect(mHandleRect, 4 * mDensity, 4 * mDensity, mHandle);

        if (mLabel.length() > 0) {
            float textWidth = mLabelText.measureText(mLabel);
            float pad = 8 * mDensity;
            float right = mHandleRect.left - 6 * mDensity;
            float left = right - textWidth - 2 * pad;
            float centreY = top + mHandleSize / 2f;
            float boxTop = centreY - (mLabelText.getTextSize() + 2 * pad) / 2f;
            float boxBottom = boxTop + mLabelText.getTextSize() + 2 * pad;
            canvas.drawRoundRect(new RectF(left, boxTop, right, boxBottom), 6 * mDensity, 6 * mDensity, mLabelBg);
            canvas.drawText(mLabel, left + pad, boxBottom - pad - mLabelText.descent(), mLabelText);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getX() < getWidth() - mStripWidth) return false;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                mDragging = true;
                show();
                float travel = Math.max(1, getHeight() - mHandleSize);
                mRatio = Math.max(0f, Math.min(1f, (event.getY() - mHandleSize / 2f) / travel));
                int index = indexForRatio(mRatio);
                mList.setSelection(index);
                setLabelFor(index, mList.getCount());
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
