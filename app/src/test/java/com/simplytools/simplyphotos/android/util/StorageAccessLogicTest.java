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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The permission matrix of {@link StorageAccess} without any android runtime.
 * <p>
 * Plain JUnit on purpose: this is the logic that decides whether the gallery can
 * work at all, so it must be cheap and certain to run, and it must not depend on
 * an emulator or on Robolectric shadows.
 */
public class StorageAccessLogicTest {

    // ---------------------------------------------------------------- api < 30: no all files access involved

    @Test
    public void android6_deniedWithoutRuntimePermission() {
        assertFalse(StorageAccess.isGranted(23, false, false));
    }

    @Test
    public void android6_grantedWithRuntimePermission() {
        assertTrue(StorageAccess.isGranted(23, true, false));
    }

    @Test
    public void android10_grantedWithRuntimePermission() {
        assertTrue(StorageAccess.isGranted(29, true, false));
    }

    @Test
    public void android10_doesNotNeedAllFilesAccess() {
        assertFalse(StorageAccess.needsAllFilesAccess(29, false));
    }

    // ---------------------------------------------------------------- api 30+: all files access decides

    @Test
    public void android11_runtimePermissionAloneIsNotEnough() {
        assertFalse(StorageAccess.isGranted(30, true, false));
    }

    @Test
    public void android11_allFilesAccessAloneIsEnough() {
        assertTrue(StorageAccess.isGranted(30, false, true));
    }

    @Test
    public void android11_allFilesAccessIsNeeded() {
        assertTrue(StorageAccess.needsAllFilesAccess(30, false));
        assertFalse(StorageAccess.needsAllFilesAccess(30, true));
    }

    @Test
    public void android11_bothGrantsIsGranted() {
        assertTrue(StorageAccess.isGranted(30, true, true));
    }

    @Test
    public void android11_nothingGrantedIsDenied() {
        assertFalse(StorageAccess.isGranted(30, false, false));
    }

    // ---------------------------------------------------------------- newer api levels

    @Test
    public void android13_needsBothAllFilesAndMediaPermissions() {
        // reported on a real phone: with only "File access" granted the gallery stayed
        // empty, because MediaStore hides other apps' media without READ_MEDIA_*
        assertFalse(StorageAccess.isGranted(33, false, true));
        assertFalse(StorageAccess.isGranted(33, true, false));
        assertTrue(StorageAccess.isGranted(33, true, true));
    }

    @Test
    public void android13_mediaPermissionsAloneAreNotEnoughForFileManagement() {
        assertFalse(StorageAccess.isGranted(33, true, false));
    }

    @Test
    public void android14_needsBothAllFilesAndMediaPermissions() {
        // reported on a real phone: with only "File access" granted the gallery stayed
        // empty, because MediaStore hides other apps' media without READ_MEDIA_*
        assertFalse(StorageAccess.isGranted(34, false, true));
        assertFalse(StorageAccess.isGranted(34, true, false));
        assertTrue(StorageAccess.isGranted(34, true, true));
    }

    @Test
    public void android15_needsBothAllFilesAndMediaPermissions() {
        // reported on a real phone: with only "File access" granted the gallery stayed
        // empty, because MediaStore hides other apps' media without READ_MEDIA_*
        assertFalse(StorageAccess.isGranted(35, false, true));
        assertFalse(StorageAccess.isGranted(35, true, false));
        assertTrue(StorageAccess.isGranted(35, true, true));
    }

    @Test
    public void android15_deniedWithoutAnyGrant() {
        assertFalse(StorageAccess.isGranted(35, false, false));
    }
}
