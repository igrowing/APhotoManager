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

package com.simplytools.simplyphotos.queries;

import android.Manifest;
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
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;

import java.io.File;
import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The local media copy used to change only through a manual "(re)load media database": photos
 * other apps added, moved or deleted did not show up. A sync must bring it in line with
 * MediaStore and keep the data only this app holds (tags) on the rows it updates.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class MediaCopySyncTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Context context;
    private FakeMediaStore provider;
    private SQLiteDatabase mediaStore;
    private SQLiteDatabase copy;

    @Before
    public void setUp() throws IOException {
        FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME = "content://media/external/file";
        context = RuntimeEnvironment.getApplication();
        provider = new FakeMediaStore(context);
        mediaStore = provider.db;
        ShadowContentResolver.registerProviderInternal("media", provider);
        Shadows.shadowOf((Application) context).grantPermissions(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE);

        for (int id = 1; id <= 3; id++) addToMediaStore(id, folder.newFile("IMG_" + id + ".jpg"));

        // creates the local copy and fills it from the fake MediaStore
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(context, true);
        copy = DatabaseHelper.getWritableDatabase(context);
        assertEquals("setup: the copy must start equal to MediaStore", 3, count(copy));
    }

    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void sync_addsRemovesAndUpdates_andKeepsTags() throws IOException {
        copy.execSQL("UPDATE files SET tags = 'holiday' WHERE _id = 2");

        mediaStore.execSQL("DELETE FROM files WHERE _id = 1");              // deleted by another app
        File moved = folder.newFile("moved.jpg");
        mediaStore.execSQL("UPDATE files SET _data = '" + path(moved) + "' WHERE _id = 2"); // moved
        addToMediaStore(4, folder.newFile("restored.jpg"));                    // old date, new to us
        File gone = folder.newFile("gone.jpg");
        addToMediaStore(5, gone);
        assertTrue(gone.delete());                                             // stale MediaStore entry

        MediaDBRepository.SyncResult result = MediaDBRepository.Impl.syncMediaCopy(context, copy);

        assertNotNull("the sync must run", result);
        assertEquals("removed", 1, result.removed);
        assertEquals("added (the missing file is skipped)", 1, result.added);
        assertEquals("updated", 1, result.updated);
        assertFalse(exists(1));
        assertTrue(exists(3));
        assertTrue(exists(4));
        assertFalse("a MediaStore entry without file must not be copied", exists(5));
        assertEquals("the moved photo gets its new path", path(moved), value(2, "_data"));
        assertEquals("tags only this app keeps must survive the update", "holiday", value(2, "tags"));

        assertFalse("a second sync has nothing to do",
                MediaDBRepository.Impl.syncMediaCopy(context, copy).hasChanges());
    }

    /**
     * Bug: tags, rating and description disappeared from the gallery after a photo was edited.
     * Saving replaces the file, and MediaStore gives the new file a new id.
     */
    @Test
    public void savedPhotoWithNewId_keepsTagsRatingAndDescription() {
        copy.execSQL("UPDATE files SET tags = ';favorite;', bookmark = 4, description = 'zoo' WHERE _id = 2");
        mediaStore.execSQL("UPDATE files SET _id = 12 WHERE _id = 2");
        MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertFalse(exists(2));
        assertEquals(";favorite;", value(12, "tags"));
        assertEquals("4", value(12, "bookmark"));
        assertEquals("zoo", value(12, "description"));
    }

    @Test
    public void savedPhotoThatIsGoneForOneSync_keepsItsTags() throws IOException {
        File photo = new File(value(2, "_data"));
        copy.execSQL("UPDATE files SET tags = ';favorite;' WHERE _id = 2");
        mediaStore.execSQL("DELETE FROM files WHERE _id = 2");
        MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertFalse(exists(2));

        addToMediaStore(12, photo);
        MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertEquals(";favorite;", value(12, "tags"));
    }

    @Test
    public void newPhotoInPlaceOfADeletedOne_doesNotGetItsTags() throws IOException {
        File photo = new File(value(2, "_data"));
        copy.execSQL("UPDATE files SET tags = ';favorite;' WHERE _id = 2");
        mediaStore.execSQL("DELETE FROM files WHERE _id = 2");
        assertTrue(photo.delete());
        MediaDBRepository.Impl.syncMediaCopy(context, copy);

        assertTrue(photo.createNewFile());
        addToMediaStore(12, photo);
        MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertNull(value(12, "tags"));
    }

    /** Bug: one big transaction blocked every other reader until the whole sync was done. */
    @Test
    public void bigSync_savesInSteps_andTheNextOneDoesTheRest() {
        for (int id = 100; id < 1300; id++) {
            copy.execSQL("INSERT INTO files (_id, _data) VALUES (" + id + ", '/gone/" + id + ".jpg')");
        }
        copy.execSQL("CREATE TRIGGER fail BEFORE DELETE ON files WHEN old._id = 1200"
                + " BEGIN SELECT RAISE(ABORT, 'interrupted'); END");

        MediaDBRepository.SyncResult result = MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertNotNull("the gallery must learn about the finished steps", result);
        assertEquals(1000, result.removed);
        assertEquals(3 + 200, count(copy));

        copy.execSQL("DROP TRIGGER fail");
        assertEquals(200, MediaDBRepository.Impl.syncMediaCopy(context, copy).removed);
        assertEquals(3, count(copy));
    }

    /**
     * The old row of an edited photo must stay until the new one is saved: the tags would be lost
     * if android ended the app between the two steps.
     */
    @Test
    public void interruptedSync_keepsTheTagsOfASavedPhoto() {
        copy.execSQL("UPDATE files SET tags = ';favorite;' WHERE _id = 2");
        mediaStore.execSQL("UPDATE files SET _id = 12 WHERE _id = 2");
        mediaStore.execSQL("DELETE FROM files WHERE _id = 1");
        provider.failingRows = "in (12)";

        MediaDBRepository.SyncResult result = MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertEquals("the deleted photo is done", 1, result.removed);
        assertFalse(exists(1));
        assertEquals(";favorite;", value(2, "tags"));

        provider.failingRows = null;
        MediaDBRepository.Impl.syncMediaCopy(context, copy);
        assertFalse(exists(2));
        assertEquals(";favorite;", value(12, "tags"));
    }

    @Test
    public void syncThatFailsAtOnce_changesNothing() {
        mediaStore.execSQL("UPDATE files SET _id = 12 WHERE _id = 2");
        provider.failingRows = "in (12)";
        assertNull(MediaDBRepository.Impl.syncMediaCopy(context, copy));
        assertTrue(exists(2));
    }

    @Test
    public void emptyMediaStore_isNotTakenAsEverythingDeleted() {
        mediaStore.execSQL("DELETE FROM files");

        assertNull(MediaDBRepository.Impl.syncMediaCopy(context, copy));
        assertEquals(3, count(copy));
    }

    private void addToMediaStore(long id, File file) {
        mediaStore.execSQL("INSERT INTO files (_id, _data, _display_name, _size, media_type, datetaken,"
                + " date_added, date_modified, width, height, orientation, mime_type) VALUES (" + id
                + ", '" + path(file) + "', '" + file.getName() + "', 1000, 1, 1700000000000, 1700000000,"
                + " 1700000000, 4000, 3000, 0, 'image/jpeg')");
    }

    private static String path(File file) {
        return file.getPath().replace('\\', '/');
    }

    private static long count(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT count(*) FROM files", null)) {
            c.moveToFirst();
            return c.getLong(0);
        }
    }

    private boolean exists(long id) {
        return value(id, "_id") != null;
    }

    private String value(long id, String column) {
        try (Cursor c = copy.rawQuery("SELECT " + column + " FROM files WHERE _id = " + id, null)) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** MediaStore stand-in over a real sqlite table that the test can change between syncs. */
    static class FakeMediaStore extends ContentProvider {
        final SQLiteDatabase db;
        /** a query whose selection contains this fails, null: none */
        String failingRows = null;

        FakeMediaStore(Context context) {
            SQLiteOpenHelper helper = new SQLiteOpenHelper(context, null, null, 1) {
                @Override
                public void onCreate(SQLiteDatabase d) {
                    d.execSQL("CREATE TABLE files (_id INTEGER PRIMARY KEY, _data TEXT, _display_name TEXT,"
                            + " _size INTEGER, media_type INTEGER, datetaken INTEGER, date_added INTEGER,"
                            + " date_modified INTEGER, latitude REAL, longitude REAL, width INTEGER,"
                            + " height INTEGER, orientation INTEGER, duration INTEGER, bookmark INTEGER,"
                            + " title TEXT, description TEXT, mime_type TEXT, tags TEXT)");
                }

                @Override
                public void onUpgrade(SQLiteDatabase d, int oldVersion, int newVersion) {
                    throw new UnsupportedOperationException("in-memory test db is never upgraded");
                }
            };
            db = helper.getWritableDatabase();
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args,
                            String sortOrder, CancellationSignal signal) {
            if ((failingRows != null) && (selection != null) && selection.contains(failingRows)) {
                throw new IllegalStateException("interrupted");
            }
            StringBuilder sql = new StringBuilder("SELECT ");
            sql.append((projection == null) ? "*" : android.text.TextUtils.join(",", projection));
            sql.append(" FROM files");
            if ((selection != null) && !selection.trim().isEmpty()) sql.append(" WHERE (").append(selection).append(")");
            if ((sortOrder != null) && !sortOrder.trim().isEmpty()) sql.append(" ORDER BY ").append(sortOrder);
            return db.rawQuery(sql.toString(), args);
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
            return query(uri, projection, selection, args, sortOrder, null);
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return null;
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return 0;
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return 0;
        }

        @Override
        public boolean onCreate() {
            return true;
        }
    }
}
