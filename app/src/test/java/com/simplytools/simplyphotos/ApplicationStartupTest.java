/*
 * Copyright (c) 2026 by the APhotoManager fork authors.
 *
 * This file is part of APhotoManager.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.simplytools.simplyphotos;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.android.util.StorageAccess;

/**
 * Regression test for "the app opens and collapses immediately".
 * <p>
 * This does NOT override the Application class, so the real
 * {@link AndroFotoFinderApp#onCreate()} runs exactly as it does on a phone. Before the
 * fix, that startup path rebuilt the media db copy before any storage permission
 * existed; the source query came back empty or rejected, and a finally block then
 * dereferenced a null SQLiteStatement, killing the process on android 10 and 14 alike.
 * <p>
 * Scope note: only the startup path is asserted here. Robolectric has no real
 * MediaProvider and its Environment.isExternalStorageManager() throws, so launching
 * the gallery activity itself is not a faithful test; the on-device run covers that.
 */
@RunWith(RobolectricTestRunner.class)
public class ApplicationStartupTest {

    @org.junit.After
    public void forgetSharedDatabase() {
        // the app keeps its database in a static: do not leak it into the next test
        com.simplytools.simplyphotos.queries.DatabaseHelper.resetForTests();
    }

    @Test
    @Config(sdk = 29) // android 10
    public void startsOnAndroid10() {
        assertStartupSurvives();
    }

    @Test
    @Config(sdk = 34) // android 14
    public void startsOnAndroid14() {
        assertStartupSurvives();
    }

    private void assertStartupSurvives() {
        Application app = RuntimeEnvironment.getApplication();
        assertNotNull("Application.onCreate() did not complete", app);
        assertNotNull("application context is missing", app.getApplicationContext());

        // the media db copy is only rebuilt once we may read media, never during startup
        assertFalse("startup must not claim storage access it does not have",
                StorageAccess.isGranted(app));
    }
}
