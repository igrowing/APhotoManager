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

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Central place for "can this app see the user's photos on shared storage?"
 * <p>
 * APhotoManager works with real file paths (rename/move/copy/delete/backup), so it
 * needs more than the MediaStore read permissions:
 * <ul>
 *   <li>API 21-28: READ/WRITE_EXTERNAL_STORAGE runtime permissions are enough.</li>
 *   <li>API 29 (Android 10): the same runtime permissions plus
 *       {@code android:requestLegacyExternalStorage="true"} in the manifest.</li>
 *   <li>API 30+ (Android 11+): only the "All files access" special permission
 *       ({@code MANAGE_EXTERNAL_STORAGE}) allows file path based photo management.
 *       It is granted by the user on a system settings screen, not by a dialog.</li>
 * </ul>
 */
public final class StorageAccess {
    /** requestCode for the ordinary runtime permissions. */
    public static final int REQUEST_RUNTIME = 0x5D2;

    private StorageAccess() {
    }

    /** the runtime permissions this app needs on the current api level. */
    public static String[] getRuntimePermissions() {
        List<String> result = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            // Android 13+: granular media permissions instead of READ_EXTERNAL_STORAGE
            result.add("android.permission.READ_MEDIA_IMAGES");
            result.add("android.permission.READ_MEDIA_VIDEO");
            if (Build.VERSION.SDK_INT >= 34) {
                result.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
            }
        } else {
            result.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (Build.VERSION.SDK_INT <= 29) {
                // only meaningful up to android 10; ignored on android 11+
                result.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        }
        return result.toArray(new String[0]);
    }

    /** true if all runtime permissions are already granted. */
    public static boolean hasRuntimePermissions(Context context) {
        if (Build.VERSION.SDK_INT < 23) {
            // android 5.x grants the manifest permissions at install time
            return true;
        }
        for (String permission : getRuntimePermissions()) {
            if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    /** true if "All files access" is required but not granted (android 11+ only). */
    public static boolean needsAllFilesAccess(Context context) {
        return needsAllFilesAccess(Build.VERSION.SDK_INT, isAllFilesAccessGranted());
    }

    /**
     * true if the app can read and write the photos on shared storage
     * (i.e. it can do more than just read a MediaStore thumbnail).
     */
    public static boolean isGranted(Context context) {
        return isGranted(Build.VERSION.SDK_INT, hasRuntimePermissions(context),
                isAllFilesAccessGranted());
    }

    /**
     * The permission decision without any android api access, so the whole matrix
     * can be unit tested (see StorageAccessLogicTest).
     *
     * @param sdkInt                     Build.VERSION.SDK_INT of the device
     * @param runtimePermissionsGranted  result of {@link #hasRuntimePermissions(Context)}
     * @param allFilesAccessGranted      result of {@link #isAllFilesAccessGranted()}
     */
    static boolean isGranted(int sdkInt, boolean runtimePermissionsGranted,
                             boolean allFilesAccessGranted) {
        if (sdkInt >= 33) {
            // android 13+ : "All files access" only opens the file system. MediaStore keeps
            // hiding other apps' photos until READ_MEDIA_IMAGES/VIDEO are granted, and the
            // gallery, the folder picker and the map are all built from MediaStore, so both
            // grants are required. (Reported on a real phone: only "File access" was asked
            // for, and the gallery stayed empty.)
            return runtimePermissionsGranted && allFilesAccessGranted;
        }
        // android 11/12 : "All files access" alone is the strongest grant, and it is required
        // for the file path based rename/move/copy/delete features
        if (sdkInt >= 30) {
            return allFilesAccessGranted;
        }
        return runtimePermissionsGranted;
    }

    /** see {@link #isGranted(int, boolean, boolean)} */
    static boolean needsAllFilesAccess(int sdkInt, boolean allFilesAccessGranted) {
        return (sdkInt >= 30) && !allFilesAccessGranted;
    }

    /**
     * Asks the platform for the android 11+ "All files access" state.
     * Isolated in its own method because {@link Environment#isExternalStorageManager()}
     * cannot be emulated on a JVM (it needs a real AppOps service).
     */
    public static boolean isAllFilesAccessGranted() {
        if (Build.VERSION.SDK_INT < 30) return false;
        try {
            return Environment.isExternalStorageManager();
        } catch (RuntimeException ex) {
            // no app-ops service (i.e. a plain JVM): treat as not granted
            return false;
        }
    }

    /**
     * Starts whatever is needed to obtain storage access.
     *
     * @return true if a permission request or a system dialog was started.
     */
    public static boolean requestIfNeeded(final Activity activity) {
        if (isGranted(activity)) return false;

        boolean asked = false;

        // ask for the runtime permissions first. on android 13+ these are READ_MEDIA_IMAGES/
        // VIDEO and they are what makes MediaStore show the user's photos at all. the old code
        // returned right after the "All files access" dialog and never asked for them.
        if (!hasRuntimePermissions(activity) && (Build.VERSION.SDK_INT >= 23)) {
            activity.requestPermissions(getRuntimePermissions(), REQUEST_RUNTIME);
            asked = true;
        }

        if (needsAllFilesAccess(activity)) {
            // android 11+ : needed for the file path based rename/move/copy/delete features
            showAllFilesAccessDialog(activity);
            asked = true;
        }

        return asked;
    }

    /** explains why the app needs "All files access" and opens the system settings screen. */
    public static void showAllFilesAccessDialog(final Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle("Storage access needed")
                .setMessage("APhotoManager manages photos as real files (rename, move, copy, delete, "
                        + "backup, exif edit). Android 11 and newer only allow this with the "
                        + "\"All files access\" permission.\n\n"
                        + "Tap Settings and enable \"Allow management of all files\" for this app.")
                .setPositiveButton("Settings", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openAllFilesAccessSettings(activity);
                    }
                })
                .setNegativeButton("Not now", null)
                .show();
    }

    /** opens the "All files access" screen for this app (android 11+). */
    public static void openAllFilesAccessSettings(Activity activity) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (Exception ex) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Exception ex2) {
                // nothing else we can do
            }
        }
    }
}
