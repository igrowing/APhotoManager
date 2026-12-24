package com.simplytools.simplyphotos.autotag;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.io.InputStream;

import com.simplytools.simplyphotos.lib.geo.PlaceIndex;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class AutoTaggerTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void needsAndroid6AndTheMediaCopy() {
        assertTrue(AutoTagger.isSupported(29, true));
        assertFalse(AutoTagger.isSupported(29, false));
        assertFalse(AutoTagger.isSupported(22, true));
    }

    @Test
    public void listOfTowns_isValid() throws IOException {
        Context context = RuntimeEnvironment.getApplication();
        try (InputStream in = context.getAssets().open("places.tsv")) {
            PlaceIndex places = PlaceIndex.load(in);
            assertTrue(places.findNearest(48.8566, 2.3522, 5).name.startsWith("Paris"));
            assertEquals("AU", places.findNearest(-33.87, 151.21, 25).countryCode);
        }
    }

    @Test
    public void upgradeFromVersion3_keepsPhotosAndAddsTheTables() {
        try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
            DatabaseHelper.version2Upgrade_RecreateMediDbCopy(db);
            db.execSQL("INSERT INTO files (_id, _data, media_type) VALUES (1, '/p/a.jpg', 1)");
            new DatabaseHelper(RuntimeEnvironment.getApplication(), "unused").onUpgrade(db, 3, 4);
            assertEquals(1, AutoTagDb.countPending(db));
        }
    }
}
