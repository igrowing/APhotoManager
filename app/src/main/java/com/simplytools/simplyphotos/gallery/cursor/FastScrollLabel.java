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
package com.simplytools.simplyphotos.gallery.cursor;

import android.content.Context;
import android.database.Cursor;
import android.location.Address;
import android.location.Geocoder;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.android.util.DBUtils;

/**
 * Turns one cursor row into the short label shown next to the fast scroll
 * handle. The content follows the current sort order.
 */
public class FastScrollLabel {
    private static final SimpleDateFormat DATE = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    /** rounded coordinates -> place name, so a drag does not geocode twice */
    private static final Map<String, String> PLACE_CACHE = new HashMap<String, String>();

    private FastScrollLabel() {
    }

    public static String format(Context context, Cursor cursor, int sortId) {
        if (cursor == null) return "";

        switch (sortId) {
            case FotoSql.SORT_BY_FILE_LEN: {
                return humanSize(DBUtils.getLong(cursor, FotoSql.SQL_COL_SIZE, 0));
            }
            case FotoSql.SORT_BY_WIDTH: {
                long width = DBUtils.getLong(cursor, FotoSql.SQL_COL_WIDTH, 0);
                return (width > 0) ? width + " px" : "";
            }
            case FotoSql.SORT_BY_LOCATION: {
                double lat = getDouble(cursor, FotoSql.SQL_COL_LAT);
                double lon = getDouble(cursor, FotoSql.SQL_COL_LON);
                if ((lat == 0) && (lon == 0)) return "";
                String coords = String.format(Locale.US, "%.2f, %.2f", lat, lon);
                String place = PLACE_CACHE.get(coords);
                return (place != null) ? place : coords;
            }
            case FotoSql.SORT_BY_NAME:
            case FotoSql.SORT_BY_NAME_LEN:
                return folderAndFileName(DBUtils.getString(cursor, FotoSql.SQL_COL_PATH, null));
            case FotoSql.SORT_BY_RATING: {
                int index = cursor.getColumnIndex(FotoSql.SQL_COL_EXT_RATING);
                if ((index < 0) || cursor.isNull(index)) return "";
                return stars(cursor.getInt(index));
            }
            case FotoSql.SORT_BY_MODIFICATION: {
                // MediaStore keeps date_modified in seconds
                long modified = DBUtils.getLong(cursor, FotoSql.SQL_COL_LAST_MODIFIED, 0);
                if (modified <= 0) return "";
                return DATE.format(new Date(modified * 1000L));
            }
            default: {
                long taken = DBUtils.getLong(cursor, FotoSql.SQL_COL_DATE_TAKEN, 0);
                if (taken <= 0) return "";
                return DATE.format(new Date(taken));
            }
        }
    }

    private static final int MAX_RATING = 5;

    /** "★★★☆☆" for 3 of 5 */
    static String stars(int rating) {
        int r = Math.max(0, Math.min(MAX_RATING, rating));
        StringBuilder sb = new StringBuilder(MAX_RATING);
        for (int i = 0; i < MAX_RATING; i++) sb.append((i < r) ? '★' : '☆');
        return sb.toString();
    }

    /** "/storage/emulated/0/DCIM/Camera/IMG_1.jpg" becomes "Camera/IMG_1.jpg" */
    static String folderAndFileName(String path) {
        if ((path == null) || (path.length() == 0)) return "";
        int file = path.lastIndexOf('/');
        if (file < 0) return path;
        int folder = path.lastIndexOf('/', file - 1);
        return path.substring(folder + 1);
    }

    /** resolves a place name in the background and caches it; null when unavailable */
    public static String resolvePlaceName(Context context, double lat, double lon) {
        String coords = String.format(Locale.US, "%.2f, %.2f", lat, lon);
        String cached = PLACE_CACHE.get(coords);
        if (cached != null) return cached;

        try {
            if (Geocoder.isPresent()) {
                Geocoder geocoder = new Geocoder(context, Locale.getDefault());
                List<Address> found = geocoder.getFromLocation(lat, lon, 1);
                if ((found != null) && (found.size() > 0)) {
                    Address a = found.get(0);
                    StringBuilder sb = new StringBuilder();
                    if (a.getLocality() != null) sb.append(a.getLocality());
                    if (a.getCountryName() != null) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(a.getCountryName());
                    }
                    if (sb.length() > 0) {
                        String place = coords + "  " + sb;
                        PLACE_CACHE.put(coords, place);
                        return place;
                    }
                }
            }
        } catch (Exception ignored) {
            // no backend, no network, quota: coordinates alone are enough
        }
        return null;
    }

    private static double getDouble(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        if ((index < 0) || cursor.isNull(index)) return 0;
        try {
            return cursor.getDouble(index);
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private static String humanSize(long bytes) {
        if (bytes <= 0) return "";
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.1f GB", mb / 1024.0);
    }
}
