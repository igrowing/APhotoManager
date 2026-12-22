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

package com.simplytools.simplyphotos.android.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.os.Environment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;

/**
 * The photo database lives on shared storage for backwards compatibility, but on
 * Android 11+ that path is not writable until the user grants "All files access".
 * These tests pin down the fallback that keeps the app from crashing at startup.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class)
public class DatabaseContextTest {
    private static Application app() {
        return RuntimeEnvironment.getApplication();
    }


    private static DatabaseContext sut() {
        // no override: asks the platform (not usable on a JVM, see the tests below)
        return new DatabaseContext(app());
    }

    /** @param allFilesAccess what the app-op should report */
    private static DatabaseContext sut(boolean allFilesAccess) {
        return new DatabaseContext(app(), allFilesAccess);
    }

    @Test
    @Config(sdk = 29)
    public void api29_usesSharedStorage() {
        // android 10 with legacy external storage: keep the historical location
        File result = sut().getDatabasePath("FotoSql");

        assertTrue(result.getAbsolutePath(),
                result.getAbsolutePath().startsWith(
                        Environment.getExternalStorageDirectory().getAbsolutePath()
                                + File.separator + "databases"));
    }

    @Test
    @Config(sdk = 30)
    public void api30_withoutAllFilesAccess_fallsBackToPrivateStorage() {
        File result = sut(false).getDatabasePath("FotoSql");
        File privatePath = app().getDatabasePath("FotoSql");

        assertEquals(privatePath.getAbsolutePath(), result.getAbsolutePath());
        assertFalse("must not point at shared storage", result.getAbsolutePath()
                .startsWith(Environment.getExternalStorageDirectory().getAbsolutePath()));
    }

    @Test
    @Config(sdk = 30)
    public void api30_withAllFilesAccess_usesSharedStorage() {
        File result = sut(true).getDatabasePath("FotoSql");

        assertTrue(result.getAbsolutePath(),
                result.getAbsolutePath().startsWith(
                        Environment.getExternalStorageDirectory().getAbsolutePath()
                                + File.separator + "databases"));
    }

    @Test
    @Config(sdk = 34)
    public void api34_withoutAllFilesAccess_fallsBackToPrivateStorage() {
        File result = sut(false).getDatabasePath("FotoSql");

        assertEquals(app().getDatabasePath("FotoSql").getAbsolutePath(),
                result.getAbsolutePath());
    }

    @Test
    @Config(sdk = 34)
    public void dbFileNameGetsTheDbSuffix() {
        File result = sut(true).getDatabasePath("FotoSql");

        assertNotNull(result.getName());
        assertTrue(result.getName(), result.getName().endsWith(".db"));
    }

    @Test
    @Config(sdk = 34)
    public void alreadySuffixedNameIsNotDoubled() {
        File result = sut(true).getDatabasePath("FotoSql.db");

        assertEquals("FotoSql.db", result.getName());
    }
}
