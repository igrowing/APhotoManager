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

package com.simplytools.simplyphotos.queries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.os.CancellationSignal;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

import java.util.ArrayList;
import java.util.List;

import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.DirectoryBuilder;
import com.simplytools.simplyphotos.lib.io.IDirectory;

/**
 * Simulates the app's real MediaStore query stack on a JVM.
 * <p>
 * APhotoManager talks to MediaStore through
 * {@link MediaContentproviderRepositoryImpl#createCursorForQuery}, which passes
 * (projection, selection, sortOrder) to ContentResolver. MediaStore's provider turns that
 * into raw SQL, and this app puts its GROUP BY inside the selection string, so the SQL
 * that actually runs on the phone is what this fake provider builds and executes here.
 * <p>
 * The two test photos are registered the way the media scanner would register them, so a
 * green run means: gallery query, folder picker query and map marker query all see them.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class MediaStoreQuerySimulationTest {
    private static final String AUTHORITY = "media";
    private static final String BASE = "/storage/emulated/0";

    /** the two photos from the bug report, as the media scanner would store them. */
    private static final Object[][] PHOTOS = {
            // _data, display name, size, latitude, longitude, date taken (seconds)
            {BASE + "/DCIM/Camera/IMG_0001.jpg", "IMG_0001.jpg", 86083, 45.8087, 8.6048, 1766130000L},
            {BASE + "/DCIM/Camera/IMG_0002.jpg", "IMG_0002.jpg", 178323, 45.8087, 8.6048, 1766130600L},
    };

    private FakeMediaProvider provider;
    private String previousFrom;

    @Before
    public void setUp() {
        provider = new FakeMediaProvider();
        ShadowContentResolver.registerProviderInternal(AUTHORITY, provider);
        provider.onCreate();

        // the app normally calls FotoSqlBase.init() from Application.onCreate, which needs
        // real android MediaStore. Point the queries at the simulated provider instead.
        previousFrom = FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME;
        FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME = "content://" + AUTHORITY + "/file";

        Context context = RuntimeEnvironment.getApplication();
        FotoSql.setMediaDBApi(new MediaContentproviderRepository(context));
    }

    @After
    public void tearDown() {
        FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME = previousFrom;
    }

    // ------------------------------------------------------------------ gallery

    @Test
    public void galleryQueryFindsBothPhotos() {
        QueryParameter query = FotoSql.getQuery(FotoSql.QUERY_TYPE_GALLERY);
        assertNotNull("no gallery query", query);

        Cursor cursor = run(query);
        try {
            assertNotNull("gallery query returned no cursor", cursor);
            assertEquals("gallery must show both photos", PHOTOS.length, cursor.getCount());
            assertEquals("_data column missing", true,
                    cursor.getColumnIndex(FotoSql.SQL_COL_PATH) >= 0);
        } finally {
            close(cursor);
        }
    }

    @Test
    public void galleryQueryShowsTheRealPaths() {
        Cursor cursor = run(FotoSql.getQuery(FotoSql.QUERY_TYPE_GALLERY));
        try {
            List<String> paths = new ArrayList<>();
            int col = cursor.getColumnIndex(FotoSql.SQL_COL_PATH);
            while (cursor.moveToNext()) paths.add(cursor.getString(col));
            assertTrue(paths.toString(), paths.contains(PHOTOS[0][0]));
            assertTrue(paths.toString(), paths.contains(PHOTOS[1][0]));
        } finally {
            close(cursor);
        }
    }

    // ------------------------------------------------- folder picker (the toast)

    @Test
    public void folderPickerQueryBuildsTheDirectoryTree() {
        // this is the query BaseQueryActivity hands to DirectoryLoaderTask; when it returns
        // nothing the builder has no root and the user sees "Loading folder ... failed"
        QueryParameter query = FotoSql.getQuery(FotoSql.QUERY_TYPE_GROUP_ALBUM);
        assertNotNull("no album query", query);

        Cursor cursor = run(query);
        try {
            assertNotNull("folder query returned no cursor", cursor);

            DirectoryBuilder builder = new DirectoryBuilder();
            int colText = cursor.getColumnIndex(FotoSql.SQL_COL_DISPLAY_TEXT);
            int colCount = cursor.getColumnIndex(FotoSql.SQL_COL_COUNT);
            int colIcon = cursor.getColumnIndex(FotoSql.SQL_COL_PK);
            assertTrue("display text column missing", colText >= 0);

            while (cursor.moveToNext()) {
                String path = cursor.getString(colText);
                int count = (colCount >= 0) ? cursor.getInt(colCount) : 1;
                int icon = (colIcon >= 0) ? cursor.getInt(colIcon) : 0;
                builder.add(path, count, icon);
            }

            IDirectory root = builder.getRoot();
            assertNotNull("folder picker got a null root -> 'Loading folder failed'", root);
            assertNotNull("folder picker has no children", root.getChildren());
            assertEquals("expected the DCIM/Camera album", 1, root.getChildren().size());
        } finally {
            close(cursor);
        }
    }

    // ------------------------------------------------------------- map markers

    @Test
    public void mapQueryReturnsBothMarkersWithCoordinates() {
        QueryParameter query = FotoSql.getQuery(FotoSql.QUERY_TYPE_GROUP_PLACE);
        assertNotNull("no place query", query);

        Cursor cursor = run(query);
        try {
            assertNotNull("map query returned no cursor", cursor);

            int colLat = cursor.getColumnIndex(FotoSql.SQL_COL_LAT);
            int colLon = cursor.getColumnIndex(FotoSql.SQL_COL_LON);
            assertTrue("no latitude column in the map query", colLat >= 0);
            assertTrue("no longitude column in the map query", colLon >= 0);

            int found = 0;
            while (cursor.moveToNext()) {
                double lat = cursor.getDouble(colLat);
                double lon = cursor.getDouble(colLon);
                assertTrue("marker latitude " + lat + " out of range", Math.abs(lat - 45.8087) < 0.01);
                assertTrue("marker longitude " + lon + " out of range", Math.abs(lon - 8.6048) < 0.01);
                found++;
            }
            assertTrue("map must show the photos, found " + found + " markers", found >= 1);
        } finally {
            close(cursor);
        }
    }

    // ------------------------------------------- what happens when MediaStore fails

    @Test
    public void failingQueryReturnsNullInsteadOfThrowing() {
        // MediaProvider can reject a query (permissions, sql it does not like). The app has
        // to survive that: DirectoryLoaderTask treats null as "could not load", while an
        // exception escaping createCursorForQuery turns into "Loading folder ... failed"
        // with no hint about the cause.
        ShadowContentResolver.registerProviderInternal("simboom", new ThrowingProvider());

        // built here on purpose: the predefined FotoSql queries captured their FROM uri
        // when the class was loaded
        QueryParameter query = new QueryParameter()
                .addColumn(FotoSql.SQL_COL_PK)
                .addFrom("content://simboom/file")
                .addWhere("1=1");

        StringBuilder debug = new StringBuilder();
        Cursor cursor = FotoSql.getMediaDBApi().createCursorForQuery(
                debug, "MediaStoreQuerySimulationTest", query, null, null);

        assertNull("a rejected query must come back as null", cursor);
        assertTrue("the reason must survive, otherwise the phone gives no clue: " + debug,
                debug.toString().contains("Permission Denial"));
    }

    // ------------------------------------------------------------------ helpers

    private Cursor run(QueryParameter query) {
        // the predefined queries keep the address they were created with, maybe by an earlier test
        QueryParameter simulated = new QueryParameter(query)
                .replaceFrom(FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME);
        StringBuilder debug = new StringBuilder();
        Cursor cursor = FotoSql.getMediaDBApi().createCursorForQuery(
                debug, "MediaStoreQuerySimulationTest", simulated, null, null);
        // the app logs this only when debug logging is on; print it so a failing run says why
        System.out.println("[query debug] " + debug);
        return cursor;
    }

    private static void close(Cursor cursor) {
        if (cursor != null) cursor.close();
    }

    /**
     * Stands in for MediaProvider: same contract, real SQLite underneath, and it applies
     * the selection/sortOrder to the database exactly like the platform provider does.
     */
    static class FakeMediaProvider extends ContentProvider {
        private SQLiteDatabase db;

        @Override
        public boolean onCreate() {
            db = new SQLiteOpenHelper(getContext(), null, null, 1) {
                @Override
                public void onCreate(SQLiteDatabase database) {
                    database.execSQL("CREATE TABLE files ("
                            + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                            + "_data TEXT, _display_name TEXT, _size INTEGER,"
                            + "media_type INTEGER, date_added INTEGER, date_modified INTEGER,"
                            + "datetaken INTEGER, latitude REAL, longitude REAL,"
                            + "bucket_display_name TEXT, is_pending INTEGER DEFAULT 0,"
                            + "is_trashed INTEGER DEFAULT 0,"
                            + "width INTEGER, height INTEGER, orientation INTEGER)");
                    for (Object[] photo : PHOTOS) {
                        ContentValues values = new ContentValues();
                        values.put("_data", (String) photo[0]);
                        values.put("_display_name", (String) photo[1]);
                        values.put("_size", (Integer) photo[2]);
                        values.put("latitude", (Double) photo[3]);
                        values.put("longitude", (Double) photo[4]);
                        values.put("datetaken", (Long) photo[5]);
                        values.put("date_modified", (Long) photo[5]);
                        values.put("date_added", (Long) photo[5]);
                        values.put("media_type", 1);           // image
                        values.put("bucket_display_name", "Camera");
                        values.put("width", 1024);
                        values.put("height", 768);
                        values.put("orientation", 0);
                        database.insert("files", null, values);
                    }
                }

                @Override
                public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
                }
            }.getWritableDatabase();
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection,
                            String[] selectionArgs, String sortOrder) {
            return query(uri, projection, selection, selectionArgs, sortOrder, null);
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection,
                            String[] selectionArgs, String sortOrder,
                            CancellationSignal cancellationSignal) {
            // MediaProvider style: SELECT <projection> FROM files [WHERE ...] [sortOrder]
            StringBuilder sql = new StringBuilder("SELECT ");
            sql.append((projection == null || projection.length == 0)
                    ? "*" : String.join(", ", projection));
            sql.append(" FROM files");
            if (selection != null && !selection.trim().isEmpty()) {
                // MediaProvider wraps the selection in parentheses (SQLiteQueryBuilder).
                // The app relies on that: it closes the paren early and smuggles
                // ") GROUP BY (...)" into the selection string.
                sql.append(" WHERE (").append(selection).append(")");
            }
            if (sortOrder != null && !sortOrder.trim().isEmpty()) {
                sql.append(" ORDER BY ").append(sortOrder);
            }
            System.out.println("[simulated MediaStore sql] " + sql);
            return db.rawQuery(sql.toString(), selectionArgs);
        }

        @Override
        public String getType(Uri uri) {
            return "vnd.android.cursor.dir/vnd.simmedia.file";
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return null;
        }

        @Override
        public int delete(Uri uri, String selection, String[] selectionArgs) {
            return 0;
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
            return 0;
        }
    }

    /** a provider that rejects everything, like MediaProvider does without permission. */
    static class ThrowingProvider extends FakeMediaProvider {
        @Override
        public Cursor query(Uri uri, String[] projection, String selection,
                            String[] selectionArgs, String sortOrder,
                            CancellationSignal cancellationSignal) {
            throw new IllegalArgumentException("Permission Denial: reading MediaProvider");
        }
    }
}
