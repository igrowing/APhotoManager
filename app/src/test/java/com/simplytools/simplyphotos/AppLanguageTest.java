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
import android.content.res.Configuration;
import android.content.res.Resources;
import android.preference.PreferenceManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.backup.BackupActivity;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import java.util.Locale;

import static org.junit.Assert.assertEquals;

/** Bug: with a language chosen in Settings, some screens kept the language of the phone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class AppLanguageTest {
    private Locale phoneLocale;

    @Before
    public void setUp() {
        phoneLocale = Locale.getDefault();
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putString(Global.PREF_KEY_USER_LOCALE, "de").commit();
    }

    @After
    public void tearDown() {
        Locale.setDefault(phoneLocale);
        DatabaseHelper.resetForTests();
    }

    @Test
    public void settingsTitle_isInTheChosenLanguage() {
        assertEquals("Einstellungen", create(SettingsActivity.class).getTitle().toString());
    }

    @Test
    public void titleFromTheManifest_isInTheChosenLanguage() {
        assertEquals("Datensicherung in Zip-Datei", create(BackupActivity.class).getTitle().toString());
    }

    /** a WebView sets the language of the resources back to the one of the phone */
    @Test
    public void languageIsRestored_whenTheScreenComesBack() {
        ActivityController<SearchActivity> search = Robolectric.buildActivity(SearchActivity.class).setup().pause();
        Resources resources = search.get().getResources();
        Configuration phone = new Configuration(resources.getConfiguration());
        phone.setLocale(Locale.ENGLISH);
        resources.updateConfiguration(phone, resources.getDisplayMetrics());

        search.resume();

        assertEquals("Karte", search.get().getString(R.string.bar_map_label));
    }

    private static Activity create(Class<? extends Activity> screen) {
        return Robolectric.buildActivity(screen).create().get();
    }
}
