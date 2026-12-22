package com.simplytools.simplyphotos.queries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.database.Cursor;
import android.database.MatrixCursor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Newer MediaStore versions (seen on API 37) reject the legacy columns bookmark, description
 * and tags. The media copy binds by column position, so the provider cursor without those
 * columns must still be readable in the full expected layout, with the missing ones as NULL.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class ColumnLayoutCursorTest {
    private static final String[] LAYOUT = {"_id", "bookmark", "_data", "tags", "latitude"};

    @Test
    public void missingColumnsReadAsNullAtTheirExpectedPosition() {
        MatrixCursor source = new MatrixCursor(new String[]{"_data", "_id", "latitude"});
        source.addRow(new Object[]{"/sdcard/a.jpg", 7L, 45.5});

        Cursor c = new ColumnLayoutCursor(source, LAYOUT);

        assertEquals(LAYOUT.length, c.getColumnCount());
        assertTrue(c.moveToFirst());
        assertEquals(7L, c.getLong(0));
        assertTrue("bookmark is not provided", c.isNull(1));
        assertEquals("/sdcard/a.jpg", c.getString(2));
        assertTrue("tags is not provided", c.isNull(3));
        assertEquals(45.5, c.getDouble(4), 0.0001);
        assertFalse(c.isNull(4));
    }

    @Test
    public void columnNamesAndIndexesFollowTheExpectedLayout() {
        MatrixCursor source = new MatrixCursor(new String[]{"_id"});
        Cursor c = new ColumnLayoutCursor(source, LAYOUT);

        assertEquals(3, c.getColumnIndex("tags"));
        assertEquals("bookmark", c.getColumnName(1));
        assertEquals(-1, c.getColumnIndex("unknown"));
    }

    @Test
    public void optionalColumnsAreRemovedFromAProjection() {
        String[] result = ColumnLayoutCursor.without(LAYOUT, "bookmark", "tags");
        assertEquals(3, result.length);
        assertEquals("_id", result[0]);
        assertEquals("_data", result[1]);
        assertEquals("latitude", result[2]);
    }
}
