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
package com.simplytools.simplyphotos.gallery.cursor;

import android.app.Activity;
import android.database.MatrixCursor;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.tagDB.TagSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Feature: a star in the lower left corner of each thumbnail, lit when the photo is a favorite or
 * has other tags of the user.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class GalleryStarTest {
    private final Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
    private final GalleryCursorAdapter adapter = new GalleryCursorAdapter(activity, null, "test");

    private void show(String[] columns, Object... row) {
        MatrixCursor cursor = new MatrixCursor(columns);
        cursor.addRow(row);
        adapter.swapCursor(cursor);
    }

    private GalleryCursorAdapter.GridCellViewHolder bind() {
        return (GalleryCursorAdapter.GridCellViewHolder)
                adapter.getView(0, null, new FrameLayout(activity)).getTag();
    }

    private static String star(GalleryCursorAdapter.GridCellViewHolder holder) {
        assertEquals(View.VISIBLE, holder.star.getVisibility());
        return holder.star.getContentDescription().toString();
    }

    @Test
    public void starIsLitForPhotosWithTags() {
        String[] columns = {"_id", "_data", "tags"};
        show(columns, 1, "/p/a.jpg", null);
        assertEquals(activity.getString(R.string.star_empty), star(bind()));
        show(columns, 1, "/p/a.jpg", ";dog;");
        assertEquals(activity.getString(R.string.star_lit), star(bind()));
    }

    @Test
    public void changedTagsAreShownAtOnce() {
        show(new String[]{"_id", "_data", "tags"}, 1, "/p/a.jpg", null);
        adapter.setTags(1, Collections.singletonList("favorite"));
        assertEquals(activity.getString(R.string.star_lit), star(bind()));
        adapter.setTags(1, Collections.<String>emptyList());
        assertEquals(activity.getString(R.string.star_empty), star(bind()));
    }

    @Test
    public void groupsHaveNoStar() {
        show(new String[]{"_id", "_data", FotoSql.SQL_COL_COUNT}, 1, "/p/a.jpg", 5);
        assertEquals(View.GONE, bind().star.getVisibility());
    }

    @Test
    public void queriesForPhotosAlsoGetTheTags_once() {
        QueryParameter photos = new QueryParameter(FotoSql.queryDetail);
        TagSql.includeTagsColumn(photos);
        TagSql.includeTagsColumn(photos);
        assertEquals(FotoSql.DEFAULT_GALLERY_COLUMNS.length + 1, photos.toColumns().length);

        QueryParameter groups = new QueryParameter().addColumn("_id").addGroupBy("_data");
        TagSql.includeTagsColumn(groups);
        assertEquals(1, groups.toColumns().length);
        assertFalse(TagSql.canReadTags(29, false));
        assertTrue(TagSql.canReadTags(28, false));
    }

    @Test
    public void onlyATouchOnTheStarCounts_andOnlyOnce() {
        GridView grid = new GridView(activity);
        grid.setNumColumns(1);
        show(new String[]{"_id", "_data", "tags"}, 1, "/p/a.jpg", null);
        grid.setAdapter(adapter);
        activity.setContentView(grid);
        GalleryZoomController controller = new GalleryZoomController(grid, new GalleryZoomController.Listener() {
            @Override
            public void onCellWidthChanged(int cellWidthPx) {
                // not needed here
            }
        });
        int size = 300;
        grid.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        grid.layout(0, 0, size, size);
        View cell = grid.getChildAt(0);
        View star = ((GalleryCursorAdapter.GridCellViewHolder) cell.getTag()).star;
        assertEquals("lower left corner", 0, star.getLeft());
        assertEquals(cell.getHeight(), star.getBottom());

        touch(grid, cell.getLeft() + 5, cell.getBottom() - 5);
        assertTrue(controller.takeTouchOn(star));
        assertFalse("a click without a touch", controller.takeTouchOn(star));
        touch(grid, cell.getLeft() + cell.getWidth() / 2, cell.getTop() + cell.getHeight() / 2);
        assertFalse(controller.takeTouchOn(star));
    }

    private static void touch(GridView grid, int x, int y) {
        MotionEvent down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0);
        grid.dispatchTouchEvent(down);
        down.recycle();
    }
}
