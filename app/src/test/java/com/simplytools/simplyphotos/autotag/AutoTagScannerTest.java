package com.simplytools.simplyphotos.autotag;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.geo.PlaceIndex;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.queries.MediaDBRepository;
import com.simplytools.simplyphotos.tagDB.TagSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class AutoTagScannerTest {
    private static final long NOW = 2000000000L;
    private static final long DAY = 24 * 60 * 60;

    private SQLiteDatabase db;
    private final List<String> read = new ArrayList<>();

    private final AutoTagScanner.Labeler labeler = new AutoTagScanner.Labeler() {
        @Override
        public List<String> label(String path) throws IOException {
            read.add(path);
            if (path.contains("broken")) throw new IOException(path);
            if (path.contains("dog")) return Arrays.asList("Dog", "Sky");
            return Collections.emptyList();
        }
    };

    private final AutoTagScanner.Control goOn = new AutoTagScanner.Control() {
        @Override
        public boolean mayContinue(int done, int total) {
            return true;
        }
    };

    @Before
    public void setUp() {
        db = SQLiteDatabase.create(null);
        DatabaseHelper.version2Upgrade_RecreateMediDbCopy(db);
        DatabaseHelper.version4Upgrade_CreateAutoTag(db);
    }

    @After
    public void tearDown() {
        db.close();
    }

    private void addPhoto(long id, String path, long size) {
        db.execSQL("INSERT INTO files (_id, _data, media_type, date_modified, _size) VALUES (?,?,1,100,?)",
                new Object[]{id, path, size});
    }

    private AutoTagScanner.Result scan() {
        read.clear();
        return AutoTagScanner.scan(db, labeler, goOn);
    }

    private List<Long> search(String words) {
        QueryParameter query = new QueryParameter().addColumn(FotoSql.SQL_COL_PK).addOrderBy(FotoSql.SQL_COL_PK);
        TagSql.addFilterAny(query, words);
        List<Long> found = new ArrayList<>();
        try (Cursor c = new MediaDBRepository(db).createCursorForQuery(null, "test", query, null, null)) {
            while (c.moveToNext()) found.add(c.getLong(0));
        }
        return found;
    }

    @Test
    public void searchFindsWhatWasRecognized() {
        addPhoto(1, "/p/holiday/dog.jpg", 10);
        addPhoto(2, "/p/other/cat.jpg", 20);
        db.execSQL("UPDATE files SET tags=';sky;' WHERE _id=2");
        assertEquals(AutoTagScanner.Result.COMPLETE, scan());

        assertEquals("automatic tags and own tags", Arrays.asList(1L, 2L), search("sky"));
        assertEquals("all words must match, each anywhere", Arrays.asList(1L), search("sky holiday"));
        assertEquals("other places are still searched", Arrays.asList(2L), search("cat"));
        assertTrue(search("elephant").isEmpty());
        assertEquals("Dog, Sky", AutoTagDb.getLabels(db, "/p/holiday/dog.jpg"));
        assertNull("nothing recognized", AutoTagDb.getLabels(db, "/p/other/cat.jpg"));
    }

    @Test
    public void searchFindsPlaces() throws IOException {
        addPhoto(1, "/p/a.jpg", 10);
        addPhoto(2, "/p/b.jpg", 20);
        db.execSQL("UPDATE files SET latitude=45.9, longitude=8.5 WHERE _id=1");
        PlaceIndex places = PlaceIndex.load(new ByteArrayInputStream(
                "45.922\t8.552\tIT\tVerbània\tVerbania\n".getBytes("UTF-8")));
        assertEquals(1, PlaceTagger.fill(db, places));
        assertEquals("nothing new", 0, PlaceTagger.fill(db, places));

        assertEquals(Arrays.asList(1L), search("verbania italy"));
    }

    @Test
    public void everyPhotoIsReadOnce_newestFirst() {
        addPhoto(1, "/p/old.jpg", 10);
        addPhoto(2, "/p/new.jpg", 20);
        scan();
        assertEquals(Arrays.asList("/p/new.jpg", "/p/old.jpg"), read);
        scan();
        assertTrue("not read again: " + read, read.isEmpty());

        db.execSQL("UPDATE files SET date_modified=200 WHERE _id=1");
        scan();
        assertEquals("only the edited one", Arrays.asList("/p/old.jpg"), read);
    }

    @Test
    public void stoppedScan_continuesWhereItWas() {
        for (int i = 1; i <= 5; i++) addPhoto(i, "/p/" + i + ".jpg", i);
        AutoTagScanner.Result result = AutoTagScanner.scan(db, labeler, new AutoTagScanner.Control() {
            @Override
            public boolean mayContinue(int done, int total) {
                assertEquals(5, total);
                return done < 2;
            }
        });
        assertEquals(AutoTagScanner.Result.STOPPED, result);
        assertEquals(3, AutoTagDb.countPending(db));
        scan();
        assertEquals(Arrays.asList("/p/3.jpg", "/p/2.jpg", "/p/1.jpg"), read);
    }

    @Test
    public void unreadablePhoto_isNotRetriedForever() {
        addPhoto(1, "/p/broken.jpg", 10);
        for (int i = 0; i < AutoTagDb.MAX_ATTEMPTS; i++) {
            scan();
            assertEquals(1, read.size());
        }
        scan();
        assertTrue(read.isEmpty());
        assertEquals(0, AutoTagDb.countPending(db));
    }

    @Test
    public void crashWhileReading_countsAsAttempt() {
        addPhoto(1, "/p/crash.jpg", 10);
        for (int i = 0; i < AutoTagDb.MAX_ATTEMPTS; i++) {
            // the app died after this
            AutoTagDb.startAttempt(db, AutoTagDb.nextPhotos(db, Long.MAX_VALUE, 1).get(0));
        }
        assertEquals(0, AutoTagDb.countPending(db));
    }

    @Test
    public void brokenRecognition_stopsEarly() {
        for (int i = 1; i <= 50; i++) addPhoto(i, "/p/" + i + ".jpg", i);
        AutoTagScanner.Result result = AutoTagScanner.scan(db, new AutoTagScanner.Labeler() {
            @Override
            public List<String> label(String path) {
                throw new IllegalStateException("no model");
            }
        }, goOn);
        assertEquals(AutoTagScanner.Result.FAILED, result);
        assertEquals("the other photos keep their attempts", 45,
                AutoTagDb.nextPhotos(db, 46, 100).size());
    }

    /** a new model recognizes all photos again; until then the search still finds the old labels */
    @Test
    public void newModel_recognizesAgain_andKeepsTheOldLabelsMeanwhile() {
        addPhoto(1, "/p/dog.jpg", 1);
        AutoTagScanner.scan(db, labeler, goOn);
        assertEquals(0, AutoTagDb.countPending(db));

        new DatabaseHelper(RuntimeEnvironment.getApplication(), "unused").onUpgrade(db,
                DatabaseHelper.DATABASE_VERSION_4_AUTO_TAG, DatabaseHelper.DATABASE_VERSION);
        assertEquals(1, AutoTagDb.countPending(db));
        assertEquals("Dog, Sky", AutoTagDb.getLabels(db, "/p/dog.jpg"));

        AutoTagScanner.scan(db, labeler, goOn);
        assertEquals(0, AutoTagDb.countPending(db));
        assertEquals(2, read.size());
    }

    @Test
    public void movedPhoto_keepsItsTags() {
        addPhoto(1, "/p/dog.jpg", 10);
        scan();
        // same id
        db.execSQL("UPDATE files SET _data='/q/x.jpg' WHERE _id=1");
        assertEquals(0, AutoTagDb.countPending(db));
        // new id
        db.execSQL("DELETE FROM files");
        addPhoto(7, "/r/y.jpg", 10);
        AutoTagDb.followMovedPhotos(db, NOW);
        assertEquals(0, AutoTagDb.countPending(db));
        assertEquals(Arrays.asList(7L), search("dog"));
    }

    @Test
    public void rebuildKeepsTags_longGonePhotosLoseThem() {
        addPhoto(1, "/p/dog.jpg", 10);
        addPhoto(2, "/p/b.jpg", 20);
        scan();
        DatabaseHelper.version2Upgrade_RecreateMediDbCopy(db);
        AutoTagDb.followMovedPhotos(db, NOW);
        addPhoto(2, "/p/b.jpg", 20);
        AutoTagDb.followMovedPhotos(db, NOW + 29 * DAY);
        addPhoto(1, "/p/dog.jpg", 10);
        assertEquals("the sd card is back", 0, AutoTagDb.countPending(db));

        db.execSQL("DELETE FROM files WHERE _id=1");
        AutoTagDb.followMovedPhotos(db, NOW + 40 * DAY);
        AutoTagDb.followMovedPhotos(db, NOW + 71 * DAY);
        addPhoto(1, "/p/dog.jpg", 10);
        assertEquals(1, AutoTagDb.countPending(db));
    }
}
