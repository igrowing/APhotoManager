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

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class PlaceIndexTest {
    private static final String LIST = "# comment\n"
            + "-17.800\t179.900\tFJ\tEast of the line\n"
            + "45.464\t9.190\tIT\tMilano\n"
            + "45.922\t8.552\tIT\tVerbània\tVerbania\n";

    private static PlaceIndex index(String list) throws IOException {
        return PlaceIndex.load(new ByteArrayInputStream(list.getBytes("UTF-8")));
    }

    @Test
    public void findsTheClosestTown() throws IOException {
        PlaceIndex.Place place = index(LIST).findNearest(45.90, 8.50, 25);
        assertEquals("Verbània", place.name);
        assertEquals("Verbania", place.asciiName);
        assertEquals("IT", place.countryCode);
    }

    @Test
    public void columnsOfTheSearchAreIgnored() throws IOException {
        PlaceIndex.Place place = index("43.318\t11.331\tIT\tSiena\t\t53901\t16\tSienne|Sienna\n")
                .findNearest(43.3, 11.3, 25);
        assertEquals("Siena", place.name);
        assertNull(place.asciiName);
    }

    @Test
    public void nothingNear_isNull() throws IOException {
        assertNull("the open sea gets no made-up town", index(LIST).findNearest(40, -30, 25));
    }

    @Test
    public void worksAcrossTheDateLine() throws IOException {
        assertEquals("East of the line", index(LIST).findNearest(-17.8, -179.95, 25).name);
    }

    @Test(expected = IOException.class)
    public void malformedLine_fails() throws IOException {
        index("45.1\tnot a number\tIT\tMilano\n");
    }

    @Test(expected = IOException.class)
    public void unsortedList_fails() throws IOException {
        index("45.1\t9\tIT\tA\n44.1\t9\tIT\tB\n");
    }
}
