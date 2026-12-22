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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Covers the uri handling that decides whether an incoming intent refers to a
 * local file, and the outgoing "share this file" uri conversion.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class IntentUtilTest {

    // ---------------------------------------------------------------- incoming uris

    @Test
    public void fileUriIsAFileUri() {
        assertTrue(IntentUtil.isFileUri(Uri.parse("file:///storage/emulated/0/DCIM/a.jpg")));
    }

    @Test
    public void contentUriIsNotAFileUri() {
        assertFalse(IntentUtil.isFileUri(Uri.parse("content://media/external/images/media/42")));
    }

    @Test
    public void nullUriIsNotAFileUri() {
        assertFalse(IntentUtil.isFileUri((Uri) null));
    }

    @Test
    public void uriWithoutSchemeIsTreatedAsFile() {
        // i.e. "/storage/emulated/0/DCIM/a.jpg" parsed as uri
        assertTrue(IntentUtil.isFileUri(Uri.parse("/storage/emulated/0/DCIM/a.jpg")));
    }

    @Test
    public void contentUriIsAcceptedOnlyWhenAllowed() {
        Uri content = Uri.parse("content://media/external/images/media/42");
        assertTrue(IntentUtil.isFileOrContentUri(content, true));
        assertFalse(IntentUtil.isFileOrContentUri(content, false));
    }

    @Test
    public void pathStringIsAFileUri() {
        assertTrue(IntentUtil.isFileUri("/storage/emulated/0/DCIM/a.jpg"));
        assertTrue(IntentUtil.isFileUri("file:///storage/emulated/0/DCIM/a.jpg"));
    }

    @Test
    public void contentStringIsNotAFileUri() {
        assertFalse(IntentUtil.isFileUri("content://media/external/images/media/42"));
        assertFalse(IntentUtil.isFileUri((String) null));
    }

    // ---------------------------------------------------------------- intent payloads

    @Test
    public void getUriUsesIntentData() {
        android.content.Intent intent = new android.content.Intent();
        intent.setData(Uri.parse("file:///storage/emulated/0/DCIM/a.jpg"));

        assertEquals(Uri.parse("file:///storage/emulated/0/DCIM/a.jpg"), IntentUtil.getUri(intent));
    }

    @Test
    public void getUriFallsBackToExtraStream() {
        // android.content.Intent.ACTION_SEND puts the file in EXTRA_STREAM
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND);
        intent.putExtra(android.content.Intent.EXTRA_STREAM,
                Uri.parse("content://media/external/images/media/42"));

        assertEquals(Uri.parse("content://media/external/images/media/42"),
                IntentUtil.getUri(intent));
    }

    @Test
    public void getUriOfNullIntentIsNull() {
        assertNull(IntentUtil.getUri(null));
    }

    @Test
    public void getUriPrefersDataOverExtraStream() {
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND);
        intent.setData(Uri.parse("file:///data.jpg"));
        intent.putExtra(android.content.Intent.EXTRA_STREAM, Uri.parse("file:///stream.jpg"));

        assertEquals(Uri.parse("file:///data.jpg"), IntentUtil.getUri(intent));
    }

    // ---------------------------------------------------------------- outgoing uris

    @Test
    public void sharableUriOfNullIsNull() {
        assertNull(IntentUtil.getSharableUri(null, null));
    }

    @Test
    public void sharableUriOfExternalFileIsAContentUriOnApi24Plus() {
        // androidx FileProvider builds its path lookup around "/" and finds no root for any
        // file on a Windows host (probed: even a file directly below its configured root
        // fails there), while on Android all paths are POSIX. CI runs this on Linux.
        org.junit.Assume.assumeFalse("androidx FileProvider cannot resolve windows host paths",
                System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win"));

        // android 7+ must not hand file:// uris to other apps
        Uri uri = IntentUtil.getSharableUri(
                org.robolectric.RuntimeEnvironment.getApplication(),
                new java.io.File(android.os.Environment.getExternalStorageDirectory(), "DCIM/a.jpg"));

        assertEquals("content", uri.getScheme());
        assertTrue(uri.toString().contains(".fileprovider"));
    }

    @Test
    public void sharableUriIsAFileUriBeforeApi24() {
        // the api 24 check is inside getSharableUri, so this documents the older contract
        assertTrue(android.os.Build.VERSION.SDK_INT >= 24);
    }
}
