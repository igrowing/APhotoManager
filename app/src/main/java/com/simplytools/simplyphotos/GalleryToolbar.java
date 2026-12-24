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

package com.simplytools.simplyphotos;

import android.app.Activity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.simplytools.simplyphotos.android.widget.BaseQueryActivity;
import com.simplytools.simplyphotos.queries.FotoSql;

/**
 * The half-transparent toolbar at the bottom of the gallery (layout/bar_gallery): Slideshow,
 * Show on map, Favorites, Search and Sort. The sort button shows what the gallery is sorted by (label) and in
 * which direction (icon); tapping it lists the sorts, the current one checked.
 */
class GalleryToolbar {
    /** what the toolbar offers */
    enum Mode {
        /** photos are selected: the app bar has the commands for the selection */
        HIDDEN,
        /** another app picks a photo: only favorites, searching and sorting */
        PICK,
        /** another app picks a photo while the app is pinned: only sorting */
        PICK_LOCKED,
        /** the app is pinned: no map, favorites and search, which would leave the pinned gallery */
        LOCKED,
        /** Slideshow, Show on map, Favorites, Search and Sort */
        FULL
    }

    /** which photos of the folder the gallery shows */
    enum Shown {ALL, FAVORITES}

    interface Actions {
        void onSlideshow();

        void onShowMap();

        /** between all photos and only the favorites */
        void onToggleFavorites();

        void onSearch();

        /** one of the items of menu_sort.xml */
        void onSortChosen(MenuItem sortItem);
    }

    /** is told how much room the toolbar takes at the bottom of the gallery */
    interface BottomReservedListener {
        void onBottomReservedChanged(int px);
    }

    private final Activity mActivity;
    private final Actions mActions;
    private final View mBar;
    private final View mSlideshowButton;
    private final View mMapButton;
    private final TextView mFavoritesButton;
    private final View mSearchButton;
    private final TextView mSortButton;
    private int mSortId = FotoSql.SORT_BY_DEFAULT;
    private BottomReservedListener mBottomReservedListener = null;
    private int mBottomReserved = -1;

    GalleryToolbar(Activity activity, Actions actions) {
        mActivity = activity;
        mActions = actions;
        mBar = activity.findViewById(R.id.gallery_bar);
        if (mBar == null) {
            throw new IllegalStateException("the layout has no gallery_bar");
        }
        mSlideshowButton = mBar.findViewById(R.id.bar_slideshow);
        mMapButton = mBar.findViewById(R.id.bar_map);
        mFavoritesButton = (TextView) mBar.findViewById(R.id.bar_favorites);
        mSearchButton = mBar.findViewById(R.id.bar_search);
        mSortButton = (TextView) mBar.findViewById(R.id.bar_sort);

        mSlideshowButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mActions.onSlideshow();
            }
        });
        mMapButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mActions.onShowMap();
            }
        });
        mFavoritesButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mActions.onToggleFavorites();
            }
        });
        mSearchButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mActions.onSearch();
            }
        });
        mSortButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSortChoice();
            }
        });
    }

    void setMode(Mode mode) {
        mBar.setVisibility((mode == Mode.HIDDEN) ? View.GONE : View.VISIBLE);
        boolean pick = (mode == Mode.PICK) || (mode == Mode.PICK_LOCKED);
        boolean locked = (mode == Mode.LOCKED) || (mode == Mode.PICK_LOCKED);
        mSlideshowButton.setVisibility(pick ? View.GONE : View.VISIBLE);
        mMapButton.setVisibility((pick || locked) ? View.GONE : View.VISIBLE);
        mFavoritesButton.setVisibility(locked ? View.GONE : View.VISIBLE);
        mSearchButton.setVisibility(locked ? View.GONE : View.VISIBLE);
        // a bar that is gone is not laid out: tell the listener here that it takes no room
        notifyBottomReserved();
    }

    /** the star of the button is lit while only the favorites are shown */
    void showFavorites(Shown shown) {
        boolean lit = (shown == Shown.FAVORITES);
        mFavoritesButton.setCompoundDrawablesRelativeWithIntrinsicBounds(0,
                lit ? R.drawable.ic_bar_favorites_on : R.drawable.ic_bar_favorites, 0, 0);
        mFavoritesButton.setContentDescription(mActivity.getString(
                lit ? R.string.favorites_button_on : R.string.favorites_button_off));
    }

    /**
     * @param sortId one of the FotoSql.SORT_BY_xxx values the gallery is sorted by
     * @param ascending the direction the gallery is sorted in
     */
    void showSort(int sortId, boolean ascending) {
        mSortId = sortId;
        String name = FotoSql.getName(mActivity, sortId);
        mSortButton.setText(name);
        mSortButton.setCompoundDrawablesRelativeWithIntrinsicBounds(0,
                ascending ? R.drawable.ic_sort_ascending : R.drawable.ic_sort_descending, 0, 0);
        mSortButton.setContentDescription(mActivity.getString(
                ascending ? R.string.sort_button_ascending : R.string.sort_button_descending, name));
    }

    /** tells the listener now and on every size change how much room the bar takes at the bottom */
    void setBottomReservedListener(BottomReservedListener listener) {
        mBottomReservedListener = listener;
        mBar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                notifyBottomReserved();
            }
        });
        notifyBottomReserved();
    }

    private void notifyBottomReserved() {
        int reserved = (mBar.getVisibility() == View.GONE) ? 0 : mBar.getHeight();
        if ((mBottomReservedListener != null) && (reserved != mBottomReserved)) {
            mBottomReserved = reserved;
            mBottomReservedListener.onBottomReservedChanged(reserved);
        }
    }

    private void showSortChoice() {
        PopupMenu popup = new PopupMenu(mActivity, mSortButton);
        popup.inflate(R.menu.menu_sort);
        Menu menu = popup.getMenu();
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            // the items are a single-choice group: setChecked(false) would check the item
            if (BaseQueryActivity.getSortIdOfMenuItem(item.getItemId()) == mSortId) item.setChecked(true);
        }
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                mActions.onSortChosen(item);
                return true;
            }
        });
        popup.show();
    }
}
