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

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Access to the device location for the "my location" button of the map. Location is asked
 * for only when that button is tapped, never at start. Android 12+ lets the user grant only an
 * approximate location: then the position comes from the network, not from GPS.
 */
public final class LocationAccess {
    public static final int REQUEST_LOCATION = 0x5D3;

    /** both are asked for together, so the user can choose precise or approximate */
    private static final String[] PERMISSIONS = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
    };

    /** how exactly the app may know where the device is */
    public enum Precision {
        NONE,
        /** network based, about the size of a town district */
        APPROXIMATE,
        /** gps */
        PRECISE
    }

    /** whether a position can be found for the "my location" button */
    public enum Availability {
        /** the user did not grant location access */
        DENIED,
        /** granted, but location is switched off on the device */
        TURNED_OFF,
        AVAILABLE
    }

    private LocationAccess() {
    }

    /** @return whether the device position can be found now */
    public static Availability getAvailability(Context context) {
        Precision granted = getGranted(context);
        if (granted == Precision.NONE) return Availability.DENIED;
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        List<String> enabled = (manager == null) ? new ArrayList<String>() : manager.getProviders(true);
        return getAvailability(granted, enabled);
    }

    /**
     * @param granted the precision the user granted
     * @param enabledProviders the location providers switched on in the device settings
     */
    public static Availability getAvailability(Precision granted, Collection<String> enabledProviders) {
        if (enabledProviders == null) {
            throw new IllegalArgumentException("enabledProviders must not be null");
        }
        List<String> usable = getLocationSources(granted);
        if (usable.isEmpty()) return Availability.DENIED;
        for (String source : usable) {
            if (enabledProviders.contains(source)) return Availability.AVAILABLE;
        }
        return Availability.TURNED_OFF;
    }

    /** @return the location precision the user has granted */
    public static Precision getGranted(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            // before android 6 the permissions in the manifest are granted on install
            return Precision.PRECISE;
        }
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            return Precision.PRECISE;
        }
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            return Precision.APPROXIMATE;
        }
        return Precision.NONE;
    }

    /** asks the user; the answer arrives in onRequestPermissionsResult with {@link #REQUEST_LOCATION} */
    public static void request(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            activity.requestPermissions(PERMISSIONS, REQUEST_LOCATION);
        }
    }

    /**
     * @return the {@link LocationManager} providers that can deliver a position with the
     * granted precision: asking gps with only approximate access throws a SecurityException
     */
    public static List<String> getLocationSources(Precision granted) {
        if (granted == null) {
            throw new IllegalArgumentException("granted must not be null");
        }
        List<String> sources = new ArrayList<>();
        if (granted == Precision.PRECISE) {
            sources.add(LocationManager.GPS_PROVIDER);
        }
        if (granted != Precision.NONE) {
            sources.add(LocationManager.NETWORK_PROVIDER);
        }
        return sources;
    }
}
