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
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Log;

import androidx.annotation.VisibleForTesting;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.search.SearchWord;
import com.simplytools.simplyphotos.lib.search.SearchWordCollector;
import com.simplytools.simplyphotos.lib.search.SearchWordStore;
import com.simplytools.simplyphotos.lib.io.VISIBILITY;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.tagDB.TagSql;

/**
 * The words the photos can be found by, for the search screen. Reading them from all photos takes
 * long, so they are kept in memory and in a file, and are read again only after a change.
 */
public final class SearchWordsLoader {
    private static final String FILE_NAME = "search_words.bin";
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    private static final int CHUNK_SIZE = 1000;
    // the + keeps sqlite from using the index of media_type, which would sort all photos for each chunk
    private static final String SQL = "SELECT f._id, f." + FotoSql.SQL_COL_PATH + ", f." + TagSql.SQL_COL_EXT_TAGS
            + ", a.labels, p.names FROM files f"
            + " LEFT JOIN " + AutoTagDb.TABLE_LABELS + " a ON a._id = f._id"
            + " LEFT JOIN " + AutoTagDb.TABLE_PLACES + " p ON p._id = f._id"
            + " WHERE f._id > ? AND +f.media_type IN (";

    /** the last known words, or null. Set by the worker thread. */
    private static volatile List<SearchWord> sWords = null;
    /** {@link #getState} when sWords were read, or null if they may be outdated. Only for the worker thread. */
    private static String sState = null;

    /** gets the words on the ui thread */
    public interface Listener {
        /** Called with the kept words, and again if there are newer ones. */
        void onWordsLoaded(List<SearchWord> words);
    }

    private SearchWordsLoader() {
    }

    /** Gives the kept words at once, then looks in the background if they have changed. */
    public static void load(final Context appContext, final Listener listener) {
        final List<SearchWord> kept = sWords;
        if (kept != null) listener.onWordsLoaded(kept);
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                List<SearchWord> shown = kept;
                if (sWords == null) sWords = readFile(getFile(appContext));
                if ((sWords != null) && !sWords.equals(shown)) {
                    shown = sWords;
                    post(listener, shown);
                }
                try {
                    refresh(appContext);
                } catch (RuntimeException ex) {
                    // the user can still type
                    Log.e(Global.LOG_CONTEXT, "cannot load the search words", ex);
                }
                List<SearchWord> current = (sWords != null) ? sWords : Collections.<SearchWord>emptyList();
                if (!current.equals(shown)) post(listener, current);
            }
        });
    }

    private static void post(final Listener listener, final List<SearchWord> words) {
        sUiHandler.post(new Runnable() {
            @Override
            public void run() {
                listener.onWordsLoaded(words);
            }
        });
    }

    /** Reads the words from all photos, unless nothing was written since the last time. */
    private static void refresh(Context context) {
        List<SearchWord> words;
        String state = null;
        if (AndroFotoFinderApp.getMediaContent2DbUpdateService() != null) {
            SQLiteDatabase db = DatabaseHelper.getWritableDatabase(context);
            // before reading: what is written meanwhile counts as a change
            state = getState(db);
            if ((sWords != null) && state.equals(sState)) return;
            words = loadWords(db);
        } else {
            words = loadWordsWithoutCopy();
        }
        if (!words.equals(sWords)) writeFile(getFile(context), words);
        sWords = words;
        sState = state;
    }

    /** @return a text that differs after every change of the database by this process */
    static String getState(SQLiteDatabase db) {
        return Global.showVideos + " " + System.identityHashCode(db) + " "
                + DatabaseUtils.longForQuery(db, "SELECT total_changes()", null);
    }

    /** the words are private: the file is in the folder of the app and not part of its backup */
    private static AtomicFile getFile(Context context) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), FILE_NAME));
    }

    /** @return null if there is no usable file */
    private static List<SearchWord> readFile(AtomicFile file) {
        if (!file.getBaseFile().exists()) return null;
        try (InputStream in = new BufferedInputStream(file.openRead())) {
            return SearchWordStore.read(in);
        } catch (IOException ex) {
            Log.w(Global.LOG_CONTEXT, "cannot read the kept search words, collecting them again", ex);
            return null;
        }
    }

    private static void writeFile(AtomicFile file, List<SearchWord> words) {
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            BufferedOutputStream buffer = new BufferedOutputStream(out);
            SearchWordStore.write(buffer, words);
            buffer.flush();
            file.finishWrite(out);
        } catch (IOException ex) {
            Log.w(Global.LOG_CONTEXT, "cannot keep the search words", ex);
            if (out != null) file.failWrite(out);
        }
    }

    /** As after a restart of the app: only the file is left. Waits until nothing is read any more. */
    @VisibleForTesting
    static void forgetForTests() throws InterruptedException, ExecutionException {
        sWorker.submit(new Runnable() {
            @Override
            public void run() {
                sWords = null;
                sState = null;
            }
        }).get();
    }

    /** private photos are left out, as they are in the gallery */
    static List<SearchWord> loadWords(SQLiteDatabase db) {
        SearchWordCollector collector = new SearchWordCollector();
        long lastId = Long.MIN_VALUE;
        while (lastId != Long.MAX_VALUE) lastId = addChunk(db, collector, lastId);
        return collector.getWords();
    }

    /**
     * Reads some photos only: a long query fails or skips photos if a sync deletes some meanwhile,
     * and lets the rest of the app wait for the database.
     *
     * @return id of the last photo, or Long.MAX_VALUE if there are no more
     */
    private static long addChunk(SQLiteDatabase db, SearchWordCollector collector, long lastId) {
        String mediaTypes = FotoSql.MEDIA_TYPE_IMAGE
                + (Global.showVideos ? "," + FotoSql.MEDIA_TYPE_VIDEO : "") + ")";
        String sql = SQL + mediaTypes + " ORDER BY f._id LIMIT " + CHUNK_SIZE;
        try (Cursor c = db.rawQuery(sql, new String[]{Long.toString(lastId)})) {
            long id = Long.MAX_VALUE;
            while (c.moveToNext()) {
                id = c.getLong(0);
                collector.addPhoto(c.getString(1), c.getString(2), c.getString(3), c.getString(4));
            }
            return id;
        }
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
