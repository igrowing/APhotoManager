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
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.search.SearchWord;
import com.simplytools.simplyphotos.lib.search.SearchWordCollector;
import com.simplytools.simplyphotos.lib.io.VISIBILITY;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.tagDB.TagSql;

/** Reads the words the photos can be found by, for the search screen. */
public final class SearchWordsLoader {
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    private static final String SQL = "SELECT f." + FotoSql.SQL_COL_PATH + ", f." + TagSql.SQL_COL_EXT_TAGS
            + ", a.labels, p.names FROM files f"
            + " LEFT JOIN " + AutoTagDb.TABLE_LABELS + " a ON a._id = f._id"
            + " LEFT JOIN " + AutoTagDb.TABLE_PLACES + " p ON p._id = f._id"
            + " WHERE f.media_type IN (";

    /** gets the words on the ui thread */
    public interface Listener {
        void onWordsLoaded(List<SearchWord> words);
    }

    private SearchWordsLoader() {
    }

    public static void load(final Context appContext, final Listener listener) {
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                List<SearchWord> loaded = Collections.emptyList();
                try {
                    loaded = (AndroFotoFinderApp.getMediaContent2DbUpdateService() != null)
                            ? loadWords(DatabaseHelper.getWritableDatabase(appContext)) : loadWordsWithoutCopy();
                } catch (RuntimeException ex) {
                    // the user can still type
                    Log.e(Global.LOG_CONTEXT, "cannot load the search words", ex);
                }
                final List<SearchWord> words = loaded;
                sUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onWordsLoaded(words);
                    }
                });
            }
        });
    }

    /** private photos are left out, as they are in the gallery */
    static List<SearchWord> loadWords(SQLiteDatabase db) {
        String mediaTypes = FotoSql.MEDIA_TYPE_IMAGE
                + (Global.showVideos ? "," + FotoSql.MEDIA_TYPE_VIDEO : "") + ")";
        SearchWordCollector collector = new SearchWordCollector();
        try (Cursor c = db.rawQuery(SQL + mediaTypes, null)) {
            while (c.moveToNext()) {
                collector.addPhoto(c.getString(0), c.getString(1), c.getString(2), c.getString(3));
            }
        }
        return collector.getWords();
    }

    /** without the local copy of the media database there are no automatic tags */
    private static List<SearchWord> loadWordsWithoutCopy() {
        QueryParameter query = new QueryParameter().addColumn(FotoSql.SQL_COL_PATH, TagSql.SQL_COL_EXT_TAGS);
        SearchWordCollector collector = new SearchWordCollector();
        try (Cursor c = FotoSql.getMediaDBApi().createCursorForQuery(
                null, "search words", query, VISIBILITY.DEFAULT, null)) {
            while ((c != null) && c.moveToNext()) collector.addPhoto(c.getString(0), c.getString(1), null, null);
        }
        return collector.getWords();
    }
}
