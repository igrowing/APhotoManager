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
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.text.TextUtils;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

import com.simplytools.simplyphotos.tagDB.TagSql;

/**
 * Carries what only this app keeps about a photo (tags, rating, description, position) over to
 * its new row. Saving a photo replaces the file and MediaStore gives the new file a new id, so for
 * a sync the old photo is gone and another one was added, maybe only in the next sync.
 */
final class AppOwnedColumns {
    private static final String[] COLUMNS = {
            TagSql.SQL_COL_EXT_TAGS, FotoSql.SQL_COL_EXT_RATING, TagSql.SQL_COL_EXT_DESCRIPTION,
            TagSql.SQL_COL_EXT_XMP_LAST_MODIFIED_DATE, FotoSql.SQL_COL_LAT, FotoSql.SQL_COL_LON};
    private static final int MAX_REMEMBERED = 5000;

    /** by the path of the photo; the oldest are forgotten first */
    private static final Map<String, ContentValues> sRemembered = new LinkedHashMap<String, ContentValues>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ContentValues> eldest) {
            return size() > MAX_REMEMBERED;
        }
    };

    private AppOwnedColumns() {
    }

    /** Call before the rows are deleted. Photos whose file is really gone are not remembered. */
    static synchronized void remember(SQLiteDatabase db, String whereIds) {
        String anyValue = " IS NOT NULL OR ";
        String hasValue = TextUtils.join(anyValue, COLUMNS) + " IS NOT NULL";
        try (Cursor c = db.rawQuery("SELECT " + FotoSql.SQL_COL_PATH + "," + TextUtils.join(",", COLUMNS)
                + " FROM files WHERE " + whereIds + " AND (" + hasValue + ")", null)) {
            while (c.moveToNext()) {
                String path = c.getString(0);
                if ((path == null) || !new File(path).exists()) continue;
                ContentValues values = new ContentValues();
                DatabaseUtils.cursorRowToContentValues(c, values);
                values.remove(FotoSql.SQL_COL_PATH);
                sRemembered.put(path, values);
            }
        }
    }

    /** Call after the rows were inserted. */
    static synchronized void restore(SQLiteDatabase db, String whereIds) {
        if (sRemembered.isEmpty()) return;
        try (Cursor c = db.rawQuery("SELECT _id," + FotoSql.SQL_COL_PATH + " FROM files WHERE " + whereIds, null)) {
            while (c.moveToNext()) {
                ContentValues values = sRemembered.remove(c.getString(1));
                if (values != null) db.update("files", values, "_id=" + c.getLong(0), null);
            }
        }
    }
}
