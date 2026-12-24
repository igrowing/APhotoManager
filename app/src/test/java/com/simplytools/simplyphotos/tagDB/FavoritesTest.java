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
package com.simplytools.simplyphotos.tagDB;

import android.app.Activity;
import android.content.ContentValues;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.io.FileUtils;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesUpdateHandler;
import com.simplytools.simplyphotos.lib.tagDB.TagRepository;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Feature: a tap on the star of a thumbnail makes the photo a favorite. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class FavoritesTest {
    private static final String TEST_PHOTO =
            "../fotolib2/src/test/resources/com/simplytools/simplyphotos/lib/media/images/NoExif.jpg";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private Activity activity;

    @Before
    public void setUp() throws IOException {
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(RuntimeEnvironment.getApplication(), true);
        TagRepository.setInstance(folder.newFolder("tags"));
        activity = Robolectric.buildActivity(Activity.class).setup().get();
    }

    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    private void addToDatabase(long id, File photo, String tags) {
        ContentValues values = new ContentValues();
        values.put("_id", id);
        values.put("_data", photo.getAbsolutePath());
        values.put("media_type", 1);
        values.put("tags", tags);
        DatabaseHelper.getWritableDatabase(activity).insertOrThrow("files", null, values);
    }

    private static List<String> tagsInFile(File photo) throws IOException {
        return PhotoPropertiesUpdateHandler.create(photo.getAbsolutePath(), null, false, "test").getTags();
    }

    @Test
    public void toggleKeepsTheOtherTags() {
        assertEquals(Collections.singletonList("favorite"), Favorites.toggled(null));
        assertEquals(Arrays.asList("dog", "favorite"), Favorites.toggled(Collections.singletonList("dog")));
        assertEquals(Collections.singletonList("dog"), Favorites.toggled(Arrays.asList("favorite", "dog")));
    }

    @Test
    public void favoriteIsWrittenIntoThePhoto_andTakenBack() throws IOException {
        File photo = folder.newFile("a.jpg");
        FileUtils.copyReplace(new File(TEST_PHOTO), photo, false, "test");
        addToDatabase(1, photo, null);

        assertEquals(Collections.singletonList("favorite"),
                Favorites.save(activity, 1, photo.getAbsolutePath(), true));
        assertTrue(tagsInFile(photo).contains("favorite"));

        List<String> left = Favorites.save(activity, 1, photo.getAbsolutePath(), false);
        assertTrue("no longer a favorite: " + left, (left != null) && !left.contains("favorite"));
        List<String> inFile = tagsInFile(photo);
        assertTrue("" + inFile, (inFile == null) || !inFile.contains("favorite"));
    }

    /** Bug: the Info screen did not show whether the photo is a favorite */
    @Test
    public void loadTags_findsThePhotoByItsPath() {
        File root = folder.getRoot();
        addToDatabase(10, new File(root, "star.jpg"), ";dog;favorite;");
        addToDatabase(11, new File(root, "plain.jpg"), null);

        assertTrue(Favorites.isFavorite(Favorites.loadTags(new File(root, "star.jpg").getAbsolutePath())));
        assertEquals(Collections.emptyList(), Favorites.loadTags(new File(root, "plain.jpg").getAbsolutePath()));
        assertNull("unknown photo", Favorites.loadTags(new File(root, "unknown.jpg").getAbsolutePath()));
    }

    /** saving a photo gives it a new id: a second tap may come before the gallery knows it */
    @Test
    public void outdatedId_findsThePhotoByItsPath() throws IOException {
        File photo = folder.newFile("b.jpg");
        FileUtils.copyReplace(new File(TEST_PHOTO), photo, false, "test");
        addToDatabase(30, photo, null);
        assertEquals(Collections.singletonList("favorite"),
                Favorites.save(activity, 3, photo.getAbsolutePath(), true));
    }

    @Test
    public void missingPhoto_isReportedAsFailed() {
        File gone = new File(folder.getRoot(), "gone.jpg");
        addToDatabase(2, gone, null);
        assertNull(Favorites.save(activity, 2, gone.getAbsolutePath(), true));
    }
}
