/*
 * Copyright (c) 2017-2020 by k3b.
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

package com.simplytools.simplyphotos.queries;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import androidx.annotation.VisibleForTesting;

import com.simplytools.simplyphotos.autotag.AutoTagDb;
import com.simplytools.simplyphotos.transactionlog.TransactionLogSql;
import com.simplytools.simplyphotos.android.util.DatabaseContext;

/**
 * Created by k3b on 22.02.2017.
 */

/**
 * Android specific Encapsulation of the Database create/open/close/upgrade
 */
public class DatabaseHelper extends SQLiteOpenHelper {
    public static final int DATABASE_VERSION_1_TransactionLog = 1;
    public static final int DATABASE_VERSION_2_MEDIA_DB_COPY = 2;

    /** table {@link MediaCopyGpsFiller#TABLE}: which photos' EXIF was read for a position */
    public static final int DATABASE_VERSION_3_GPS_SCAN = 3;

    /** tables of {@link AutoTagDb}: what was recognized in the photos and the names of the places */
    public static final int DATABASE_VERSION_4_AUTO_TAG = 4;

    /** the photos are recognized with another model */
    public static final int DATABASE_VERSION_5_TINY_CLIP = 5;

    public static final int DATABASE_VERSION = DatabaseHelper.DATABASE_VERSION_5_TINY_CLIP;

    private static DatabaseHelper instance = null;

    public DatabaseHelper(final Context context, final String databaseName) {
        super(context, databaseName, null, DatabaseHelper.DATABASE_VERSION);
    }

    public static SQLiteDatabase getWritableDatabase(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(new DatabaseContext(context), "APhotoManager");
        }
        return instance.getWritableDatabase();
    }

    /**
     * Closes the shared database and forgets it, so the next {@link #getWritableDatabase} opens a
     * fresh one. The app never needs this; tests do, because a robolectric test must not inherit
     * a connection that the previous test's sandbox already invalidated.
     */
    @VisibleForTesting
    public static synchronized void resetForTests() {
        if (instance != null) {
            try {
                instance.close();
            } catch (RuntimeException ex) {
                // the connection may already be invalid: the point is to drop it
                Log.w(MediaDBRepository.LOG_TAG, "DatabaseHelper.resetForTests: close failed: " + ex);
            }
            instance = null;
        }
    }

    public static void version2Upgrade_RecreateMediDbCopy(final SQLiteDatabase db) {
        for (String sql : MediaDBRepository.Impl.DDL) {
            db.execSQL(sql);
        }
        version3Upgrade_RecreateGpsScan(db);
    }

    private static void version3Upgrade_RecreateGpsScan(final SQLiteDatabase db) {
        for (String sql : MediaCopyGpsFiller.DDL) {
            db.execSQL(sql);
        }
    }

    /**
     * called if database doesn-t exist yet
     */
    @Override
    public void onCreate(final SQLiteDatabase db) {
        db.execSQL(TransactionLogSql.CREATE_TABLE);

        this.version2Upgrade_RecreateMediDbCopy(db);
        version4Upgrade_CreateAutoTag(db);
    }

    @Override
    public void onUpgrade(final SQLiteDatabase db, final int oldVersion,
                          final int newVersion) {
        Log.w(this.getClass().toString(), "Upgrading database from version "
                + oldVersion + " to " + newVersion + ". (Old data is kept.)");
        if (oldVersion < DatabaseHelper.DATABASE_VERSION_2_MEDIA_DB_COPY) {
            this.version2Upgrade_RecreateMediDbCopy(db);
        } else if (oldVersion < DatabaseHelper.DATABASE_VERSION_3_GPS_SCAN) {
            version3Upgrade_RecreateGpsScan(db);
        }
        if (oldVersion < DatabaseHelper.DATABASE_VERSION_4_AUTO_TAG) {
            version4Upgrade_CreateAutoTag(db);
        } else if (oldVersion < DatabaseHelper.DATABASE_VERSION_5_TINY_CLIP) {
            AutoTagDb.renewLabels(db);
        }
    }

    /** not part of the media copy: a rebuild of the copy keeps these tables */
    @VisibleForTesting
    public static void version4Upgrade_CreateAutoTag(final SQLiteDatabase db) {
        for (String sql : AutoTagDb.DDL) {
            db.execSQL(sql);
        }
    }
}
