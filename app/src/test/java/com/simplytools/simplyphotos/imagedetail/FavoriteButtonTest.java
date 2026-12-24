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
package com.simplytools.simplyphotos.imagedetail;

import android.app.Activity;
import android.content.ContentValues;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.io.IOException;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.io.FileUtils;
import com.simplytools.simplyphotos.lib.tagDB.TagRepository;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.tagDB.Favorites;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Feature: the photo screen has the star of the gallery in its toolbar. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class FavoriteButtonTest {
    private static final String TEST_PHOTO =
            "../fotolib2/src/test/resources/com/simplytools/simplyphotos/lib/media/images/NoExif.jpg";
    private static final long TIMEOUT_MILLIS = 10000;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private Activity activity;
    private TextView view;
    private FavoriteButton button;

    private interface Condition {
        boolean isTrue();
    }

    @Before
    public void setUp() throws IOException {
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(RuntimeEnvironment.getApplication(), true);
        TagRepository.setInstance(folder.newFolder("tags"));
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        view = new TextView(activity);
        button = new FavoriteButton(activity, view);
    }

    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    private String addPhoto(long id, String name, String tags) throws IOException {
        File photo = folder.newFile(name);
        FileUtils.copyReplace(new File(TEST_PHOTO), photo, false, "test");
        ContentValues values = new ContentValues();
        values.put("_id", id);
        values.put("_data", photo.getAbsolutePath());
        values.put("media_type", 1);
        values.put("tags", tags);
        DatabaseHelper.getWritableDatabase(activity).insertOrThrow("files", null, values);
        return photo.getAbsolutePath();
    }

    private boolean isLit() {
        return Shadows.shadowOf(view.getCompoundDrawablesRelative()[1]).getCreatedFromResId()
                == R.drawable.ic_bar_favorites_on;
    }

    private static void waitFor(Condition condition) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (!condition.isTrue() && (System.currentTimeMillis() < end)) {
            Thread.sleep(20);
            ShadowLooper.idleMainLooper();
        }
        assertTrue("timeout", condition.isTrue());
    }

    private void show(long id, String path) throws InterruptedException {
        button.onPhotoChanged(id, path);
        waitFor(new Condition() {
            @Override
            public boolean isTrue() {
                return view.isEnabled();
            }
        });
    }

    private void waitForToast(final int messageId) throws InterruptedException {
        waitFor(new Condition() {
            @Override
            public boolean isTrue() {
                return activity.getString(messageId).equals(ShadowToast.getTextOfLatestToast());
            }
        });
    }

    @Test
    public void starIsLitForATaggedPhoto_andFollowsTheSwipe() throws Exception {
        show(1, addPhoto(1, "dog.jpg", ";dog;"));
        assertTrue(isLit());
        show(2, addPhoto(2, "plain.jpg", null));
        assertFalse(isLit());
    }

    @Test
    public void tap_makesAFavorite_andTheNextTapTakesItBack() throws Exception {
        String path = addPhoto(3, "a.jpg", null);
        show(3, path);

        button.toggle();
        assertTrue("shown at once", isLit());
        waitForToast(R.string.favorite_added);
        assertTrue(Favorites.isFavorite(Favorites.loadTags(path)));

        button.toggle();
        waitForToast(R.string.favorite_removed);
        assertFalse(isLit());
        assertFalse(Favorites.isFavorite(Favorites.loadTags(path)));
    }

    /** the answer for a photo must not change the star of the photo that was swiped to meanwhile */
    @Test
    public void swipeWhileSaving_keepsTheStarOfTheNewPhoto() throws Exception {
        String first = addPhoto(4, "first.jpg", null);
        String second = addPhoto(5, "second.jpg", null);
        show(4, first);
        button.toggle();
        show(5, second);
        waitForToast(R.string.favorite_added);

        assertFalse(isLit());
        assertTrue(Favorites.isFavorite(Favorites.loadTags(first)));
        assertFalse(Favorites.isFavorite(Favorites.loadTags(second)));
    }

    @Test
    public void photoThatCannotBeChanged_getsItsOldStarBack() throws Exception {
        String path = addPhoto(6, "gone.jpg", null);
        show(6, path);
        assertTrue(new File(path).delete());

        button.toggle();
        waitForToast(R.string.favorite_failed);
        assertFalse(isLit());
    }

    @Test
    public void unknownPhoto_hasNoStarToTap() throws Exception {
        button.onPhotoChanged(-1, new File(folder.getRoot(), "unknown.jpg").getAbsolutePath());
        waitFor(new Condition() {
            @Override
            public boolean isTrue() {
                return view.getAlpha() < 1f;
            }
        });
        assertFalse(view.isEnabled());
        button.toggle();
        assertFalse(isLit());
    }
}
