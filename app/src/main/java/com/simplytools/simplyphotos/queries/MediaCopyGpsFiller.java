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

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Android 10+ MediaStore no longer returns latitude and longitude, so the local media copy gets
 * none from it. This reads them from the photos' EXIF instead.
 *
 * <p>Table {@link #TABLE} remembers which photo was read at which date_modified, so photos
 * without a position are not read again on every start, but are when the file changes.</p>
 */
public final class MediaCopyGpsFiller {
    static final String TABLE = "gps_scan";

    /** part of the media copy: recreated with it, so a rebuilt copy is read again */
    static final String[] DDL = new String[]{
            "DROP TABLE IF EXISTS " + TABLE,
            "CREATE TABLE " + TABLE + " (_id INTEGER PRIMARY KEY, date_modified INTEGER)",
    };

    /** photos read between two writes: the lock is held only for the write */
    private static final int CHUNK_SIZE = 200;

    private static final String SQL_NEXT_CHUNK = "SELECT f._id, f._data, f.date_modified FROM files f"
            + " LEFT JOIN " + TABLE + " g ON g._id = f._id"
            + " WHERE f.media_type = " + FotoSql.MEDIA_TYPE_IMAGE + " AND f.latitude IS NULL"
            + " AND (g._id IS NULL OR g.date_modified IS NOT f.date_modified)"
            + " ORDER BY f._id LIMIT " + CHUNK_SIZE;

    /** reads the position of a photo */
    interface GpsReader {
        /** @return {latitude, longitude}, or null when the photo has none */
        double[] read(String path) throws IOException;
    }

    static final GpsReader EXIF_READER = new GpsReader() {
        @Override
        public double[] read(String path) throws IOException {
            return new ExifInterface(path).getLatLong();
        }
    };

    private MediaCopyGpsFiller() {
    }

    /**
     * {@link #fill(SQLiteDatabase, GpsReader, Object, Runnable)} with the photos' EXIF.
     *
     * @param onFound run on the calling thread after each part that gave photos a position
     */
    public static int fill(SQLiteDatabase db, Object lock, Runnable onFound) {
        return fill(db, EXIF_READER, lock, onFound);
    }

    static int fill(SQLiteDatabase db, GpsReader reader, Object lock) {
        return fill(db, reader, lock, null);
    }

    /**
     * Reads the position of every photo in the copy that has none and was not read since it last
     * changed. Slow for a large copy that was never read: run it in the background.
     *
     * @param onFound   run after each part that gave photos a position, or null
     * @param lock held while writing, so the copy is not changed by a sync at the same time
     * @return how many photos got a position
     */
    static int fill(SQLiteDatabase db, GpsReader reader, Object lock, Runnable onFound) {
        synchronized (lock) {
            db.execSQL("DELETE FROM " + TABLE + " WHERE _id NOT IN (SELECT _id FROM files)");
        }
        int found = 0;
        int unreadable = 0;
        List<Object[]> chunk;
        while (!(chunk = nextChunk(db)).isEmpty()) {
            List<double[]> positions = new ArrayList<>(chunk.size());
            for (Object[] row : chunk) {
                double[] position = null;
                try {
                    position = valid(reader.read((String) row[1]));
                } catch (IOException | RuntimeException ex) {
                    unreadable++;
                    if (unreadable == 1) Log.w(MediaDBRepository.LOG_TAG, "no gps from " + row[1], ex);
                }
                positions.add(position);
            }
            int foundInChunk = write(db, chunk, positions, lock);
            found += foundInChunk;
            if ((foundInChunk > 0) && (onFound != null)) onFound.run();
        }
        if (unreadable > 0) {
            Log.w(MediaDBRepository.LOG_TAG, "gps fill: " + unreadable + " photos could not be read");
        }
        return found;
    }

    /** @return the position when it is a real one, else null */
    static double[] valid(double[] latLon) {
        if ((latLon == null) || (latLon.length != 2)) return null;
        double lat = latLon[0];
        double lon = latLon[1];
        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        if ((Math.abs(lat) > 90) || (Math.abs(lon) > 180)) return null;
        // what cameras without a fix write
        if ((lat == 0) && (lon == 0)) return null;
        return latLon;
    }

    /** @return {_id, _data, date_modified} rows */
    private static List<Object[]> nextChunk(SQLiteDatabase db) {
        List<Object[]> rows = new ArrayList<>(CHUNK_SIZE);
        try (Cursor c = db.rawQuery(SQL_NEXT_CHUNK, null)) {
            while (c.moveToNext()) {
                rows.add(new Object[]{c.getLong(0), c.getString(1), c.isNull(2) ? null : c.getLong(2)});
            }
        }
        return rows;
    }

    private static int write(SQLiteDatabase db, List<Object[]> chunk, List<double[]> positions, Object lock) {
        int found = 0;
        synchronized (lock) {
            db.beginTransaction();
            try {
                for (int i = 0; i < chunk.size(); i++) {
                    Object[] row = chunk.get(i);
                    double[] position = positions.get(i);
                    if (position != null) {
                        db.execSQL("UPDATE files SET latitude=?, longitude=? WHERE _id=?",
                                new Object[]{position[0], position[1], row[0]});
                        found++;
                    }
                    db.execSQL("INSERT OR REPLACE INTO " + TABLE + " (_id, date_modified) VALUES (?,?)",
                            new Object[]{row[0], row[2]});
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }
        return found;
    }
}
