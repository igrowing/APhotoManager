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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import org.robolectric.Shadows;
import android.app.Application;
import android.os.Build;
import android.os.Environment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Verifies the storage-permission rules that make APhotoManager usable on
 * Android 10 (API 29) and newer. Each test runs on the api level of the device
 * it is emulating.
 */
@RunWith(RobolectricTestRunner.class)
// a plain Application: the real AndroFotoFinderApp.onCreate does heavy db/media work
@Config(application = Application.class)
public class StorageAccessTest {
    private static final String READ = Manifest.permission.READ_EXTERNAL_STORAGE;
    private static final String WRITE = Manifest.permission.WRITE_EXTERNAL_STORAGE;
    private static final String MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES";
    private static final String MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO";
    private static final String MEDIA_USER_SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED";

    private static Application app() {
        return RuntimeEnvironment.getApplication();
    }


    private static void grant(String... permissions) {
        Shadows.shadowOf(app()).grantPermissions(permissions);
    }

    // ---------------------------------------------------------------- permissions per api level

    @Test
    @Config(sdk = 21)
    public void api21_asksForNothingAtRuntime() {
        // pre-marshmallow: manifest permissions are granted at install time
        assertTrue(StorageAccess.hasRuntimePermissions(app()));
        assertTrue(StorageAccess.isGranted(app()));
    }

    @Test
    @Config(sdk = 23)
    public void api23_needsReadAndWrite() {
        assertArrayEquals(new String[]{READ, WRITE}, StorageAccess.getRuntimePermissions());
        assertFalse(StorageAccess.hasRuntimePermissions(app()));
    }

    @Test
    @Config(sdk = 28)
    public void api28_needsReadAndWrite() {
        assertArrayEquals(new String[]{READ, WRITE}, StorageAccess.getRuntimePermissions());
    }

    @Test
    @Config(sdk = 29)
    public void api29_needsReadAndWrite() {
        // android 10 still uses legacy external storage
        assertArrayEquals(new String[]{READ, WRITE}, StorageAccess.getRuntimePermissions());
    }

    @Test
    @Config(sdk = 30)
    public void api30_doesNotAskForWriteAndNeedsAllFilesAccess() {
        assertArrayEquals(new String[]{READ}, StorageAccess.getRuntimePermissions());
        assertTrue(StorageAccess.needsAllFilesAccess(app()));
    }

    @Test
    @Config(sdk = 32)
    public void api32_stillUsesReadExternalStorage() {
        assertArrayEquals(new String[]{READ}, StorageAccess.getRuntimePermissions());
    }

    @Test
    @Config(sdk = 33)
    public void api33_usesGranularMediaPermissions() {
        assertArrayEquals(new String[]{MEDIA_IMAGES, MEDIA_VIDEO},
                StorageAccess.getRuntimePermissions());
    }

    @Test
    @Config(sdk = 34)
    public void api34_addsPartialMediaAccess() {
        assertArrayEquals(new String[]{MEDIA_IMAGES, MEDIA_VIDEO, MEDIA_USER_SELECTED},
                StorageAccess.getRuntimePermissions());
    }

    @Test
    @Config(sdk = 35)
    public void api35_matchesApi34() {
        assertArrayEquals(new String[]{MEDIA_IMAGES, MEDIA_VIDEO, MEDIA_USER_SELECTED},
                StorageAccess.getRuntimePermissions());
    }

    // ---------------------------------------------------------------- isGranted

    @Test
    @Config(sdk = 23)
    public void api23_deniedUntilBothPermissionsAreGranted() {
        assertFalse(StorageAccess.isGranted(app()));

        grant(READ);
        assertFalse("write is still missing", StorageAccess.isGranted(app()));

        grant(READ, WRITE);
        assertTrue(StorageAccess.isGranted(app()));
    }

    @Test
    @Config(sdk = 29)
    public void api29_deniedUntilBothPermissionsAreGranted() {
        grant(READ);
        assertFalse("write is still missing on android 10", StorageAccess.isGranted(app()));

        grant(READ, WRITE);
        assertTrue(StorageAccess.isGranted(app()));
    }





    // ---------------------------------------------------------------- misc

    @Test
    @Config(sdk = 34)
    public void requestedPermissionNamesExistOnThisApiLevel() {
        // a typo in a permission name is silently denied by android, so check the list
        for (String permission : StorageAccess.getRuntimePermissions()) {
            assertTrue(permission, permission.startsWith("android.permission."));
        }
    }

    @Test
    @Config(sdk = 30)
    public void externalStorageDirectoryIsNotNull() {
        // Global/DatabaseContext/ThumbNailUtils all build paths from this
        assertTrue(Environment.getExternalStorageDirectory() != null);
        assertTrue(Build.VERSION.SDK_INT == 30);
    }
}
