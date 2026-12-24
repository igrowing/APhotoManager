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
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.R;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Feature: Share, Edit, Info, Delete and Slideshow move from the photo menu to a toolbar over
 * the photo, at the bottom in portrait and as a rail on the right in landscape.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class PhotoToolbarTest {
    private static final int[] BUTTONS = {
            R.id.bar_share, R.id.bar_favorite, R.id.bar_edit, R.id.bar_details, R.id.bar_delete, R.id.bar_slideshow};

    private Activity activity;
    private final List<Integer> commands = new ArrayList<>();
    private PhotoToolbar toolbar;
    private int favoriteTaps = 0;
    private int longPresses = 0;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setContentView(R.layout.activity_image_view_pager);
        toolbar = new PhotoToolbar(activity, new PhotoToolbar.CommandRunner() {
            @Override
            public void runCommand(int menuItemId) {
                commands.add(menuItemId);
            }

            @Override
            public void toggleFavorite() {
                favoriteTaps++;
            }

            @Override
            public void editTags() {
                longPresses++;
            }
        });
    }

    @Test
    public void buttonsRunTheirMenuCommands() {
        for (int button : BUTTONS) activity.findViewById(button).performClick();

        int[] expected = {R.id.menu_item_share, R.id.action_edit, R.id.cmd_details, R.id.cmd_delete,
                R.id.action_slideshow};
        assertEquals(expected.length, commands.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], (int) commands.get(i));
        }
        assertEquals(1, favoriteTaps);
    }

    @Test
    public void star_longPressOpensTheTags() {
        assertTrue(activity.findViewById(R.id.bar_favorite).performLongClick());

        assertEquals(1, longPresses);
        assertEquals("not a tap, too", 0, favoriteTaps);
    }

    @Test
    public void buttonsAreInOrder() {
        ViewGroup row = (ViewGroup) activity.findViewById(R.id.bar_share).getParent();
        for (int i = 0; i < BUTTONS.length; i++) {
            assertEquals(BUTTONS[i], row.getChildAt(i).getId());
        }
    }

    @Test
    public void removedCommandsStayRemoved() {
        assertNull(menu(R.menu.menu_image_commands).findItem(R.id.cmd_show_geo_as));
        View page = activity.getLayoutInflater().inflate(R.layout.pager_item_image, null);
        assertNull("no floating button on top of the photo", page.findViewById(R.id.cmd_any));
    }

    @Test
    public void theCommandsLeaveTheOverflow() {
        Menu menu = menu(R.menu.menu_image_detail, R.menu.menu_image_commands);
        toolbar.bindMenu(menu);

        for (int button : BUTTONS) {
            assertEquals(View.VISIBLE, activity.findViewById(button).getVisibility());
        }
        assertFalse(menu.findItem(R.id.menu_item_share).isVisible());
        assertFalse(menu.findItem(R.id.cmd_delete).isVisible());
        assertTrue("a long press is easy to miss", menu.findItem(R.id.cmd_edit_tags).isVisible());
        assertTrue("other commands stay in the overflow", menu.findItem(R.id.menu_item_rename).isVisible());
    }

    @Test
    public void locked_showsOnlyWhatTheLockedMenuHas() {
        toolbar.bindMenu(menu(R.menu.menu_image_detail_locked));

        assertEquals(View.VISIBLE, activity.findViewById(R.id.bar_slideshow).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.bar_share).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.bar_favorite).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.bar_edit).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.bar_delete).getVisibility());
    }

    @Test
    public void hiddenToolbar_keepsItsRoomButTakesNoTouch() {
        toolbar.setShown(false);
        View bar = activity.findViewById(R.id.photo_bar);
        assertEquals("the histogram above it must not jump", View.INVISIBLE, bar.getVisibility());
        assertFalse(toolbar.isShown());
        assertFalse(toolbar.contains(0, 0));

        toolbar.setShown(true);
        assertTrue(toolbar.isShown());
    }

    @Test
    @Config(qualifiers = "port")
    public void portrait_barAtTheBottom() {
        View bar = activity.findViewById(R.id.photo_bar);
        assertTrue(bar instanceof LinearLayout);
        assertEquals(LinearLayout.HORIZONTAL, ((LinearLayout) bar).getOrientation());
        assertEquals(Gravity.BOTTOM, ((FrameLayout.LayoutParams) bar.getLayoutParams()).gravity);
        assertFalse(activity.getResources().getBoolean(R.bool.photo_bar_is_rail));
    }

    @Test
    @Config(qualifiers = "land")
    public void landscape_railOnTheRight_thatScrollsWhenTooShort() {
        View bar = activity.findViewById(R.id.photo_bar);
        assertTrue("the buttons keep their size and scroll", bar instanceof ScrollView);
        assertEquals(Gravity.END, ((FrameLayout.LayoutParams) bar.getLayoutParams()).gravity);
        assertTrue("it starts below the app bar", ((FrameLayout.LayoutParams) bar.getLayoutParams()).topMargin > 0);
        assertTrue(activity.getResources().getBoolean(R.bool.photo_bar_is_rail));

        final int[] reserved = {-1};
        toolbar.setBottomReservedListener(new PhotoToolbar.BottomReservedListener() {
            @Override
            public void onBottomReservedChanged(int px) {
                reserved[0] = px;
            }
        });
        assertEquals("the rail takes nothing from the bottom", 0, reserved[0]);
    }

    private Menu menu(int... menuResources) {
        PopupMenu popup = new PopupMenu(activity, activity.findViewById(R.id.view_pager));
        for (int res : menuResources) popup.inflate(res);
        return popup.getMenu();
    }
}
