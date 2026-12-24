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

import android.app.Activity;
import android.graphics.Rect;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import com.simplytools.simplyphotos.R;

/**
 * The half-transparent toolbar over the photo: Share, Fav./Tag, Edit, Info, Delete and Slideshow.
 * In portrait it is a bar at the bottom (layout/bar_photo), in landscape a rail on the right
 * (layout-land/bar_photo), so it never covers the histogram.
 *
 * <p>Each button runs the options-menu command of the same meaning. The commands stay in the
 * menu, hidden from the overflow, so their handlers and locked mode (fewer commands) are kept in
 * one place: a button whose command is not in the menu is not shown.</p>
 *
 * <p>Fav./Tag is different: a tap switches the favorite, a long press opens the tags.
 * The command "Tags" stays in the overflow, too: a long press is easy to miss.</p>
 */
class PhotoToolbar {
    /** runs the menu command with the given id */
    interface CommandRunner {
        void runCommand(int menuItemId);

        /** the star was tapped */
        void toggleFavorite();

        /** the star was pressed long */
        void editTags();
    }

    /** is told how much room the toolbar takes at the bottom of the screen */
    interface BottomReservedListener {
        void onBottomReservedChanged(int px);
    }

    /** pairs of {button id, menu item id} */
    private static final int[][] BUTTON_COMMANDS = {
            {R.id.bar_share, R.id.menu_item_share},
            {R.id.bar_edit, R.id.action_edit},
            {R.id.bar_delete, R.id.cmd_delete},
            {R.id.bar_details, R.id.cmd_details},
            {R.id.bar_slideshow, R.id.action_slideshow},
    };

    private final View mBar;
    private final TextView mFavoriteButton;
    private final TextView mSlideshowButton;
    private final boolean mIsRail;
    private int mBottomReserved = -1;

    PhotoToolbar(Activity activity, final CommandRunner runner) {
        mBar = activity.findViewById(R.id.photo_bar);
        if (mBar == null) {
            throw new IllegalStateException("the layout has no photo_bar");
        }
        mSlideshowButton = (TextView) mBar.findViewById(R.id.bar_slideshow);
        mFavoriteButton = (TextView) mBar.findViewById(R.id.bar_favorite);
        mIsRail = activity.getResources().getBoolean(R.bool.photo_bar_is_rail);

        for (final int[] buttonCommand : BUTTON_COMMANDS) {
            mBar.findViewById(buttonCommand[0]).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runner.runCommand(buttonCommand[1]);
                }
            });
        }
        mFavoriteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runner.toggleFavorite();
            }
        });
        mFavoriteButton.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                runner.editTags();
                return true;
            }
        });
    }

    TextView getFavoriteButton() {
        return mFavoriteButton;
    }

    /**
     * Shows the buttons whose command is in the menu and takes those commands out of the
     * overflow. Everything else goes into the overflow, so the app bar shows only the file name
     * and the menu button.
     */
    void bindMenu(Menu menu) {
        for (int[] buttonCommand : BUTTON_COMMANDS) {
            MenuItem item = menu.findItem(buttonCommand[1]);
            mBar.findViewById(buttonCommand[0]).setVisibility((item != null) ? View.VISIBLE : View.GONE);
            if (item != null) item.setVisible(false);
        }
        mFavoriteButton.setVisibility((menu.findItem(R.id.cmd_edit_tags) != null) ? View.VISIBLE : View.GONE);
        for (int i = 0; i < menu.size(); i++) {
            menu.getItem(i).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        }
    }

    /**
     * Shows or hides the toolbar. A hidden toolbar keeps its room, so the histogram and the
     * video controls above it do not jump each time the photo is tapped.
     */
    void setShown(boolean shown) {
        mBar.setVisibility(shown ? View.VISIBLE : View.INVISIBLE);
    }

    boolean isShown() {
        return mBar.getVisibility() == View.VISIBLE;
    }

    /** true if the screen position is on the visible toolbar */
    boolean contains(float rawX, float rawY) {
        if (!isShown()) return false;
        Rect bounds = new Rect();
        return mBar.getGlobalVisibleRect(bounds) && bounds.contains((int) rawX, (int) rawY);
    }

    void setSlideshowRunning(boolean running) {
        mSlideshowButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                0, running ? R.drawable.ic_bar_pause : R.drawable.ic_bar_play, 0, 0);
    }

    /** tells the listener now and on every size change how much room the bar takes at the bottom */
    void setBottomReservedListener(final BottomReservedListener listener) {
        mBar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                notifyBottomReserved(listener);
            }
        });
        notifyBottomReserved(listener);
    }

    private void notifyBottomReserved(BottomReservedListener listener) {
        // the rail stands on the right edge and takes nothing from the bottom
        int reserved = mIsRail ? 0 : mBar.getHeight();
        if (reserved != mBottomReserved) {
            mBottomReserved = reserved;
            listener.onBottomReservedChanged(reserved);
        }
    }
}
