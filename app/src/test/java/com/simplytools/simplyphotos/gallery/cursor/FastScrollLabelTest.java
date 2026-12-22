package com.simplytools.simplyphotos.gallery.cursor;

import static org.junit.Assert.assertEquals;

import android.app.Application;
import android.content.Context;
import android.database.MatrixCursor;

import com.simplytools.simplyphotos.queries.FotoSql;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Bug 2: with any sort but date, the fast-scroll label still showed the date.
 * Bug 3: after switching to date ascending, the top of the list showed the newest date.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class FastScrollLabelTest {
    private static final String[] COLUMNS = {
            FotoSql.SQL_COL_PK, FotoSql.SQL_COL_PATH, FotoSql.SQL_COL_DATE_TAKEN,
            FotoSql.SQL_COL_LAST_MODIFIED, FotoSql.SQL_COL_SIZE, FotoSql.SQL_COL_WIDTH,
            FotoSql.SQL_COL_LAT, FotoSql.SQL_COL_LON, FotoSql.SQL_COL_EXT_RATING};

    private static final long JAN_2020 = 1578873600000L; // 2020-01-13 00:00 UTC
    private static final long JUN_2024 = 1718236800000L; // 2024-06-13 00:00 UTC

    private final Context context = RuntimeEnvironment.getApplication();

    private static Object[] row(long id, String path, long taken, long size, int rating) {
        return new Object[]{id, path, taken, taken / 1000L, size, 4000L, 45.81, 8.59, rating};
    }

    private static String day(long millis) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getDefault());
        return f.format(new java.util.Date(millis));
    }

    private MatrixCursor oneRow() {
        MatrixCursor c = new MatrixCursor(COLUMNS);
        c.addRow(row(1, "/storage/emulated/0/DCIM/Camera/IMG_1.jpg", JAN_2020, 2_500_000L, 3));
        c.moveToFirst();
        return c;
    }

    /**
     * Bug: sorted by place, photos without GPS come first and the label fell back to
     * "10 / 23006". It must say that the photo has no location.
     */
    @Test
    public void placeSort_withoutGps_saysNoLocation() {
        MatrixCursor c = new MatrixCursor(COLUMNS);
        c.addRow(new Object[]{1L, "/sdcard/DCIM/a.jpg", JAN_2020, JAN_2020 / 1000L, 10L, 4000L, null, null, 0});
        c.moveToFirst();
        assertEquals(context.getString(com.simplytools.simplyphotos.R.string.fast_scroll_no_location),
                FastScrollLabel.format(context, c, FotoSql.SORT_BY_LOCATION));
    }

    /** Bug: sorted by place, the label showed coordinates where the user expected the place. */
    @Test
    public void placeSort_showsThePlaceNameOnceKnown() {
        FastScrollLabel.rememberPlaceName(45.81, 8.59, "Como, Italy");
        assertEquals("Como, Italy", FastScrollLabel.forDisplay(context, "45.81, 8.59", FotoSql.SORT_BY_LOCATION));
        assertEquals("not yet looked up", "1.00, 2.00",
                FastScrollLabel.forDisplay(context, "1.00, 2.00", FotoSql.SORT_BY_LOCATION));
        assertEquals("other sorts are left alone", "45.81, 8.59",
                FastScrollLabel.forDisplay(context, "45.81, 8.59", FotoSql.SORT_BY_NAME));
        String none = context.getString(com.simplytools.simplyphotos.R.string.fast_scroll_no_location);
        assertEquals(none, FastScrollLabel.forDisplay(context, none, FotoSql.SORT_BY_LOCATION));
    }

    @Test
    public void eachSortShowsItsOwnUnit() {
        MatrixCursor c = oneRow();
        assertEquals("Camera/IMG_1.jpg", FastScrollLabel.format(context, c, FotoSql.SORT_BY_NAME));
        assertEquals("Camera/IMG_1.jpg", FastScrollLabel.format(context, c, FotoSql.SORT_BY_NAME_LEN));
        assertEquals("2.4 MB", FastScrollLabel.format(context, c, FotoSql.SORT_BY_FILE_LEN));
        assertEquals("4000 px", FastScrollLabel.format(context, c, FotoSql.SORT_BY_WIDTH));
        assertEquals("45.81, 8.59", FastScrollLabel.format(context, c, FotoSql.SORT_BY_LOCATION));
        assertEquals("★★★☆☆", FastScrollLabel.format(context, c, FotoSql.SORT_BY_RATING));
        assertEquals(day(JAN_2020), FastScrollLabel.format(context, c, FotoSql.SORT_BY_MODIFICATION));
        assertEquals(day(JAN_2020), FastScrollLabel.format(context, c, FotoSql.SORT_BY_DATE));
    }

    @Test
    public void missingSortColumnGivesNoLabelInsteadOfTheDate() {
        MatrixCursor c = new MatrixCursor(new String[]{FotoSql.SQL_COL_PK, FotoSql.SQL_COL_DATE_TAKEN});
        c.addRow(new Object[]{1L, JAN_2020});
        c.moveToFirst();
        assertEquals("", FastScrollLabel.format(context, c, FotoSql.SORT_BY_FILE_LEN));
        assertEquals("", FastScrollLabel.format(context, c, FotoSql.SORT_BY_RATING));
    }

    @Test
    public void cacheFollowsANewCursorWithTheSameCount() {
        MatrixCursor descending = new MatrixCursor(COLUMNS);
        descending.addRow(row(2, "/p/b.jpg", JUN_2024, 1L, 0));
        descending.addRow(row(1, "/p/a.jpg", JAN_2020, 1L, 0));
        MatrixCursor ascending = new MatrixCursor(COLUMNS);
        ascending.addRow(row(1, "/p/a.jpg", JAN_2020, 1L, 0));
        ascending.addRow(row(2, "/p/b.jpg", JUN_2024, 1L, 0));

        FastScrollLabelCache cache = new FastScrollLabelCache();
        assertEquals(day(JUN_2024), cache.get(context, descending, FotoSql.SORT_BY_DATE, 0));
        // re-sorted: a new cursor with the same row count must not reuse the old labels
        assertEquals(day(JAN_2020), cache.get(context, ascending, FotoSql.SORT_BY_DATE, 0));
    }

    @Test
    public void cacheFollowsASortChange() {
        MatrixCursor c = oneRow();
        FastScrollLabelCache cache = new FastScrollLabelCache();
        assertEquals(day(JAN_2020), cache.get(context, c, FotoSql.SORT_BY_DATE, 0));
        assertEquals("Camera/IMG_1.jpg", cache.get(context, c, FotoSql.SORT_BY_NAME, 0));
    }

    @Test
    public void cacheKeepsTheCursorPosition() {
        MatrixCursor c = oneRow();
        c.moveToPosition(-1);
        new FastScrollLabelCache().get(context, c, FotoSql.SORT_BY_DATE, 0);
        assertEquals(-1, c.getPosition());
    }
}
