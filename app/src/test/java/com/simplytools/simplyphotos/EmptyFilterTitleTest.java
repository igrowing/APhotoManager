package com.simplytools.simplyphotos;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;

/**
 * Bug: a freshly opened app showed "(23004)null" in the app bar. The last used filter mode (search,
 * date) was restored from the preferences while its value was empty.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class EmptyFilterTitleTest {
    /** values of BaseQueryActivity.GalleryQueryParameter.SUB_FILTER_MODE_xxx */
    private static final int MODE_SEARCH_BAR = 3;
    private static final int MODE_DATE = 5;

    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void searchWithoutText_showsRoot() {
        assertTitleForMode(MODE_SEARCH_BAR);
    }

    @Test
    public void dateWithoutRange_showsRoot() {
        assertTitleForMode(MODE_DATE);
    }

    @SuppressWarnings("deprecation") // the app reads the platform default preferences
    private void assertTitleForMode(int mode) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(
                RuntimeEnvironment.getApplication());
        prefs.edit().putString("subFilter", "").putInt("currentSubFilterMode", mode).commit();

        FotoGalleryActivity gallery = Robolectric.buildActivity(FotoGalleryActivity.class).setup().get();

        assertEquals("root", gallery.getTitle().toString());
    }
}
