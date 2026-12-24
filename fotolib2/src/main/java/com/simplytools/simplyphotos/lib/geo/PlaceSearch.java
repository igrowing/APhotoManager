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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.simplytools.simplyphotos.lib.io.GeoRectangle;

/**
 * Finds towns, regions and countries by their name without network. The lists are made by
 * assets-src/make_places.py.
 */
public final class PlaceSearch {
    private static final int TOWN_COLUMNS = 8;
    private static final int REGION_COLUMNS = 9;
    private static final double KM_PER_DEGREE = 111.2;
    /** who looks for "New York" means the city and not the region, unless the city is small */
    private static final int REGION_IS_LESS_IMPORTANT = 10;

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[\\s'\u2019.\\-]+");

    /** how well a name fits, the best first */
    private enum Fit {SAME, STARTS_WITH, WORD_STARTS_WITH, NONE}

    /** a town, region or country */
    public static final class Place {
        /** ISO 3166 code like "IT", for a region followed by its code like "IT.16" */
        private final String code;
        private final String name;
        /** all names, simplified, each between two line feeds */
        private final String keys;
        private final long importance;
        private final double south;
        private final double west;
        private final double north;
        private final double east;
        /** null for a country */
        private final String regionName;

        private Place(String code, String name, String keys, long importance,
                      double south, double west, double north, double east, String regionName) {
            this.code = code;
            this.name = name;
            this.keys = keys;
            this.importance = importance;
            this.south = south;
            this.west = west;
            this.north = north;
            this.east = east;
            this.regionName = regionName;
        }

        private String getCountryCode() {
            int end = code.indexOf('.');
            return (end < 0) ? code : code.substring(0, end);
        }

        /** @return i.e. "Siena, Tuscany, Italy", with the country in the language of the phone */
        public String getLabel() {
            String country = new Locale("", getCountryCode()).getDisplayCountry();
            if (code.indexOf('.') < 0) return country;
            boolean showRegion = (regionName != null) && !regionName.equals(name);
            return name + (showRegion ? ", " + regionName : "") + ", " + country;
        }

        public GeoRectangle getArea() {
            GeoRectangle area = new GeoRectangle();
            area.setLatitude(south, north);
            area.setLogitude(west, east);
            return area;
        }

        @Override
        public String toString() {
            return getLabel();
        }
    }

    private static final class Match {
        private final Place place;
        private final Fit fit;

        private Match(Place place, Fit fit) {
            this.place = place;
            this.fit = fit;
        }
    }

    private final List<Place> mPlaces = new ArrayList<>();
    /** countries and regions by their code */
    private final Map<String, Place> mRegions = new HashMap<>();

    private PlaceSearch() {
    }

    /** @throws IOException if a list can not be read or has a malformed line */
    public static PlaceSearch load(InputStream towns, InputStream regions) throws IOException {
        PlaceSearch result = new PlaceSearch();
        for (String[] fields : readLines(regions, REGION_COLUMNS)) result.addRegion(fields);
        BufferedReader reader = createReader(towns);
        String line;
        while ((line = reader.readLine()) != null) {
            if (!isComment(line)) result.addTown(split(line, TOWN_COLUMNS));
        }
        return result;
    }

    private static BufferedReader createReader(InputStream in) {
        return new BufferedReader(new InputStreamReader(in, Charset.forName("UTF-8")));
    }

    private static boolean isComment(String line) {
        return line.isEmpty() || line.startsWith("#");
    }

    private static List<String[]> readLines(InputStream in, int columns) throws IOException {
        List<String[]> lines = new ArrayList<>();
        BufferedReader reader = createReader(in);
        String line;
        while ((line = reader.readLine()) != null) {
            if (!isComment(line)) lines.add(split(line, columns));
        }
        return lines;
    }

    /** @return all columns: empty ones at the end are not in the file */
    private static String[] split(String line, int columns) throws IOException {
        String[] found = line.split("\t", columns);
        String[] result = new String[columns];
        for (int i = 0; i < columns; i++) result[i] = (i < found.length) ? found[i] : "";
        return result;
    }

    // code, south, west, north, east, people, name, ascii name, other names
    private void addRegion(String[] f) throws IOException {
        try {
            boolean country = f[0].indexOf('.') < 0;
            Place region = new Place(f[0], f[6], getKeys(f[6], f[7], f[8]),
                    Long.parseLong(f[5]) / (country ? 1 : REGION_IS_LESS_IMPORTANT),
                    Double.parseDouble(f[1]), Double.parseDouble(f[2]),
                    Double.parseDouble(f[3]), Double.parseDouble(f[4]), null);
            mPlaces.add(region);
            mRegions.put(region.code, region);
        } catch (NumberFormatException ex) {
            throw new IOException("malformed region: " + f[0], ex);
        }
    }

    // latitude, longitude, country, name, ascii name, people, region, other names
    private void addTown(String[] f) throws IOException {
        try {
            double latitude = Double.parseDouble(f[0]);
            double longitude = Double.parseDouble(f[1]);
            long people = Long.parseLong(f[5]);
            double height = getRadiusKm(people) / KM_PER_DEGREE;
            double width = height / Math.max(0.1, Math.cos(Math.toRadians(latitude)));
            Place region = mRegions.get(f[2] + "." + f[6]);
            mPlaces.add(new Place((region != null) ? region.code : f[2] + ".", f[3], getKeys(f[3], f[4], f[7]),
                    people, latitude - height, longitude - width, latitude + height, longitude + width,
                    (region != null) ? region.name : null));
        } catch (NumberFormatException ex) {
            throw new IOException("malformed town: " + f[3], ex);
        }
    }

    private static double getRadiusKm(long people) {
        if (people > 1000000) return 12;
        return (people > 100000) ? 6 : 3;
    }

    private static String getKeys(String name, String asciiName, String otherNames) {
        StringBuilder keys = new StringBuilder("\n").append(simplify(name)).append('\n');
        if (!asciiName.isEmpty()) keys.append(simplify(asciiName)).append('\n');
        if (!otherNames.isEmpty()) {
            for (String other : otherNames.split("\\|")) keys.append(simplify(other)).append('\n');
        }
        return keys.toString();
    }

    /** upper case, accents and hyphens make no difference */
    private static String simplify(String name) {
        String result = SEPARATORS.matcher(name).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < result.length(); i++) {
            if (result.charAt(i) > 127) {
                return ACCENTS.matcher(Normalizer.normalize(result, Normalizer.Form.NFD)).replaceAll("");
            }
        }
        return result;
    }

    /**
     * @param text the beginning of a name; "Paris, Texas" or "Paris Texas" finds the one in Texas
     * @return the best places first, not more than limit
     */
    public List<Place> find(String text, int limit) {
        int comma = text.indexOf(',');
        if (comma >= 0) return find(simplify(text.substring(0, comma)), simplify(text.substring(comma + 1)), limit);

        String name = simplify(text);
        List<Place> found = find(name, "", limit);
        int space = name.lastIndexOf(' ');
        if (!found.isEmpty() || (space < 0)) return found;
        return find(name.substring(0, space), name.substring(space + 1), limit);
    }

    private List<Place> find(String name, String inside, int limit) {
        List<Place> result = new ArrayList<>();
        if (name.isEmpty()) return result;

        List<Match> matches = new ArrayList<>();
        for (Place place : mPlaces) {
            Fit fit = getFit(place.keys, name);
            if ((fit != Fit.NONE) && isInside(place, inside)) matches.add(new Match(place, fit));
        }
        Collections.sort(matches, new Comparator<Match>() {
            @Override
            public int compare(Match a, Match b) {
                int byFit = a.fit.compareTo(b.fit);
                return (byFit != 0) ? byFit : Long.compare(b.place.importance, a.place.importance);
            }
        });
        for (int i = 0; (i < matches.size()) && (i < limit); i++) result.add(matches.get(i).place);
        return result;
    }

    private static Fit getFit(String keys, String name) {
        if (keys.contains("\n" + name + "\n")) return Fit.SAME;
        if (keys.contains("\n" + name)) return Fit.STARTS_WITH;
        return keys.contains(" " + name) ? Fit.WORD_STARTS_WITH : Fit.NONE;
    }

    /** @param inside simplified name or code of a region or country, may be empty */
    private boolean isInside(Place place, String inside) {
        if (inside.isEmpty()) return true;
        for (String code : new String[]{place.code, place.getCountryCode()}) {
            Place region = mRegions.get(code);
            if ((region != null) && (region != place) && ((getFit(region.keys, inside) != Fit.NONE)
                    || code.toLowerCase(Locale.ROOT).equals(inside)
                    || code.toLowerCase(Locale.ROOT).endsWith("." + inside))) return true;
        }
        return false;
    }
}
