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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the town next to a position without network. The towns come from a tab separated list
 * "latitude, longitude, country code, name[, name in ascii[, more for PlaceSearch]]", sorted by
 * latitude; lines that start with # are comments.
 */
public final class PlaceIndex {
    private static final double KM_PER_DEGREE = 111.2;

    /** a town of the list */
    public static final class Place {
        public final double latitude;
        public final double longitude;
        /** ISO 3166 code like "IT" */
        public final String countryCode;
        public final String name;
        /** the name without accents, or null when it is the same as {@link #name} */
        public final String asciiName;

        Place(double latitude, double longitude, String countryCode, String name, String asciiName) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.countryCode = countryCode;
            this.name = name;
            this.asciiName = asciiName;
        }
    }

    private final List<Place> places;

    private PlaceIndex(List<Place> places) {
        this.places = places;
    }

    /** @throws IOException if the list can not be read, is not sorted or has a malformed line */
    public static PlaceIndex load(InputStream in) throws IOException {
        List<Place> places = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, Charset.forName("UTF-8")));
        double lastLatitude = -90;
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] fields = line.split("\t", 6);
            if (fields.length < 4) throw new IOException("malformed place: " + line);
            Place place;
            try {
                place = new Place(Double.parseDouble(fields[0]), Double.parseDouble(fields[1]),
                        fields[2], fields[3], ((fields.length > 4) && !fields[4].isEmpty()) ? fields[4] : null);
            } catch (NumberFormatException ex) {
                throw new IOException("malformed place: " + line, ex);
            }
            if (place.latitude < lastLatitude) throw new IOException("places are not sorted: " + line);
            lastLatitude = place.latitude;
            places.add(place);
        }
        return new PlaceIndex(places);
    }

    /** @return the closest town within maxKm, or null when there is none */
    public Place findNearest(double latitude, double longitude, double maxKm) {
        double maxLatitudeDiff = maxKm / KM_PER_DEGREE;
        double kmPerLongitudeDegree = KM_PER_DEGREE * Math.cos(Math.toRadians(latitude));
        Place nearest = null;
        double nearestKm = maxKm;
        for (int i = firstFrom(latitude - maxLatitudeDiff); i < places.size(); i++) {
            Place place = places.get(i);
            if (place.latitude > latitude + maxLatitudeDiff) break;
            double longitudeDiff = Math.abs(place.longitude - longitude);
            // across the date line
            if (longitudeDiff > 180) longitudeDiff = 360 - longitudeDiff;
            double km = Math.hypot((place.latitude - latitude) * KM_PER_DEGREE, longitudeDiff * kmPerLongitudeDegree);
            if (km <= nearestKm) {
                nearestKm = km;
                nearest = place;
            }
        }
        return nearest;
    }

    /** @return index of the first place that is not south of latitude */
    private int firstFrom(double latitude) {
        int low = 0;
        int high = places.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (places.get(middle).latitude < latitude) low = middle + 1; else high = middle;
        }
        return low;
    }
}
