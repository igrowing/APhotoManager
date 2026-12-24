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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.pm.ComponentInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Guards the merged AndroidManifest against regressions: these are the declarations
 * that make the app installable and usable on Android 10 and newer.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class ManifestTest {
    private static Application app() {
        return RuntimeEnvironment.getApplication();
    }

    private static PackageInfo packageInfo() throws Exception {
        return app().getPackageManager()
                .getPackageInfo(app().getPackageName(), PackageManager.GET_PERMISSIONS);
    }

    private static List<String> requestedPermissions() throws Exception {
        String[] permissions = packageInfo().requestedPermissions;
        assertNotNull("no permissions in the merged manifest", permissions);
        return Arrays.asList(permissions);
    }

    /** privacy.md promises it: no library reports the use of the app to its maker */
    @Test
    public void noLibrarySendsUsageStatistics() throws Exception {
        PackageInfo info = app().getPackageManager().getPackageInfo(app().getPackageName(),
                PackageManager.GET_SERVICES | PackageManager.GET_PROVIDERS | PackageManager.GET_RECEIVERS);
        List<ComponentInfo> components = new ArrayList<>();
        if (info.services != null) components.addAll(Arrays.asList(info.services));
        if (info.providers != null) components.addAll(Arrays.asList(info.providers));
        if (info.receivers != null) components.addAll(Arrays.asList(info.receivers));
        assertFalse(components.isEmpty());
        for (ComponentInfo component : components) {
            String name = component.name.toLowerCase(Locale.ROOT);
            assertFalse(name, name.contains("telemetry") || name.contains("datatransport")
                    || name.contains("analytics") || name.startsWith("com.google."));
        }
    }

    @Test
    public void declaresAllFilesAccess() throws Exception {
        // android 11+: without this the gallery cannot manage photo files
        assertTrue(requestedPermissions().contains("android.permission.MANAGE_EXTERNAL_STORAGE"));
    }

    @Test
    public void declaresGranularMediaPermissions() throws Exception {
        // android 13+ replaces READ_EXTERNAL_STORAGE with these
        List<String> permissions = requestedPermissions();
        assertTrue(permissions.contains("android.permission.READ_MEDIA_IMAGES"));
        assertTrue(permissions.contains("android.permission.READ_MEDIA_VIDEO"));
    }

    @Test
    public void declaresPartialMediaAccessForApi34() throws Exception {
        assertTrue(requestedPermissions()
                .contains("android.permission.READ_MEDIA_VISUAL_USER_SELECTED"));
    }

    @Test
    @Config(sdk = 28)
    public void api28_stillRequestsTheLegacyStoragePermissions() throws Exception {
        // android 6-9 have nothing else
        List<String> permissions = requestedPermissions();
        assertTrue(permissions.contains("android.permission.READ_EXTERNAL_STORAGE"));
        assertTrue(permissions.contains("android.permission.WRITE_EXTERNAL_STORAGE"));
    }

    @Test
    public void api34_writeExternalStorageIsCappedAtApi29() throws Exception {
        // maxSdkVersion=29 in the manifest: android 11+ must use all-files access instead
        assertFalse(requestedPermissions().contains("android.permission.WRITE_EXTERNAL_STORAGE"));
    }

    @Test
    public void api34_readExternalStorageIsCappedAtApi32() throws Exception {
        // maxSdkVersion=32: replaced by the granular media permissions above
        assertFalse(requestedPermissions().contains("android.permission.READ_EXTERNAL_STORAGE"));
    }

    @Test
    public void cameraPermissionIsNotNeeded() throws Exception {
        // the camera is opened through an external camera app (ACTION_IMAGE_CAPTURE),
        // so declaring CAMERA would only add a pointless prompt
        assertFalse(requestedPermissions().contains("android.permission.CAMERA"));
    }

    @Test
    public void targetsApi34AndStillSupportsApi21() throws Exception {
        int target = packageInfo().applicationInfo.targetSdkVersion;
        int min = packageInfo().applicationInfo.minSdkVersion;

        assertEquals("targetSdk", 34, target);
        assertEquals("minSdk", 21, min);
    }

    @Test
    public void noInstallBlockingMaxSdkVersion() throws Exception {
        // the original fork capped the install at api 28, which is why android 10+
        // refused to install it at all. maxSdkVersion is an @hide field, so it has to
        // be read reflectively; on a JVM that cannot see it the test is skipped.
        java.lang.reflect.Field field;
        try {
            field = packageInfo().applicationInfo.getClass().getField("maxSdkVersion");
        } catch (NoSuchFieldException ex) {
            org.junit.Assume.assumeTrue("maxSdkVersion not visible on this runtime", false);
            return;
        }
        assertEquals("maxSdkVersion must not be set", 0, field.getInt(packageInfo().applicationInfo));
    }

    @Test
    public void fileProviderIsRegistered() {
        // outgoing share/edit intents go through this on android 7+
        assertNotNull("FileProvider authority not found in the merged manifest",
                app().getPackageManager().resolveContentProvider(
                        app().getPackageName() + ".fileprovider", 0));
    }

    @Test
    public void packageNameIsTheDebugApplicationId() {
        assertEquals("com.simplytools.simplyphotos.debug", app().getPackageName());
        assertNotNull(app().getApplicationInfo());
    }

    @Test
    public void applicationContextIsAvailable() {
        Context context = app().getApplicationContext();
        assertNotNull(context);
        assertEquals(app(), context);
    }
}
