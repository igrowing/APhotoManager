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

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Merges photo-count map pins that are close together on the screen, so that the map stays easy to
 * read. The database groups photos into grid cells that are much smaller than the wanted distance
 * between two pins. This works in the screen pixels of the web mercator projection used by the map (osmdroid, OpenStreetMap).
 *
 * <p>Pins that cross the 180° meridian are not merged with pins on the other side.</p>
 */
public final class MapMarkerMerger {
    /** web mercator cannot show the poles: latitudes are clamped to this */
    private static final double MAX_LATITUDE = 85.05112878;
    /** rounding tolerance in pixels, so icons that only touch do not count as overlapping */
    private static final double EPSILON_PX = 1e-6;

    private MapMarkerMerger() {
    }

    /** A pin: a group of {@link #getCount()} photos shown at one position. */
    public static final class Marker {
        private final int id;
        private final double latitude;
        private final double longitude;
        private final int count;
        private final double latitudeMin;
        private final double latitudeMax;
        private final double longitudeMin;
        private final double longitudeMax;

        /**
         * @param id database id of one photo of the group; its thumbnail stands for the pin
         * @param count number of photos in the group, at least 1
         * @param halfSizeDegrees half the size of the area around the position that holds the photos
         */
        public Marker(int id, double latitude, double longitude, int count, double halfSizeDegrees) {
            this(id, latitude, longitude, count,
                    latitude - halfSizeDegrees, latitude + halfSizeDegrees,
                    longitude - halfSizeDegrees, longitude + halfSizeDegrees);
        }

        private Marker(int id, double latitude, double longitude, int count,
                       double latitudeMin, double latitudeMax, double longitudeMin, double longitudeMax) {
            if (count < 1) {
                throw new IllegalArgumentException("count must be at least 1, was " + count);
            }
            this.id = id;
            this.latitude = latitude;
            this.longitude = longitude;
            this.count = count;
            this.latitudeMin = latitudeMin;
            this.latitudeMax = latitudeMax;
            this.longitudeMin = longitudeMin;
            this.longitudeMax = longitudeMax;
        }

        public int getId() {
            return id;
        }

        public double getLatitude() {
            return latitude;
        }

        public double getLongitude() {
            return longitude;
        }

        public int getCount() {
            return count;
        }

        /** the area that holds all photos of the pin */
        public double getLatitudeMin() {
            return latitudeMin;
        }

        public double getLatitudeMax() {
            return latitudeMax;
        }

        public double getLongitudeMin() {
            return longitudeMin;
        }

        public double getLongitudeMax() {
            return longitudeMax;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Marker)) return false;
            Marker other = (Marker) o;
            return (id == other.id) && (count == other.count)
                    && (Double.compare(latitude, other.latitude) == 0)
                    && (Double.compare(longitude, other.longitude) == 0)
                    && (Double.compare(latitudeMin, other.latitudeMin) == 0)
                    && (Double.compare(latitudeMax, other.latitudeMax) == 0)
                    && (Double.compare(longitudeMin, other.longitudeMin) == 0)
                    && (Double.compare(longitudeMax, other.longitudeMax) == 0);
        }

        @Override
        public int hashCode() {
            int result = id;
            result = 31 * result + hash(latitude);
            result = 31 * result + hash(longitude);
            result = 31 * result + count;
            return result;
        }

        /** Double.hashCode(double) needs android api 24 */
        private static int hash(double value) {
            long bits = Double.doubleToLongBits(value);
            return (int) (bits ^ (bits >>> 32));
        }

        @Override
        public String toString() {
            return "Marker#" + id + "(" + latitude + "," + longitude + ")x" + count;
        }
    }

    /**
     * @param markers the pins of the visible area
     * @param mapSizePx width of the whole world map in pixels at the current zoom level
     *                  (tile size * 2^zoom)
     * @param iconWidthPx width of a pin icon in pixels
     * @param iconHeightPx height of a pin icon in pixels
     * @return pins of which no two overlap; the sum of the counts is unchanged
     */
    public static List<Marker> mergeOverlapping(List<Marker> markers, double mapSizePx,
                                                int iconWidthPx, int iconHeightPx) {
        if (markers == null) {
            throw new IllegalArgumentException("markers must not be null");
        }
        checkGeometry(mapSizePx, iconWidthPx, iconHeightPx);

        List<Marker> pins = new ArrayList<>(markers);
        // the biggest groups absorb the smaller ones: their position and thumbnail win
        Collections.sort(pins, new Comparator<Marker>() {
            @Override
            public int compare(Marker a, Marker b) {
                if (a.count != b.count) return Integer.compare(b.count, a.count);
                return Integer.compare(a.id, b.id);
            }
        });

        // a merged pin moves, so it may now overlap a pin it did not overlap before: repeat
        boolean merged = true;
        while (merged) {
            merged = false;
            for (int i = 0; i < pins.size(); i++) {
                Marker current = pins.get(i);
                int j = i + 1;
                while (j < pins.size()) {
                    Marker other = pins.get(j);
                    if (overlaps(current, other, mapSizePx, iconWidthPx, iconHeightPx)) {
                        current = combine(current, other);
                        pins.remove(j);
                        merged = true;
                    } else {
                        j++;
                    }
                }
                pins.set(i, current);
            }
        }
        return pins;
    }

    /**
     * @return the text of a pin: short enough to be written on every pin in the same font size
     */
    public static String countLabel(int count) {
        return (count < 10000) ? String.valueOf(count) : (count / 1000) + "k";
    }

    /** @return true if the icons of the two pins overlap on the screen */
    public static boolean overlaps(Marker a, Marker b, double mapSizePx, int iconWidthPx, int iconHeightPx) {
        checkGeometry(mapSizePx, iconWidthPx, iconHeightPx);
        double dx = Math.abs(mercatorX(a.longitude, mapSizePx) - mercatorX(b.longitude, mapSizePx));
        double dy = Math.abs(mercatorY(a.latitude, mapSizePx) - mercatorY(b.latitude, mapSizePx));
        return (dx < iconWidthPx - EPSILON_PX) && (dy < iconHeightPx - EPSILON_PX);
    }

    /** @return horizontal pixel of the longitude on a world map of the given size */
    static double mercatorX(double longitude, double mapSizePx) {
        return (longitude + 180.0) / 360.0 * mapSizePx;
    }

    /** @return vertical pixel (north = 0) of the latitude on a world map of the given size */
    static double mercatorY(double latitude, double mapSizePx) {
        double lat = Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, latitude));
        double sin = Math.sin(Math.toRadians(lat));
        return (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * mapSizePx;
    }

    private static Marker combine(Marker lead, Marker other) {
        int count = lead.count + other.count;
        // the pins are close together: weighting degrees is as good as weighting pixels
        double latitude = (lead.latitude * lead.count + other.latitude * other.count) / count;
        double longitude = (lead.longitude * lead.count + other.longitude * other.count) / count;
        int id = (other.count > lead.count) ? other.id : lead.id;
        return new Marker(id, latitude, longitude, count,
                Math.min(lead.latitudeMin, other.latitudeMin), Math.max(lead.latitudeMax, other.latitudeMax),
                Math.min(lead.longitudeMin, other.longitudeMin), Math.max(lead.longitudeMax, other.longitudeMax));
    }

    private static void checkGeometry(double mapSizePx, int iconWidthPx, int iconHeightPx) {
        if (!(mapSizePx > 0)) {
            throw new IllegalArgumentException("mapSizePx must be positive, was " + mapSizePx);
        }
        if ((iconWidthPx <= 0) || (iconHeightPx <= 0)) {
            throw new IllegalArgumentException("icon size must be positive, was "
                    + iconWidthPx + "x" + iconHeightPx);
        }
    }
}
