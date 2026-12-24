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

import android.Manifest;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.os.CancellationSignal;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.queries.FotoSqlBase;
import com.simplytools.simplyphotos.lib.database.QueryParameter;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Reproduces the reported bug: on a fresh install the app indexes the photos quickly,
 * yet the gallery stays empty until the app is restarted.
 *
 * <p>The reason is the local media-db copy: it is filled at startup, but on a fresh
 * install that happens before the storage permission has been answered, so the copy is
 * still empty when the gallery runs its query. Restarting the app filled it and the
 * photos appeared.</p>
 *
 * <p>Runs as Android 10 (api 29), where the runtime storage permissions are the gate.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class FirstLaunchEmptyGalleryTest {
    private static final int PHOTO_COUNT = 5;
    private static FakeMediaStore provider;
    private Context context;

    @Before
    public void setUp() {
        // route the media queries at the fake MediaStore, whatever loaded FotoSql first
        FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME = "content://media/external/file";

        context = RuntimeEnvironment.getApplication();
        provider = new FakeMediaStore(context);
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", provider);

        // a fresh install: the local copy is created while the permission is still missing,
        // so nothing is copied into it yet
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(context, true);

        // the user answers the permission dialog
        Shadows.shadowOf((Application) context).grantPermissions(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE);
    }

    @org.junit.After
    public void forgetSharedDatabase() {
        // the app keeps its database in a static: do not leak it into the next test
        com.simplytools.simplyphotos.queries.DatabaseHelper.resetForTests();
    }

    @Test
    public void firstLaunch_galleryIsEmptyUntilTheMediaDbIsRebuilt() {
        // the reported bug: MediaStore has the photos, the gallery still shows nothing
        assertEquals("fresh install: the gallery query must find nothing before the rebuild",
                0, countPhotos());

        // what the app now does once storage access is granted
        assertTrue("the rebuild must report that it runs, so the gallery can wait for it",
                AndroFotoFinderApp.ensureMediaDbRebuilt(context));
        waitForRebuild();
        // else nothing, not even a progress animation, can be drawn while the photos are read
        assertNotEquals(Looper.getMainLooper().getThread(), provider.queryThread);

        assertEquals("after the rebuild the same query must see every photo",
                PHOTO_COUNT, countPhotos());

        // and it must not run again on every resume
        assertFalse("a populated db must not trigger another rebuild",
                AndroFotoFinderApp.ensureMediaDbRebuilt(context));
    }

    /** Feature: while the photos are read for the first time, the gallery says so. */
    @Test
    public void firstLaunch_galleryShowsThatItReadsThePhotos() {
        provider.answer = new CountDownLatch(1);
        ActivityController<FotoGalleryActivity> gallery = Robolectric.buildActivity(FotoGalleryActivity.class);
        View loading = gallery.setup().get().findViewById(R.id.media_db_loading);
        assertEquals(View.VISIBLE, loading.getVisibility());

        provider.answer.countDown();
        waitForRebuild();
        assertEquals(View.GONE, loading.getVisibility());
        assertEquals(PHOTO_COUNT, countPhotos());
        gallery.pause().stop().destroy();
    }

    /** runs what the background work posts to the ui thread until the copy is filled */
    private static void waitForRebuild() {
        final CountDownLatch done = new CountDownLatch(1);
        AndroFotoFinderApp.getMediaContent2DbUpdateService().whenRebuilt(new Runnable() {
            @Override
            public void run() {
                done.countDown();
            }
        });
        final long end = System.currentTimeMillis() + 10000;
        while ((done.getCount() > 0) && (System.currentTimeMillis() < end)) {
            SystemClock.sleep(10);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals("the photos were not read in time", 0, done.getCount());
    }

    private long countPhotos() {
        return FotoSql.getCount(new QueryParameter().addWhere("1 = 1"));
    }

    /** Minimal MediaStore stand-in: a real sqlite table holding {@link #PHOTO_COUNT} rows. */
    static class FakeMediaStore extends ContentProvider {
        private SQLiteDatabase db;
        /** the thread of the last query */
        volatile Thread queryThread;
        /** background queries wait until this is open, null: they do not wait */
        volatile CountDownLatch answer;

        FakeMediaStore(Context context) {
            SQLiteOpenHelper helper = new SQLiteOpenHelper(context, null, null, 1) {
                @Override
                public void onCreate(SQLiteDatabase d) {
                    d.execSQL("CREATE TABLE files (_id INTEGER PRIMARY KEY, _data TEXT, _display_name TEXT,"
                            + " _size INTEGER, media_type INTEGER, datetaken INTEGER, date_added INTEGER,"
                            + " date_modified INTEGER, latitude REAL, longitude REAL, width INTEGER,"
                            + " height INTEGER, orientation INTEGER, duration INTEGER, bookmark INTEGER,"
                            + " title TEXT, description TEXT, mime_type TEXT, tags TEXT, volume TEXT)");
                    // the copy skips entries of files that are gone, so the photos must exist
                    java.io.File camera = new java.io.File(System.getProperty("java.io.tmpdir"), "fake-camera");
                    camera.mkdirs();
                    for (int i = 1; i <= PHOTO_COUNT; i++) {
                        java.io.File photo = new java.io.File(camera, "IMG_" + i + ".jpg");
                        try {
                            photo.createNewFile();
                        } catch (java.io.IOException ex) {
                            throw new IllegalStateException("cannot create " + photo, ex);
                        }
                        photo.deleteOnExit();
                        d.execSQL("INSERT INTO files (_id,_data,_display_name,_size,media_type,datetaken,"
                                + "date_added,date_modified,latitude,longitude,width,height,orientation,mime_type)"
                                + " VALUES (" + i + ", '" + photo.getPath().replace('\\', '/')
                                + "', 'IMG_" + i + ".jpg', 1000, 1, 1700000000" + i + ", 1700000000"
                                + ", 1700000000, 45.5" + i + ", 8.5" + i + ", 4000, 3000, 0, 'image/jpeg')");
                    }
                }

                @Override
                public void onUpgrade(SQLiteDatabase d, int o, int n) { }
            };
            db = helper.getWritableDatabase();
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args,
                            String sortOrder, CancellationSignal signal) {
            queryThread = Thread.currentThread();
            if ((answer != null) && (queryThread != Looper.getMainLooper().getThread())) {
                try {
                    answer.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    throw new IllegalStateException(ex);
                }
            }
            StringBuilder sql = new StringBuilder("SELECT ");
            sql.append((projection == null) ? "*" : android.text.TextUtils.join(",", projection));
            sql.append(" FROM files");
            if (selection != null && !selection.trim().isEmpty()) sql.append(" WHERE (").append(selection).append(")");
            if (sortOrder != null && !sortOrder.trim().isEmpty()) sql.append(" ORDER BY ").append(sortOrder);
            System.out.println("[fakestore] " + sql + "  args=" + java.util.Arrays.toString(args));
            try {
                return db.rawQuery(sql.toString(), args);
            } catch (RuntimeException ex) {
                System.out.println("[fakestore] FAILED: " + ex);
                throw ex;
            }
        }

        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
            return query(u, p, s, a, o, null);
        }
        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
        @Override public boolean onCreate() { return true; }
    }
}
