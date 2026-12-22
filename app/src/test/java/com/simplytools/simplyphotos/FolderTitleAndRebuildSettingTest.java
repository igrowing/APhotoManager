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

import android.app.AlertDialog;
import android.preference.Preference;
import android.view.Menu;
import android.view.View;
import android.widget.TextView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Testers tapped the folder name in the app bar to change the folder, not the folder icon. The
 * title now opens the folder picker and the icon is gone. The manual media db reload moved from
 * the gallery menu to the settings, behind a warning.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class FolderTitleAndRebuildSettingTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    // the app uses the platform action bar
    @SuppressWarnings("deprecation")
    public void galleryTitle_isTheFolderButton() {
        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();

        View custom = gallery.getActionBar().getCustomView();
        assertTrue("the app bar title must be our own view", custom instanceof TextView);
        assertEquals("it shows the activity title", gallery.getTitle().toString(),
                ((TextView) custom).getText().toString());

        Menu menu = Shadows.shadowOf(gallery).getOptionsMenu();
        assertNotNull("the gallery menu must exist", menu);
        assertNull("the separate folder icon is gone", menu.findItem(R.id.cmd_select_folder));

        assertTrue("tapping the title must do something", custom.performClick());
    }

    @Test
    // SettingsActivity is a platform PreferenceActivity
    @SuppressWarnings("deprecation")
    public void rebuildSetting_asksBeforeErasing() {
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(RuntimeEnvironment.getApplication(), true);
        SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class).setup().get();

        Preference rebuild = settings.findPreference("rebuildMediaDb");
        assertNotNull("the rebuild entry must be in the settings", rebuild);
        assertNull("About is in the menu, not in the settings", settings.findPreference("about"));
        rebuild.getOnPreferenceClickListener().onPreferenceClick(rebuild);

        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("a rebuild must ask first", dialog);
        assertEquals(settings.getString(R.string.settings_rebuild_media_db_warning),
                Shadows.shadowOf(dialog).getMessage().toString());
    }
}
