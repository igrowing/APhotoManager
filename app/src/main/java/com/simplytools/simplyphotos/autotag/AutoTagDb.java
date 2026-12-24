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

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.tagDB.TagSql;

/**
 * The automatic tags of the photos: what the image recognition found and the names of the place.
 * They are kept apart from the user's own tags, and apart from the media copy, so a rebuild of the
 * copy does not erase them.
 */
public final class AutoTagDb {
    static final String TABLE_LABELS = "auto_tag";
    static final String TABLE_PLACES = "auto_place";

    public static final String[] DDL = new String[]{
            // labels is null while a photo was tried but not read; "" when nothing was recognized
            "CREATE TABLE " + TABLE_LABELS + " (_id INTEGER PRIMARY KEY, size INTEGER, date_modified INTEGER,"
                    + " labels TEXT, attempts INTEGER NOT NULL, gone_since INTEGER)",
            "CREATE INDEX auto_tag_file ON " + TABLE_LABELS + "(size, date_modified)",
            "CREATE TABLE " + TABLE_PLACES + " (_id INTEGER PRIMARY KEY, latitude DOUBLE, longitude DOUBLE,"
                    + " names TEXT)",
    };

    /** a photo that can not be read, or crashes the app, is skipped after this many attempts */
    static final int MAX_ATTEMPTS = 3;

    /** tags of photos that disappeared are kept that long: an SD card may come back */
    private static final long KEEP_GONE_SECONDS = 30L * 24 * 60 * 60;

    private static final String SAME_FILE = "a.size IS f._size AND a.date_modified IS f.date_modified";
    private static final String PENDING = "f.media_type = " + FotoSql.MEDIA_TYPE_IMAGE
            + " AND (a._id IS NULL OR NOT (" + SAME_FILE + ")"
            + " OR (a.labels IS NULL AND a.attempts < " + MAX_ATTEMPTS + "))";
    private static final String FROM_PHOTOS = " FROM files f LEFT JOIN " + TABLE_LABELS + " a ON a._id = f._id ";

    /** the last part of the "any" search that is extended by the automatic tags; has one parameter */
    private static final String TITLE_LIKE = "(" + FotoSql.SQL_COL_EXT_TITLE + " like ?)";
    private static final String TITLE_OR_AUTO_TAG_LIKE = "(EXISTS (SELECT 1 FROM (SELECT ? AS word) WHERE "
            + FotoSql.SQL_COL_EXT_TITLE + " like word"
            + " OR EXISTS (SELECT 1 FROM " + TABLE_LABELS + " t WHERE t._id = files._id AND t.labels like word)"
            + " OR EXISTS (SELECT 1 FROM " + TABLE_PLACES + " p WHERE p._id = files._id AND p.names like word)))";

    /** a photo that waits for the image recognition */
    static final class Photo {
        final long id;
        final String path;
        final Long size;
        final Long dateModified;

        Photo(long id, String path, Long size, Long dateModified) {
            this.id = id;
            this.path = path;
            this.size = size;
            this.dateModified = dateModified;
        }
    }

    /** how far the image recognition is */
    public static final class Progress {
        public final int photos;
        public final int pending;

        Progress(int photos, int pending) {
            this.photos = photos;
            this.pending = pending;
        }
    }

    private AutoTagDb() {
    }

    /**
     * Lets the search for "any" text also look at the automatic tags. Done only here, where the
     * local copy is queried, so stored queries and albums stay independent of the extra tables.
     */
    public static String includeAutoTags(String sqlWhere) {
        if ((sqlWhere == null) || !sqlWhere.contains(TagSql.FILTER_EXPR_ANY_LIKE)) return sqlWhere;
        String extended = TagSql.FILTER_EXPR_ANY_LIKE.replace(TITLE_LIKE, TITLE_OR_AUTO_TAG_LIKE);
        return sqlWhere.replace(TagSql.FILTER_EXPR_ANY_LIKE, extended);
    }

    /** @return the tags as they are stored: ";dog;beach;", or "" when there are none */
    static String join(List<String> tags) {
        StringBuilder result = new StringBuilder();
        for (String tag : tags) {
            if (result.length() == 0) result.append(";");
            result.append(tag.replace(';', ' ')).append(";");
        }
        return result.toString();
    }

    /**
     * Gives photos that were moved, renamed or copied the tags of the same file, and forgets the
     * tags of photos that are gone for a long time.
     */
    static void followMovedPhotos(SQLiteDatabase db, long nowSeconds) {
        db.execSQL("INSERT OR REPLACE INTO " + TABLE_LABELS + " (_id, size, date_modified, labels, attempts)"
                + " SELECT f._id, f._size, f.date_modified, o.labels, 1" + FROM_PHOTOS
                + " JOIN " + TABLE_LABELS + " o ON o.size = f._size AND o.date_modified = f.date_modified"
                + " AND o._id <> f._id AND o.labels IS NOT NULL"
                + " WHERE f._size > 0 AND " + PENDING);

        // an empty copy is being rebuilt or has no storage access: nothing is gone
        if (count(db, "SELECT COUNT(*) FROM files") == 0) return;
        db.execSQL("UPDATE " + TABLE_LABELS + " SET gone_since = NULL"
                + " WHERE gone_since IS NOT NULL AND _id IN (SELECT _id FROM files)");
        db.execSQL("UPDATE " + TABLE_LABELS + " SET gone_since = " + nowSeconds
                + " WHERE gone_since IS NULL AND _id NOT IN (SELECT _id FROM files)");
        db.execSQL("DELETE FROM " + TABLE_LABELS + " WHERE gone_since < " + (nowSeconds - KEEP_GONE_SECONDS));
    }

    /**
     * All photos are recognized again, because the recognition has changed. The search finds the
     * old labels until then.
     */
    public static void renewLabels(SQLiteDatabase db) {
        // no file has this size, so every photo looks changed
        db.execSQL("UPDATE " + TABLE_LABELS + " SET size = -1");
    }

    /** @return the next photos to recognize, the newest first, with an id below beforeId */
    static List<Photo> nextPhotos(SQLiteDatabase db, long beforeId, int limit) {
        List<Photo> photos = new ArrayList<>(limit);
        try (Cursor c = db.rawQuery("SELECT f._id, f._data, f._size, f.date_modified" + FROM_PHOTOS
                + " WHERE f._id < " + beforeId + " AND " + PENDING
                + " ORDER BY f._id DESC LIMIT " + limit, null)) {
            while (c.moveToNext()) {
                photos.add(new Photo(c.getLong(0), c.getString(1),
                        c.isNull(2) ? null : c.getLong(2), c.isNull(3) ? null : c.getLong(3)));
            }
        }
        return photos;
    }

    /** Counts the attempt before the photo is read, so one that crashes the app is not retried forever. */
    static void startAttempt(SQLiteDatabase db, Photo photo) {
        long attempts = count(db, "SELECT IFNULL(MAX(a.attempts), 0) FROM " + TABLE_LABELS + " a"
                + " JOIN files f ON f._id = a._id WHERE a._id = " + photo.id + " AND " + SAME_FILE);
        db.execSQL("INSERT OR REPLACE INTO " + TABLE_LABELS + " (_id, size, date_modified, labels, attempts)"
                + " VALUES (?,?,?,NULL,?)", new Object[]{photo.id, photo.size, photo.dateModified, attempts + 1});
    }

    static void saveLabels(SQLiteDatabase db, Photo photo, List<String> labels) {
        db.execSQL("UPDATE " + TABLE_LABELS + " SET labels = ? WHERE _id = ?",
                new Object[]{join(labels), photo.id});
    }

    public static Progress getProgress(SQLiteDatabase db) {
        return new Progress(
                (int) count(db, "SELECT COUNT(*) FROM files WHERE media_type = " + FotoSql.MEDIA_TYPE_IMAGE),
                countPending(db));
    }

    static int countPending(SQLiteDatabase db) {
        return (int) count(db, "SELECT COUNT(*)" + FROM_PHOTOS + " WHERE " + PENDING);
    }

    /** @return what was recognized in the photo as "dog, beach", or null */
    public static String getLabels(SQLiteDatabase db, String path) {
        try (Cursor c = db.rawQuery("SELECT a.labels FROM files f JOIN " + TABLE_LABELS
                + " a ON a._id = f._id WHERE f._data = ? AND length(a.labels) > 2", new String[]{path})) {
            if (!c.moveToFirst()) return null;
            String labels = c.getString(0);
            return labels.substring(1, labels.length() - 1).replace(";", ", ");
        }
    }

    private static long count(SQLiteDatabase db, String sql) {
        try (Cursor c = db.rawQuery(sql, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }
}
