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
package com.simplytools.simplyphotos;

import android.app.Application;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.Looper;
import android.view.View;
import android.widget.GridView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;

import com.simplytools.simplyphotos.autotag.SearchWordsLoaderTest;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SearchActivityTest {
    private SQLiteDatabase db;

    @Before
    public void setUp() throws Exception {
        // another test class may have left its database open
        DatabaseHelper.resetForTests();
        Application app = RuntimeEnvironment.getApplication();
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(app, true);
        SearchWordsLoaderTest.forgetWords();
        db = DatabaseHelper.getWritableDatabase(app);
        addPhoto(1, "beach");
    }

    @After
    public void tearDown() throws Exception {
        SearchWordsLoaderTest.forgetWords();
        DatabaseHelper.resetForTests();
    }

    private void addPhoto(int id, String tag) {
        db.execSQL("INSERT INTO files (_id, _data, media_type, tags) VALUES (" + id
                + ", '/storage/emulated/0/DCIM/" + id + ".jpg', 1, ';" + tag + ";')");
    }

    private static SearchActivity open() {
        return Robolectric.buildActivity(SearchActivity.class, new Intent()).setup().get();
    }

    private static int shownWords(SearchActivity activity) {
        return ((GridView) activity.findViewById(R.id.search_words)).getAdapter().getCount();
    }

    private static void waitForWords(SearchActivity activity, int count) {
        for (int i = 0; (i < 500) && (shownWords(activity) != count); i++) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException ex) {
                throw new IllegalStateException(ex);
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals(count, shownWords(activity));
    }

    @Test
    public void secondOpeningShowsTheWordsAtOnce_andThenTheNewOnes() {
        waitForWords(open(), 1);

        SearchActivity second;
        // as during a scan: nobody else can read the database
        db.beginTransaction();
        try {
            addPhoto(2, "dog");
            second = open();
            assertEquals("the kept words, without waiting", 1, shownWords(second));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        waitForWords(second, 2);
    }

    @Test
    public void wordsAreKeptWhenTheAppRestarts() throws Exception {
        waitForWords(open(), 1);
        SearchWordsLoaderTest.forgetWords();
        // the database can not be read: only the file has the words
        db.execSQL("ALTER TABLE files RENAME TO hidden_files");
        waitForWords(open(), 1);
    }

    @Test
    public void wordsUseTheSpaceBelowTheButton() {
        SearchActivity activity = open();
        waitForWords(activity, 1);
        View words = (View) activity.findViewById(R.id.search_words).getParent();
        View screen = (View) words.getParent();
        assertTrue(words.getHeight() + " of " + screen.getHeight(), words.getHeight() > screen.getHeight() * 0.6);
    }

    @Test
    public void buttonSaysThatAllWordsAreSearched() {
        SearchActivity activity = open();
        waitForWords(activity, 1);
        assertEquals("Search all words", ((TextView) activity.findViewById(R.id.search_go)).getText().toString());
    }
}
