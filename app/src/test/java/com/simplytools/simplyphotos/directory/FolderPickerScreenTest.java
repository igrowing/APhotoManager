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

package com.simplytools.simplyphotos.directory;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.Toolbar;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.io.Directory;
import com.simplytools.simplyphotos.queries.FotoSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The folder picker was a small old style dialog. It is now a full Material screen: a top bar
 * with close and title, the path bar and tree, and at the bottom a large OK button with the
 * sample photo to its right.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class FolderPickerScreenTest {
    // DialogFragment and its fragment manager are the platform ones the app uses
    @SuppressWarnings("deprecation")
    @Test
    public void picker_isAFullMaterialScreen() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        DirectoryPickerFragment picker = new DirectoryPickerFragment();
        Directory root = new Directory("/", null, 0);
        new Directory("DCIM", root, 3);
        picker.defineDirectoryNavigation(root, FotoSql.QUERY_TYPE_GROUP_ALBUM, "/DCIM");
        picker.show(activity.getFragmentManager(), "picker");
        activity.getFragmentManager().executePendingTransactions();

        Dialog dialog = picker.getDialog();
        assertNotNull("shown as a dialog", dialog);
        assertEquals("full screen wide", WindowManager.LayoutParams.MATCH_PARENT,
                dialog.getWindow().getAttributes().width);
        assertEquals("full screen high", WindowManager.LayoutParams.MATCH_PARENT,
                dialog.getWindow().getAttributes().height);

        View view = picker.getView();
        Toolbar toolbar = (Toolbar) view.findViewById(R.id.folder_toolbar);
        assertEquals(View.VISIBLE, toolbar.getVisibility());
        assertTrue("the title is in the top bar", toolbar.getTitle().length() > 0);

        View ok = view.findViewById(R.id.cmd_ok);
        assertEquals(View.VISIBLE, ok.getVisibility());
        float density = activity.getResources().getDisplayMetrics().density;
        assertTrue("a large OK button", ok.getLayoutParams().height >= Math.round(56 * density));
        assertEquals("OK takes the free width", 1f, ((LinearLayout.LayoutParams) ok.getLayoutParams()).weight, 0f);

        ViewGroup bar = (ViewGroup) view.findViewById(R.id.folder_pick_bar);
        assertEquals("the sample photo sits right of the buttons", R.id.image,
                bar.getChildAt(bar.getChildCount() - 1).getId());
    }
}
