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

package com.simplytools.simplyphotos.android.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.location.LocationManager;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Feature: "my location" on the map. With only approximate access (android 12+) gps must not
 * be asked: that throws a SecurityException.
 */
public class LocationAccessLogicTest {
    @Test
    public void precise_usesGpsAndNetwork() {
        assertEquals(Arrays.asList(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER),
                LocationAccess.getLocationSources(LocationAccess.Precision.PRECISE));
    }

    @Test
    public void approximate_usesOnlyTheNetwork() {
        assertEquals(Collections.singletonList(LocationManager.NETWORK_PROVIDER),
                LocationAccess.getLocationSources(LocationAccess.Precision.APPROXIMATE));
    }

    @Test
    public void none_usesNothing() {
        assertTrue(LocationAccess.getLocationSources(LocationAccess.Precision.NONE).isEmpty());
    }

    @Test
    public void locationSwitchedOff_isToldApartFromDenied() {
        assertEquals(LocationAccess.Availability.TURNED_OFF, LocationAccess.getAvailability(
                LocationAccess.Precision.PRECISE, Collections.singletonList(LocationManager.PASSIVE_PROVIDER)));
        assertEquals(LocationAccess.Availability.DENIED, LocationAccess.getAvailability(
                LocationAccess.Precision.NONE,
                Arrays.asList(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)));
    }

    @Test
    public void approximateAccess_needsTheNetworkProvider() {
        assertEquals("gps alone cannot be used with approximate access",
                LocationAccess.Availability.TURNED_OFF,
                LocationAccess.getAvailability(LocationAccess.Precision.APPROXIMATE,
                        Collections.singletonList(LocationManager.GPS_PROVIDER)));
        assertEquals(LocationAccess.Availability.AVAILABLE,
                LocationAccess.getAvailability(LocationAccess.Precision.APPROXIMATE,
                        Collections.singletonList(LocationManager.NETWORK_PROVIDER)));
        assertEquals(LocationAccess.Availability.AVAILABLE,
                LocationAccess.getAvailability(LocationAccess.Precision.PRECISE,
                        Collections.singletonList(LocationManager.GPS_PROVIDER)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void null_isRejected() {
        LocationAccess.getLocationSources(null);
    }
}
