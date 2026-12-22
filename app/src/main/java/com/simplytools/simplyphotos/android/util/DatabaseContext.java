/*
 * Copyright (c) 2017 by k3b.
 *
 * This file is part of AndroFotoFinder / #APhotoManager.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.simplytools.simplyphotos.android.util;

import java.io.File;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

public class DatabaseContext extends ContextWrapper {
    private static final String DEBUG_CONTEXT = "DatabaseContext";

    /** null: ask the platform. non-null: simulated "All files access" state (unit tests). */
    private final Boolean allFilesAccessOverride;

    public DatabaseContext(final Context base) {
        this(base, null);
    }

    /**
     * @param allFilesAccessOverride for unit tests only; null means ask the platform.
     *                               {@link android.os.Environment#isExternalStorageManager()}
     *                               cannot be emulated on a plain JVM.
     */
    DatabaseContext(final Context base, final Boolean allFilesAccessOverride) {
        super(base);
        this.allFilesAccessOverride = allFilesAccessOverride;
    }

    @Override
    public File getDatabasePath(final String name) {
        File result = getSharedStorageDatabasePath(name);
        if (result == null) {
            // android 11+ without "All files access": shared storage is not writable yet.
            // Fall back to the app private database directory so that the app can start
            // and show its "grant storage access" dialog instead of crashing.
            result = super.getDatabasePath(name);
            final File parent = result.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
        }

        if (Log.isLoggable(DatabaseContext.DEBUG_CONTEXT, Log.INFO)) {
            Log.i(DatabaseContext.DEBUG_CONTEXT, "getDatabasePath(" + name
                    + ") = " + result.getAbsolutePath());
        }

        return result;
    }

    /** @return the database file on shared storage or null if shared storage is not writable. */
    private File getSharedStorageDatabasePath(final String name) {
        // #155 android-10+ : MANAGE_EXTERNAL_STORAGE is required to write there
        if (hasAllFilesAccess() == false) {
            return null;
        }

        final File sdcard = Environment.getExternalStorageDirectory();
        if (sdcard == null) return null;

        String dbfile = sdcard.getAbsolutePath() + File.separator + "databases"
                + File.separator + name;
        if (!dbfile.endsWith(".db")) {
            dbfile += ".db";
        }

        final File result = new File(dbfile);
        final File parent = result.getParentFile();
        if (parent != null) {
            if (!parent.exists() && !parent.mkdirs()) {
                return null;
            }
            if (!parent.canWrite()) {
                return null;
            }
        }
        return result;
    }

    /** this version is called for android devices < api-11 */
    @Override
    public SQLiteDatabase openOrCreateDatabase(final String name,
                                               final int mode, final SQLiteDatabase.CursorFactory factory) {
        final SQLiteDatabase result = SQLiteDatabase.openOrCreateDatabase(
                this.getDatabasePath(name), null);
        // SQLiteDatabase result = super.openOrCreateDatabase(name, mode,
        // factory);
        if (Log.isLoggable(DatabaseContext.DEBUG_CONTEXT, Log.INFO)) {
            Log.i(DatabaseContext.DEBUG_CONTEXT, "openOrCreateDatabase(" + name
                    + ",,) = " + result.getPath());
        }
        return result;
    }

    /** this version is called for android devices >= api-11 */
    @Override
    public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory, DatabaseErrorHandler errorHandler) {
        return openOrCreateDatabase(name,mode, factory);
    }

    /** true if this app may write anywhere on shared storage (android 11+ only). */
    private boolean hasAllFilesAccess() {
        if (Build.VERSION.SDK_INT < 30) return true;
        if (allFilesAccessOverride != null) return allFilesAccessOverride;
        return StorageAccess.isAllFilesAccessGranted();
    }
}
