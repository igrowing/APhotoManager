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

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import com.simplytools.simplyphotos.lib.io.GeoRectangle;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Uses the lists that are shipped with the app. */
public class PlaceSearchTest {
    private static final String ASSETS = "../app/src/main/assets/";
    private static final int LIMIT = 6;

    private static PlaceSearch places;
    private static Locale oldLocale;

    @BeforeClass
    public static void load() throws IOException {
        oldLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
        try (InputStream towns = new FileInputStream(ASSETS + "places.tsv");
             InputStream regions = new FileInputStream(ASSETS + "regions.tsv")) {
            places = PlaceSearch.load(towns, regions);
        }
    }

    @AfterClass
    public static void restoreLocale() {
        Locale.setDefault(oldLocale);
    }

    private static String first(String text) {
        List<PlaceSearch.Place> found = places.find(text, LIMIT);
        return found.isEmpty() ? null : found.get(0).getLabel();
    }

    @Test
    public void townRegionAndCountry() {
        assertEquals("Siena, Tuscany, Italy", first("siena"));
        assertEquals("Mississippi, United States", first("mississippi"));
        assertEquals("Italy", first("Italy"));
    }

    @Test
    public void namesInOtherLanguages_withoutAccents() {
        assertEquals("Milan, Lombardy, Italy", first("Milano"));
        assertEquals("Tuscany, Italy", first("toscana"));
        assertEquals("Florence, Tuscany, Italy", first("Firenze"));
        assertEquals("Zürich, Zurich, Switzerland", first("zurich"));
    }

    @Test
    public void bigTownFirst_andTheBeginningIsEnough() {
        assertTrue(first("Paris"), first("Paris").endsWith("France"));
        assertTrue(first("New York"), first("New York").startsWith("New York City"));
        assertEquals("Mississippi, United States", first("mississip"));
    }

    @Test
    public void regionOrCountryAfterTheName() {
        assertEquals("Paris, Texas, United States", first("Paris, Texas"));
        assertEquals("Paris, Texas, United States", first("paris texas"));
        assertEquals("Paris, Texas, United States", first("Paris, tx"));
    }

    @Test
    public void unknownOrEmpty_findsNothing() {
        assertTrue(places.find("qqqqxyz", LIMIT).isEmpty());
        assertTrue(places.find(" , ", LIMIT).isEmpty());
        assertTrue(places.find("", LIMIT).isEmpty());
    }

    @Test
    public void notMoreThanTheLimit() {
        assertEquals(LIMIT, places.find("san", LIMIT).size());
    }

    @Test
    public void areaIsAroundThePlace() {
        GeoRectangle siena = places.find("Siena", 1).get(0).getArea();
        assertTrue(siena.getLatitudeMin() < 43.318 && siena.getLatitudeMax() > 43.318);
        assertTrue(siena.getLogituedMin() < 11.331 && siena.getLogituedMax() > 11.331);
        assertTrue("a town, not a region", siena.getLatitudeMax() - siena.getLatitudeMin() < 0.2);

        GeoRectangle state = places.find("Mississippi", 1).get(0).getArea();
        assertTrue(state.getLatitudeMax() - state.getLatitudeMin() > 3);
    }

    @Test(expected = IOException.class)
    public void malformedList_fails() throws IOException {
        PlaceSearch.load(new ByteArrayInputStream("x\t1\tIT\tA\t\t5\t1".getBytes(StandardCharsets.UTF_8)),
                new ByteArrayInputStream(new byte[0]));
    }
}
