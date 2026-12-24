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

package com.simplytools.simplyphotos.gallery.cursor;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.GridView;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.gallery.GridZoom;

/**
 * Pinch zoom of the gallery grid: spreading the fingers shows bigger photos (fewer columns),
 * closing them shows more photos per row, one column per step, 1 to 10 columns.
 *
 * <p>The chosen cell width is remembered, not the column count, so a rotated screen or a wider
 * device shows photos of about the same size. Nothing stored yet gives the old default.</p>
 */
class GalleryZoomController {
    private static final String PREFS_NAME = "gallery";
    private static final String PREF_CELL_WIDTH_PX = "cellWidthPx";

    /** told about the new cell width after every change, so photos are decoded sharp enough */
    interface Listener {
        void onCellWidthChanged(int cellWidthPx);
    }

    private final GridView mGrid;
    private final Listener mListener;
    private final SharedPreferences mPrefs;
    private final float mDefaultCellWidthPx;
    private final GridZoom mZoom = new GridZoom();
    private final ScaleGestureDetector mDetector;
    /** the grid reports a new column count only after its next layout: a fast pinch must not wait */
    private int mColumns = 0;
    /** where the last touch of the grid started, or null */
    private Point mTouchStart = null;

    GalleryZoomController(GridView grid, Listener listener) {
        mGrid = grid;
        mListener = listener;
        Context context = grid.getContext();
        mPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        mDefaultCellWidthPx = context.getResources().getDimension(R.dimen.grid_cell_width);
        mDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                int change = mZoom.onScale(detector.getScaleFactor());
                if ((change != 0) && (mColumns > 0)) zoomTo(GridZoom.limit(mColumns + change));
                return true; // the next factor is relative to this event
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector detector) {
                mZoom.onGestureEnd();
            }
        });

        listenForPinch(grid);
        grid.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if ((right - left) == (oldRight - oldLeft)) return;
                // a layout request made while the grid is laid out gets lost: change it afterwards
                mGrid.post(new Runnable() {
                    @Override
                    public void run() {
                        applyStoredCellWidth();
                    }
                });
            }
        });
    }

    // only two-finger pinches are taken; taps still reach the grid and its click handling, so
    // there is no click here that performClick() would have to announce
    @SuppressLint("ClickableViewAccessibility")
    private void listenForPinch(GridView grid) {
        grid.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return onGridTouch(event);
            }
        });
    }

    /**
     * Tells if the tap or long press that the grid just reported hit a part of a cell. Each touch
     * is reported once, so a click by keyboard is not taken for the touch before it.
     */
    boolean takeTouchOn(View partOfCell) {
        Point start = mTouchStart;
        mTouchStart = null;
        if ((start == null) || (partOfCell.getVisibility() != View.VISIBLE)) return false;
        Rect bounds = new Rect(0, 0, partOfCell.getWidth(), partOfCell.getHeight());
        mGrid.offsetDescendantRectToMyCoords(partOfCell, bounds);
        return bounds.contains(start.x, start.y);
    }

    private boolean onGridTouch(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mTouchStart = new Point(Math.round(event.getX()), Math.round(event.getY()));
        }
        boolean wasScaling = mDetector.isInProgress();
        mDetector.onTouchEvent(event);
        boolean scaling = mDetector.isInProgress();
        if (scaling && !wasScaling) {
            // the first finger may have started a scroll or a long press: end it
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            mGrid.onTouchEvent(cancel);
            cancel.recycle();
        }
        // the grid gets no events of a pinch, not even its last finger lifting
        return scaling || wasScaling;
    }

    /** after a rotation or the first layout: as many columns as the remembered cell width allows */
    private void applyStoredCellWidth() {
        float cellWidth = mPrefs.getFloat(PREF_CELL_WIDTH_PX, mDefaultCellWidthPx);
        setColumns(GridZoom.columnsFor(gridWidth(), cellWidth));
    }

    private void zoomTo(int columns) {
        if (columns == mColumns) return;
        setColumns(columns);
        mPrefs.edit().putFloat(PREF_CELL_WIDTH_PX, gridWidth() / (float) columns).apply();
    }

    private void setColumns(int columns) {
        if (columns != mColumns) {
            mColumns = columns;
            // keep the photo at the top left in view
            int first = mGrid.getFirstVisiblePosition();
            mGrid.setNumColumns(columns);
            mGrid.setSelection(first);
        }
        mListener.onCellWidthChanged(Math.round(gridWidth() / (float) columns));
    }

    private int gridWidth() {
        return mGrid.getWidth() - mGrid.getPaddingLeft() - mGrid.getPaddingRight();
    }
}
