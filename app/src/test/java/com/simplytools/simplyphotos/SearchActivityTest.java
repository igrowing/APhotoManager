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
import android.view.ViewGroup;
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
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.autotag.SearchWordsLoaderTest;
import com.simplytools.simplyphotos.imagedetail.ImageDetailActivityViewPager;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
        return count(activity, R.id.search_words);
    }

    private static int count(SearchActivity activity, int grid) {
        return ((GridView) activity.findViewById(grid)).getAdapter().getCount();
    }

    private static void waitForWords(SearchActivity activity, int count) {
        waitForCount(activity, R.id.search_words, count);
    }

    private static void waitForCount(SearchActivity activity, int grid, int count) {
        for (int i = 0; (i < 500) && (count(activity, grid) != count); i++) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException ex) {
                throw new IllegalStateException(ex);
            }
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10));
        }
        assertEquals(count, count(activity, grid));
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
    public void wordsAreInTheUpperHalf_andPhotosBelow() {
        SearchActivity activity = open();
        View words = half(activity, R.id.search_words);
        View photos = half(activity, R.id.search_photos);
        assertEquals(words, half(activity, R.id.search_go));
        assertEquals(0, words.getTop());
        assertEquals(words.getBottom(), photos.getTop());
        assertEquals(words.getHeight(), photos.getHeight(), 1);
    }

    @Test
    @Config(qualifiers = "land")
    public void wordsAreInTheRightHalf_andPhotosBesideThem() {
        SearchActivity activity = open();
        View words = half(activity, R.id.search_words);
        View photos = half(activity, R.id.search_photos);
        assertEquals(words, half(activity, R.id.search_go));
        assertEquals(0, photos.getLeft());
        assertEquals(photos.getRight(), words.getLeft());
        assertEquals(words.getWidth(), photos.getWidth(), 1);
    }

    /** @return the part of the screen that has the view */
    private static View half(SearchActivity activity, int id) {
        View screen = ((ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
        View part = activity.findViewById(id);
        while (part.getParent() != screen) part = (View) part.getParent();
        return part;
    }

    @Test
    public void photosFollowTheText() {
        addPhoto(2, "dog");
        addPhoto(3, "dog;beach");
        SearchActivity activity = open();
        waitForCount(activity, R.id.search_photos, 3);

        TextView text = (TextView) activity.findViewById(R.id.search_text);
        text.setText("bea");
        waitForCount(activity, R.id.search_photos, 2);
        text.setText("bea dog");
        waitForCount(activity, R.id.search_photos, 1);
        text.setText("bea dog zebra");
        waitForCount(activity, R.id.search_photos, 0);
        assertEquals("No photos found for bea dog zebra.",
                ((TextView) activity.findViewById(R.id.search_no_photos)).getText().toString());
        text.setText("");
        waitForCount(activity, R.id.search_photos, 3);
    }

    @Test
    public void tappedPhotoOpensAmongTheFoundPhotos() {
        addPhoto(2, "dog");
        addPhoto(3, "dog");
        SearchActivity activity = open();
        ((TextView) activity.findViewById(R.id.search_text)).setText("dog");
        waitForCount(activity, R.id.search_photos, 2);

        GridView photos = (GridView) activity.findViewById(R.id.search_photos);
        photos.performItemClick(null, 1, photos.getItemIdAtPosition(1));

        Intent viewer = Shadows.shadowOf(activity).getNextStartedActivity();
        assertEquals(ImageDetailActivityViewPager.class.getName(), viewer.getComponent().getClassName());
        assertEquals(1, viewer.getIntExtra(Common.EXTRA_POSITION, -1));
        String query = viewer.getStringExtra(Common.EXTRA_QUERY);
        assertTrue(query, query.contains("%dog%"));
        assertFalse(activity.isFinishing());
    }

    @Test
    public void rotationKeepsTheTextAndItsPhotos() {
        addPhoto(2, "dog");
        ActivityController<SearchActivity> controller =
                Robolectric.buildActivity(SearchActivity.class, new Intent()).setup();
        ((TextView) controller.get().findViewById(R.id.search_text)).setText("dog");
        waitForCount(controller.get(), R.id.search_photos, 1);

        controller.recreate();

        waitForCount(controller.get(), R.id.search_photos, 1);
        assertEquals("dog", ((TextView) controller.get().findViewById(R.id.search_text)).getText().toString());
    }

    @Test
    public void buttonSaysThatAllWordsAreSearched() {
        SearchActivity activity = open();
        waitForWords(activity, 1);
        assertEquals("Search all words", ((TextView) activity.findViewById(R.id.search_go)).getText().toString());
    }
}
