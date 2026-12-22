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

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Bug: a photo or video deleted by another app keeps its row in the local media copy, and the
 * gallery shows it as a placeholder square (white with dots, or black for a video) for ever.
 * The gallery must forget such rows when it notices the file is gone, in the local copy only:
 * Android's MediaStore is left alone.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class MissingMediaCleanerTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private IMediaRepositoryApi oldApi;
    private SQLiteDatabase db;
    private int mediaStoreDeletes = 0;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        oldApi = FotoSql.getMediaDBApi();
        db = DatabaseHelper.getWritableDatabase(context);
        MediaContentproviderRepository mediaStore = new MediaContentproviderRepository(context) {
            @Override
            public int deleteMedia(String dbgContext, String where, String[] selectionArgs,
                                   boolean preventDeleteImageFile) {
                mediaStoreDeletes++;
                return 0;
            }
        };
        FotoSql.setMediaDBApi(new MergedMediaRepository(new MediaDBRepository(db), mediaStore));
        MissingMediaCleaner.flush(); // nothing left over from another test
    }

    @After
    public void tearDown() {
        FotoSql.setMediaDBApi(oldApi);
        DatabaseHelper.resetForTests();
    }

    @Test
    public void deletedFile_isForgottenInLocalCopyOnly() throws IOException {
        File existing = folder.newFile("kept.jpg");
        File deleted = folder.newFile("gone.mp4");
        insert(1, existing);
        insert(2, deleted);
        assertTrue(deleted.delete());

        assertFalse("an existing file must not be reported",
                MissingMediaCleaner.reportIfMissing(1, existing.getPath()));
        assertTrue("a deleted file must be reported",
                MissingMediaCleaner.reportIfMissing(2, deleted.getPath()));

        assertEquals("the deleted file's row must be removed", 1, MissingMediaCleaner.flush());
        assertTrue("the existing photo must stay", rowExists(1));
        assertFalse("the missing video must be gone", rowExists(2));
        assertEquals("MediaStore must not be touched", 0, mediaStoreDeletes);
        assertEquals("a second flush has nothing to do", 0, MissingMediaCleaner.flush());
    }

    @Test
    public void entriesWithoutPath_areNotReported() {
        assertFalse(MissingMediaCleaner.reportIfMissing(3, null));
        assertFalse(MissingMediaCleaner.reportIfMissing(4, ""));
        assertEquals(0, MissingMediaCleaner.flush());
    }

    private void insert(long id, File file) {
        ContentValues values = new ContentValues();
        values.put(FotoSql.SQL_COL_PK, id);
        values.put(FotoSql.SQL_COL_PATH, file.getPath());
        values.put(FotoSql.SQL_COL_EXT_MEDIA_TYPE, 1);
        db.insertOrThrow(MediaDBRepository.Impl.table, null, values);
    }

    private boolean rowExists(long id) {
        try (Cursor c = db.rawQuery("SELECT _id FROM " + MediaDBRepository.Impl.table + " WHERE _id = ?",
                new String[]{Long.toString(id)})) {
            return c.moveToFirst();
        }
    }
}
