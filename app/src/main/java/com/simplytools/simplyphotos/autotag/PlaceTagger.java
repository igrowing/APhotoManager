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

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.simplytools.simplyphotos.lib.geo.PlaceIndex;
import com.simplytools.simplyphotos.queries.MediaDBRepository;

/**
 * Gives photos with a position the name of the next town and of the country, so the search finds
 * them. Works without network, from the list of towns in the assets.
 */
public final class PlaceTagger {
    private static final String ASSET = "places.tsv";
    private static final double MAX_KM = 25;
    private static final int CHUNK_SIZE = 500;

    private static final String SQL_NEXT_CHUNK = "SELECT f._id, f.latitude, f.longitude FROM files f"
            + " LEFT JOIN " + AutoTagDb.TABLE_PLACES + " p ON p._id = f._id"
            + " WHERE f.latitude IS NOT NULL AND f.longitude IS NOT NULL AND (p._id IS NULL"
            + " OR p.latitude IS NOT f.latitude OR p.longitude IS NOT f.longitude) LIMIT ";

    private PlaceTagger() {
    }

    /** Names the places of all photos that have a new position. Reads the list of towns only if needed. */
    public static void fill(Context context, SQLiteDatabase db) {
        if (nextChunk(db, 1).isEmpty()) return;
        try (InputStream in = context.getAssets().open(ASSET)) {
            int named = fill(db, PlaceIndex.load(in));
            Log.i(MediaDBRepository.LOG_TAG, "place names: " + named + " photos");
        } catch (IOException ex) {
            Log.e(MediaDBRepository.LOG_TAG, "place names: can not read " + ASSET, ex);
        }
    }

    /** @return number of photos that were handled */
    static int fill(SQLiteDatabase db, PlaceIndex places) {
        int count = 0;
        List<Object[]> chunk;
        while (!(chunk = nextChunk(db, CHUNK_SIZE)).isEmpty()) {
            db.beginTransaction();
            try {
                for (Object[] photo : chunk) {
                    PlaceIndex.Place place = places.findNearest((Double) photo[1], (Double) photo[2], MAX_KM);
                    db.execSQL("INSERT OR REPLACE INTO " + AutoTagDb.TABLE_PLACES
                                    + " (_id, latitude, longitude, names) VALUES (?,?,?,?)",
                            new Object[]{photo[0], photo[1], photo[2], AutoTagDb.join(getNames(place))});
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            count += chunk.size();
        }
        return count;
    }

    /** @return town and country, in English and in the language of the phone */
    private static List<String> getNames(PlaceIndex.Place place) {
        if (place == null) return new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        names.add(place.name);
        if (place.asciiName != null) names.add(place.asciiName);
        Locale country = new Locale("", place.countryCode);
        names.add(country.getDisplayCountry(Locale.ENGLISH));
        names.add(country.getDisplayCountry());
        return new ArrayList<>(names);
    }

    /** @return {_id, latitude, longitude} rows */
    private static List<Object[]> nextChunk(SQLiteDatabase db, int limit) {
        List<Object[]> rows = new ArrayList<>();
        try (Cursor c = db.rawQuery(SQL_NEXT_CHUNK + limit, null)) {
            while (c.moveToNext()) {
                rows.add(new Object[]{c.getLong(0), c.getDouble(1), c.getDouble(2)});
            }
        }
        return rows;
    }
}
