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
package com.simplytools.simplyphotos.autotag;

import android.database.sqlite.SQLiteDatabase;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class SearchWordsLoaderTest {
    @Test
    public void wordsComeFromTagsRecognitionPlacesAndNames_butNotFromPrivatePhotos() {
        try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
            DatabaseHelper.version2Upgrade_RecreateMediDbCopy(db);
            DatabaseHelper.version4Upgrade_CreateAutoTag(db);
            db.execSQL("INSERT INTO files (_id, _data, media_type, tags) VALUES"
                    + " (1, '/storage/emulated/0/Holiday/1.jpg', 1, ';favorite;'),"
                    + " (2, '/storage/emulated/0/Holiday/2.mp4', 3, NULL),"
                    + " (3, '/storage/emulated/0/Secret/3.jpg', 1001, ';hidden;')");
            db.execSQL("INSERT INTO auto_tag (_id, labels, attempts) VALUES (1, ';Dog;', 1), (3, ';Cat;', 1)");
            db.execSQL("INSERT INTO auto_place (_id, names) VALUES (1, ';Rome;Italy;')");

            assertEquals("[favorite (1), Holiday (2), Dog (1), Italy (1), Rome (1)]",
                    SearchWordsLoader.loadWords(db).toString());
        }
    }
}
