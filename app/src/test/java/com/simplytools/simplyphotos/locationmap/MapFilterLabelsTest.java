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
package com.simplytools.simplyphotos.locationmap;

import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.simplytools.simplyphotos.Common;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.tagDB.Favorites;
import com.simplytools.simplyphotos.tagDB.TagSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Bug: the map did not tell that it shows only the favorites or the result of a search. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class MapFilterLabelsTest {
    private static final long TIMEOUT_MILLIS = 10000;

    private ActivityController<PhotoMapActivity> controller;

    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    private static MapFilter search(String text) {
        QueryParameter condition = new QueryParameter();
        TagSql.addFilterAny(condition, text);
        return new MapFilter(MapFilter.Kind.SEARCH, text, condition);
    }

    private static MapFilter favorites() {
        QueryParameter condition = new QueryParameter();
        TagSql.addWhereTagsIncluded(condition, Collections.singletonList(Favorites.TAG), false);
        return new MapFilter(MapFilter.Kind.FAVORITES, "Favorites", condition);
    }

    private void open(MapFilter... filters) {
        Intent intent = new Intent().putExtra(Common.EXTRA_QUERY,
                FotoSql.getQuery(FotoSql.QUERY_TYPE_DEFAULT).toReParseableString());
        MapFilter.putInto(intent, Arrays.asList(filters));
        controller = Robolectric.buildActivity(PhotoMapActivity.class, intent).setup();
    }

    private ViewGroup labels() {
        return controller.get().findViewById(R.id.map_filters);
    }

    private List<String> texts() {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < labels().getChildCount(); i++) {
            texts.add(((TextView) labels().getChildAt(i)).getText().toString());
        }
        return texts;
    }

    private static String where(List<MapFilter> filters) {
        QueryParameter query = MapFilter.createQuery(filters);
        return query.toAndroidWhere() + Arrays.toString(query.toAndroidParameters());
    }

    @Test
    public void filtersSurviveTheIntent() {
        Intent intent = new Intent();
        List<MapFilter> filters = Arrays.asList(search("dog"), favorites());
        MapFilter.putInto(intent, filters);

        List<MapFilter> read = MapFilter.getFrom(intent);
        assertEquals(2, read.size());
        assertEquals(MapFilter.Kind.SEARCH, read.get(0).kind);
        assertEquals("dog", read.get(0).label);
        assertEquals(where(filters), where(read));
        assertTrue(where(read), where(read).contains("%dog%") && where(read).contains("%;favorite;%"));
        assertFalse(where(read.subList(0, 1)).contains("favorite"));
        assertTrue("photos and videos only", where(Collections.<MapFilter>emptyList()).contains("media_type"));
    }

    @Test
    public void withoutFilterThereIsNoLabel() {
        open();
        assertEquals(0, labels().getChildCount());
    }

    /** Bug: the search field covered the back arrow, so it could not be tapped */
    @Test
    public void searchFieldIsBesideTheBackArrow() {
        open();
        View field = controller.get().getActionBar().getCustomView();
        int[] position = new int[2];
        field.getLocationOnScreen(position);
        assertTrue("starts at " + position[0], position[0] > 0);
    }

    @Test
    public void tapRemovesOneFilter_andUndoBringsItBack() {
        open(search("dog"), favorites());
        assertEquals(Arrays.asList("dog", "Favorites"), texts());

        labels().getChildAt(1).performClick();
        assertEquals(Arrays.asList("dog", "Undo: Favorites"), texts());
        labels().getChildAt(1).performClick();
        assertEquals(Arrays.asList("dog", "Favorites"), texts());
    }

    @Test
    public void undoDisappears() {
        open(search("dog"), favorites());
        labels().getChildAt(0).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(MapFilterLabels.UNDO_MILLIS, TimeUnit.MILLISECONDS);
        assertEquals(Collections.singletonList("Favorites"), texts());
    }

    @Test
    public void removedFilterStaysRemovedAfterARotation() {
        open(search("dog"), favorites());
        labels().getChildAt(0).performClick();
        controller.recreate();
        assertEquals(Collections.singletonList("Favorites"), texts());
    }

    @Test
    public void nothingToShow_isTold() throws InterruptedException {
        open(favorites());
        String expected = controller.get().getString(R.string.photo_map_no_location);
        labels().getChildAt(0).performClick();
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (!expected.equals(ShadowToast.getTextOfLatestToast()) && (System.currentTimeMillis() < end)) {
            Thread.sleep(20);
            ShadowLooper.idleMainLooper();
        }
        assertEquals(expected, ShadowToast.getTextOfLatestToast());
    }
}
