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

package com.simplytools.simplyphotos.lib.geo;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Feature: photo-count pins on the map never overlap. Pins whose icons would overlap on the
 * screen are merged into one pin that carries the sum of their counts.
 */
public class MapMarkerMergerTest {
    /** whole world map at zoom 10 with 256 pixel tiles */
    private static final double MAP_SIZE_Z10 = 256.0 * 1024;
    private static final int ICON_W = 40;
    private static final int ICON_H = 60;

    /** degrees of longitude per pixel at zoom 10 */
    private static final double DEG_PER_PX = 360.0 / MAP_SIZE_Z10;

    @Test
    public void farApartPins_stayAsTheyAre() {
        MapMarkerMerger.Marker a = new MapMarkerMerger.Marker(1, 48.0, 11.0, 3, 0);
        MapMarkerMerger.Marker b = new MapMarkerMerger.Marker(2, 48.0, 11.0 + 200 * DEG_PER_PX, 5, 0);

        List<MapMarkerMerger.Marker> result = merge(a, b);

        assertEquals(2, result.size());
        assertTrue(result.contains(a));
        assertTrue(result.contains(b));
    }

    @Test
    public void mergedPin_coversTheAreaOfAllItsPhotos() {
        MapMarkerMerger.Marker a = new MapMarkerMerger.Marker(1, 48.0, 11.0, 1, 0.001);
        MapMarkerMerger.Marker b = new MapMarkerMerger.Marker(2, 48.0, 11.0 + 20 * DEG_PER_PX, 3, 0.001);

        MapMarkerMerger.Marker merged = merge(a, b).get(0);

        assertEquals(47.999, merged.getLatitudeMin(), 1e-9);
        assertEquals(48.001, merged.getLatitudeMax(), 1e-9);
        assertEquals(10.999, merged.getLongitudeMin(), 1e-9);
        assertEquals(11.001 + 20 * DEG_PER_PX, merged.getLongitudeMax(), 1e-9);
    }

    @Test
    public void countLabel_staysShortForHugeCounts() {
        assertEquals("7", MapMarkerMerger.countLabel(7));
        assertEquals("9999", MapMarkerMerger.countLabel(9999));
        assertEquals("12k", MapMarkerMerger.countLabel(12345));
    }

    @Test
    public void overlappingPins_becomeOnePinWithTheSumOfTheCounts() {
        MapMarkerMerger.Marker small = new MapMarkerMerger.Marker(1, 48.0, 11.0, 1, 0);
        MapMarkerMerger.Marker big = new MapMarkerMerger.Marker(2, 48.0, 11.0 + 20 * DEG_PER_PX, 3, 0);

        List<MapMarkerMerger.Marker> result = merge(small, big);

        assertEquals(1, result.size());
        MapMarkerMerger.Marker merged = result.get(0);
        assertEquals("counts add up", 4, merged.getCount());
        assertEquals("the pin keeps the id of the bigger group (its thumbnail)", 2, merged.getId());
        assertEquals("the position is weighted by the counts",
                11.0 + 15 * DEG_PER_PX, merged.getLongitude(), 1e-9);
        assertEquals(48.0, merged.getLatitude(), 1e-9);
    }

    @Test
    public void iconsTouchingOnlyAtTheirEdge_doNotOverlap() {
        MapMarkerMerger.Marker a = new MapMarkerMerger.Marker(1, 0.0, 0.0, 1, 0);
        MapMarkerMerger.Marker b = new MapMarkerMerger.Marker(2, 0.0, ICON_W * DEG_PER_PX, 1, 0);

        assertEquals(2, merge(a, b).size());
    }

    @Test
    public void verticalOverlapUsesTheIconHeight() {
        // 50 px apart vertically: more than the width (40), less than the height (60)
        double lat = 48.0;
        double latBelow = latitudeAtPixelOffset(lat, 50);
        MapMarkerMerger.Marker a = new MapMarkerMerger.Marker(1, lat, 11.0, 1, 0);
        MapMarkerMerger.Marker b = new MapMarkerMerger.Marker(2, latBelow, 11.0, 1, 0);

        assertEquals(1, merge(a, b).size());
    }

    @Test
    public void aMergedPinThatNowOverlapsAThirdOne_isMergedAgain() {
        // a-c do not overlap (55 px): after merging a+b at 17.5 px, that pin overlaps c (37.5 px)
        MapMarkerMerger.Marker a = new MapMarkerMerger.Marker(1, 0.0, 0.0, 1, 0);
        MapMarkerMerger.Marker b = new MapMarkerMerger.Marker(2, 0.0, 35 * DEG_PER_PX, 1, 0);
        MapMarkerMerger.Marker c = new MapMarkerMerger.Marker(3, 0.0, 55 * DEG_PER_PX, 1, 0);

        List<MapMarkerMerger.Marker> result = merge(a, b, c);

        assertEquals(1, result.size());
        assertEquals(3, result.get(0).getCount());
    }

    @Test
    public void noTwoResultingPinsOverlap() {
        List<MapMarkerMerger.Marker> input = new ArrayList<>();
        int id = 1;
        // a dense 30 x 30 grid of groups, 13 px apart, like the sql grouping at high density
        for (int row = 0; row < 30; row++) {
            for (int col = 0; col < 30; col++) {
                input.add(new MapMarkerMerger.Marker(id, latitudeAtPixelOffset(48.0, row * 13),
                        11.0 + col * 13 * DEG_PER_PX, 1 + (id % 7), 0));
                id++;
            }
        }
        int total = 0;
        for (MapMarkerMerger.Marker m : input) total += m.getCount();

        List<MapMarkerMerger.Marker> result =
                MapMarkerMerger.mergeOverlapping(input, MAP_SIZE_Z10, ICON_W, ICON_H);

        int resultTotal = 0;
        for (MapMarkerMerger.Marker m : result) resultTotal += m.getCount();
        assertEquals("no photo is lost or counted twice", total, resultTotal);
        for (int i = 0; i < result.size(); i++) {
            for (int j = i + 1; j < result.size(); j++) {
                assertTrue(result.get(i) + " overlaps " + result.get(j),
                        !MapMarkerMerger.overlaps(result.get(i), result.get(j), MAP_SIZE_Z10, ICON_W, ICON_H));
            }
        }
    }

    @Test
    public void zoomingIn_separatesPinsAgain() {
        MapMarkerMerger.Marker a = new MapMarkerMerger.Marker(1, 48.0, 11.0, 1, 0);
        MapMarkerMerger.Marker b = new MapMarkerMerger.Marker(2, 48.0, 11.0 + 20 * DEG_PER_PX, 1, 0);

        assertEquals(1, MapMarkerMerger.mergeOverlapping(Arrays.asList(a, b), MAP_SIZE_Z10, ICON_W, ICON_H).size());
        assertEquals(2, MapMarkerMerger.mergeOverlapping(Arrays.asList(a, b), MAP_SIZE_Z10 * 4, ICON_W, ICON_H).size());
    }

    @Test
    public void emptyInput_givesEmptyResult() {
        assertEquals(0, MapMarkerMerger.mergeOverlapping(
                Collections.<MapMarkerMerger.Marker>emptyList(), MAP_SIZE_Z10, ICON_W, ICON_H).size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void nullInput_isRejected() {
        MapMarkerMerger.mergeOverlapping(null, MAP_SIZE_Z10, ICON_W, ICON_H);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroMapSize_isRejected() {
        MapMarkerMerger.mergeOverlapping(Collections.<MapMarkerMerger.Marker>emptyList(), 0, ICON_W, ICON_H);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroIconSize_isRejected() {
        MapMarkerMerger.mergeOverlapping(Collections.<MapMarkerMerger.Marker>emptyList(), MAP_SIZE_Z10, 0, ICON_H);
    }

    private static List<MapMarkerMerger.Marker> merge(MapMarkerMerger.Marker... markers) {
        return MapMarkerMerger.mergeOverlapping(Arrays.asList(markers), MAP_SIZE_Z10, ICON_W, ICON_H);
    }

    /** latitude that lies the given number of pixels south of lat in web mercator at zoom 10 */
    private static double latitudeAtPixelOffset(double lat, double pixelsSouth) {
        double y = MapMarkerMerger.mercatorY(lat, MAP_SIZE_Z10) + pixelsSouth;
        double n = Math.PI - 2.0 * Math.PI * y / MAP_SIZE_Z10;
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }
}
