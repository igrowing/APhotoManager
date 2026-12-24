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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

/**
 * Bug: sorted by place, the fast-scroll label said "No location" for photos whose details show
 * a position. On android 10+ MediaStore no longer returns latitude/longitude, so the local copy
 * had none: they must be read from the photos' EXIF.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class MediaCopyGpsFillerTest {
    private static final Object LOCK = new Object();

    private SQLiteDatabase db;
    private final Map<String, double[]> exif = new HashMap<>();
    private final List<String> read = new ArrayList<>();

    private final MediaCopyGpsFiller.GpsReader reader = new MediaCopyGpsFiller.GpsReader() {
        @Override
        public double[] read(String path) throws IOException {
            read.add(path);
            if (path.contains("missing")) throw new FileNotFoundException(path);
            return exif.get(path);
        }
    };

    @Before
    public void setUp() {
        db = SQLiteDatabase.create(null);
        DatabaseHelper.version2Upgrade_RecreateMediDbCopy(db);
    }

    @After
    public void tearDown() {
        db.close();
    }

    private void addRow(long id, String path, int mediaType, long modified) {
        db.execSQL("INSERT INTO files (_id, _data, media_type, date_modified) VALUES (?,?,?,?)",
                new Object[]{id, path, mediaType, modified});
    }

    private Double lat(long id) {
        try (Cursor c = db.rawQuery("SELECT latitude FROM files WHERE _id=" + id, null)) {
            c.moveToFirst();
            return c.isNull(0) ? null : c.getDouble(0);
        }
    }

    private Double lon(long id) {
        try (Cursor c = db.rawQuery("SELECT longitude FROM files WHERE _id=" + id, null)) {
            c.moveToFirst();
            return c.isNull(0) ? null : c.getDouble(0);
        }
    }

    @Test
    public void photosGetTheirPositionFromExif_once() {
        addRow(1, "/p/with_gps.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        addRow(2, "/p/no_gps.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        exif.put("/p/with_gps.jpg", new double[]{45.81, 8.59});

        assertEquals("photos that got a position", 1, MediaCopyGpsFiller.fill(db, reader, LOCK));
        assertEquals(45.81, lat(1), 1e-9);
        assertEquals(8.59, lon(1), 1e-9);
        assertNull("no position is not made up", lat(2));

        read.clear();
        assertEquals(0, MediaCopyGpsFiller.fill(db, reader, LOCK));
        assertTrue("a photo without GPS is not read again on every start: " + read, read.isEmpty());
    }

    @Test
    public void changedPhoto_isReadAgain() {
        addRow(1, "/p/later_tagged.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        MediaCopyGpsFiller.fill(db, reader, LOCK);
        assertNull(lat(1));

        // another app added a position: the sync updates date_modified
        exif.put("/p/later_tagged.jpg", new double[]{-33.86, 151.21});
        db.execSQL("UPDATE files SET date_modified=200 WHERE _id=1");

        assertEquals(1, MediaCopyGpsFiller.fill(db, reader, LOCK));
        assertEquals(-33.86, lat(1), 1e-9);
    }

    @Test
    public void videosAndKnownPositions_areNotRead() {
        addRow(1, "/p/clip.mp4", 3, 100);
        addRow(2, "/p/known.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        db.execSQL("UPDATE files SET latitude=1.5, longitude=2.5 WHERE _id=2");

        assertEquals(0, MediaCopyGpsFiller.fill(db, reader, LOCK));
        assertTrue("read " + read, read.isEmpty());
        assertEquals(1.5, lat(2), 1e-9);
    }

    @Test
    public void unreadableFileAndInvalidPosition_storeNothing() {
        addRow(1, "/p/missing.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        addRow(2, "/p/zero.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        addRow(3, "/p/broken.jpg", FotoSql.MEDIA_TYPE_IMAGE, 100);
        exif.put("/p/zero.jpg", new double[]{0, 0});
        exif.put("/p/broken.jpg", new double[]{91, 8});

        assertEquals(0, MediaCopyGpsFiller.fill(db, reader, LOCK));
        assertNull(lat(1));
        assertNull("0,0 is what broken cameras write", lat(2));
        assertNull("latitude beyond 90", lat(3));

        read.clear();
        MediaCopyGpsFiller.fill(db, reader, LOCK);
        assertTrue("no endless retries: " + read, read.isEmpty());
    }

    @Test
    public void manyPhotos_areAllRead() {
        for (int id = 1; id <= 450; id++) {
            String path = "/p/" + id + ".jpg";
            addRow(id, path, FotoSql.MEDIA_TYPE_IMAGE, 100);
            exif.put(path, new double[]{10, id / 10.0});
        }
        final int[] progress = {0};
        assertEquals(450, MediaCopyGpsFiller.fill(db, reader, LOCK, new Runnable() {
            @Override
            public void run() {
                progress[0]++;
            }
        }));
        assertEquals(45.0, lon(450), 1e-9);
        assertTrue("the gallery can show positions before all photos are read: " + progress[0],
                progress[0] > 1);
    }

    /** the real reader on the camera photos in testimages/, a private folder that is not in git */
    @Test
    public void exifReader_readsCameraPhotos() throws IOException {
        File images = new File(System.getProperty("user.dir")).getParentFile();
        images = new File(images, "testimages");
        assumeTrue("no testimages on this computer", images.isDirectory());
        for (String name : new String[]{"IMG_20261210_131435.jpg", "IMG_20261210_135516.jpg",
                "IMG_20261213_081214.jpg"}) {
            double[] position = MediaCopyGpsFiller.EXIF_READER.read(new File(images, name).getPath());
            assertTrue(name + " has a position", MediaCopyGpsFiller.valid(position) != null);
        }
        assertNull(MediaCopyGpsFiller.EXIF_READER.read(
                new File(images, "noexif-lago-maggiore-dusk.jpg").getPath()));
    }

    @Test
    public void upgradeFromVersion2_addsTheScanTable() {
        SQLiteDatabase old = SQLiteDatabase.create(null);
        try {
            old.execSQL("CREATE TABLE files (_id INTEGER PRIMARY KEY, latitude DOUBLE)");
            new DatabaseHelper(RuntimeEnvironment.getApplication(), null).onUpgrade(old, 2, 3);
            try (Cursor c = old.rawQuery("SELECT count(*) FROM " + MediaCopyGpsFiller.TABLE, null)) {
                assertTrue(c.moveToFirst());
            }
            try (Cursor c = old.rawQuery("SELECT count(*) FROM files", null)) {
                assertTrue("the media copy is kept", c.moveToFirst());
            }
        } finally {
            old.close();
        }
    }
}
