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
package com.simplytools.simplyphotos.locationmap;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import com.simplytools.simplyphotos.R;

/**
 * The labels over the map, one for each filter. A tap switches the filter off; for a few seconds
 * "Undo" is at the same place.
 */
class MapFilterLabels {
    static final long UNDO_MILLIS = 6000;
    private static final String STATE_REMOVED = "removedMapFilters";

    interface Listener {
        /** a filter was switched off, or on again */
        void onFiltersChanged();
    }

    private final ViewGroup mParent;
    private final List<MapFilter> mFilters;
    private final List<MapFilter> mRemoved = new ArrayList<>();
    private final Listener mListener;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    /** the last removed filter, as long as it can be undone */
    private MapFilter mUndo = null;
    private final Runnable mForgetUndo = new Runnable() {
        @Override
        public void run() {
            mUndo = null;
            show();
        }
    };

    MapFilterLabels(ViewGroup parent, List<MapFilter> filters, Bundle savedInstanceState, Listener listener) {
        mParent = parent;
        mFilters = filters;
        mListener = listener;
        boolean[] removed = (savedInstanceState == null) ? null : savedInstanceState.getBooleanArray(STATE_REMOVED);
        for (int i = 0; (removed != null) && (i < removed.length) && (i < filters.size()); i++) {
            if (removed[i]) mRemoved.add(filters.get(i));
        }
        show();
    }

    void saveInstanceState(Bundle outState) {
        boolean[] removed = new boolean[mFilters.size()];
        for (int i = 0; i < removed.length; i++) removed[i] = mRemoved.contains(mFilters.get(i));
        outState.putBooleanArray(STATE_REMOVED, removed);
    }

    /** the activity is gone */
    void stop() {
        mHandler.removeCallbacks(mForgetUndo);
    }

    List<MapFilter> getActive() {
        List<MapFilter> active = new ArrayList<>(mFilters);
        active.removeAll(mRemoved);
        return active;
    }

    private void show() {
        mParent.removeAllViews();
        for (MapFilter filter : mFilters) {
            if ((filter == mUndo) || !mRemoved.contains(filter)) mParent.addView(createLabel(filter));
        }
    }

    private View createLabel(final MapFilter filter) {
        TextView label = (TextView) LayoutInflater.from(mParent.getContext())
                .inflate(R.layout.item_map_filter, mParent, false);
        final boolean undo = (filter == mUndo);
        label.setText(undo ? label.getContext().getString(R.string.map_filter_undo, filter.label) : filter.label);
        label.setContentDescription(label.getContext().getString(
                undo ? R.string.map_filter_undo : R.string.map_filter_remove, filter.label));
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(
                undo ? R.drawable.ic_filter_undo : filter.kind.iconId, 0, undo ? 0 : R.drawable.ic_filter_remove, 0);
        label.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mHandler.removeCallbacks(mForgetUndo);
                if (undo) {
                    mRemoved.remove(filter);
                    mUndo = null;
                } else {
                    mRemoved.add(filter);
                    mUndo = filter;
                    mHandler.postDelayed(mForgetUndo, UNDO_MILLIS);
                }
                show();
                mListener.onFiltersChanged();
            }
        });
        return label;
    }
}
