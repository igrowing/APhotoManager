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
package com.simplytools.simplyphotos.autotag;

import android.annotation.TargetApi;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.android.util.LongTaskService;
import com.simplytools.simplyphotos.android.util.StorageAccess;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.MediaDBRepository;

/**
 * Decides when photos are recognized: as soon as the app is opened ({@link #scanWhileOpen}), and in
 * a job while it is closed ({@link AutoTagJobService}).
 */
public final class AutoTagger {
    /** up to that many photos are recognized without a notification, also with a low battery */
    static final int MAX_AT_ONCE = 50;
    private static final int CHECK_BATTERY_EVERY = 10;
    /** below that many photos wait for the charger */
    static final int MIN_BATTERY_PERCENT = 20;
    /** no photo takes that long: the phone did not let the app work */
    private static final long FROZEN_MILLIS = 2L * 60 * 1000;

    private static final String PREF_WAS_FROZEN = "wasFrozen";

    /** one scan at a time */
    private static final ReentrantLock sScanLock = new ReentrantLock();
    /** the last scan ended because the image recognition does not work on this phone */
    private static volatile boolean sFailed = false;
    /** the user cancelled the scan in the notification: until the next start it only goes on while charging */
    private static volatile boolean sCancelled = false;
    private static final AtomicBoolean sScanQueued = new AtomicBoolean(false);
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();
    /** not the thread of the scan: it has to show how far that one is */
    private static final ExecutorService sProgressWorker = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    /** what the scan is doing, or what it waits for */
    public enum State {
        COMPLETE, SCANNING, FAILED,
        /** the open app, or the job, is about to start */
        CONTINUES_SOON,
        WAITS_FOR_CHARGER, WAITS_FOR_COOLING,
        /** the battery settings of the phone do not let the app work in the background */
        BLOCKED
    }

    /** what decides about the {@link State} */
    enum Condition {
        SCANNING, FAILED, BLOCKED, TOO_HOT, CHARGING, ONLY_WHEN_CHARGING, CANCELLED, NEEDS_CHARGER
    }

    private AutoTagger() {
    }

    /** the image recognition needs android 7 and the local copy of the media database */
    public static boolean isSupported() {
        return isSupported(Build.VERSION.SDK_INT, AndroFotoFinderApp.getMediaContent2DbUpdateService() != null);
    }

    static boolean isSupported(int sdkInt, boolean hasMediaCopy) {
        return hasMediaCopy && (sdkInt >= Build.VERSION_CODES.N);
    }

    static boolean isEnabled(Context context) {
        return Global.autoTag && isSupported() && StorageAccess.isGranted(context);
    }

    /** The media copy is up to date. Not on the ui thread. */
    public static void onMediaCopyChanged(Context context) {
        SQLiteDatabase db = DatabaseHelper.getWritableDatabase(context);
        PlaceTagger.fill(context, db);
        if (!isEnabled(context)) return;

        AutoTagJobService.update(context);
        AutoTagDb.followMovedPhotos(db, System.currentTimeMillis() / 1000);
        // goes on while the app is closed
        if (AutoTagDb.countPending(db) > 0) AutoTagJobService.scheduleScan(context, 0);
    }

    /**
     * Recognizes the photos that are left, in the background and without waiting for the charger.
     * Call it while the app is visible: only then android lets the scan go on after the app is left.
     */
    public static void scanWhileOpen(final Context context) {
        if (!isEnabled(context) || !sScanQueued.compareAndSet(false, true)) return;
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    scanPending(context);
                } catch (RuntimeException ex) {
                    sFailed = true;
                    Log.e(MediaDBRepository.LOG_TAG, "auto tag: scan failed", ex);
                } finally {
                    sScanQueued.set(false);
                }
            }
        });
    }

    // only called if isSupported()
    @TargetApi(Build.VERSION_CODES.N)
    private static void scanPending(final Context context) {
        int pending = AutoTagDb.countPending(DatabaseHelper.getWritableDatabase(context));
        if ((pending == 0) || sScanLock.isLocked()) return;
        if (pending <= MAX_AT_ONCE) {
            scanInBackground(context, new AutoTagScanner.Control() {
                @Override
                public boolean mayContinue(int done, int total) {
                    return true;
                }
            });
            return;
        }
        if (sCancelled || isTooHot(context)
                || getConditions(context, pending).contains(Condition.NEEDS_CHARGER)) return;

        final LongTaskService.Task task = LongTaskService.begin(context, R.string.auto_tag_progress_title);
        try {
            scanInBackground(context, new AutoTagScanner.Control() {
                @Override
                public boolean mayContinue(int done, int total) {
                    task.setProgress(done, total);
                    if (task.isCancelled()) sCancelled = true;
                    return !sCancelled;
                }
            });
        } finally {
            task.end();
        }
    }

    /**
     * Recognizes photos on the calling thread, unless another scan is running.
     *
     * @return null if another scan is running
     */
    // only called if isSupported()
    @TargetApi(Build.VERSION_CODES.N)
    static AutoTagScanner.Result scanInBackground(final Context context, final AutoTagScanner.Control control) {
        if (!sScanLock.tryLock()) return null;
        try {
            return scan(context, new AutoTagScanner.Control() {
                private long mLastPhoto = SystemClock.elapsedRealtime();

                @Override
                public boolean mayContinue(int done, int total) {
                    long now = SystemClock.elapsedRealtime();
                    if (now - mLastPhoto > FROZEN_MILLIS) onFrozen(context, now - mLastPhoto);
                    mLastPhoto = now;
                    // the battery level changes slowly: no need to look at it for every photo
                    if ((done % CHECK_BATTERY_EVERY == 0)
                            && getConditions(context, total).contains(Condition.NEEDS_CHARGER)) return false;
                    return !isTooHot(context) && control.mayContinue(done, total);
                }
            });
        } finally {
            sScanLock.unlock();
        }
    }

    /** gets the result of {@link #loadProgress} on the ui thread */
    public interface ProgressListener {
        void onProgressLoaded(AutoTagDb.Progress progress, State state);
    }

    static State getState(int pending, Set<Condition> conditions) {
        if (pending == 0) return State.COMPLETE;
        if (conditions.contains(Condition.SCANNING)) return State.SCANNING;
        if (conditions.contains(Condition.FAILED)) return State.FAILED;
        if (conditions.contains(Condition.BLOCKED)) return State.BLOCKED;
        if (conditions.contains(Condition.TOO_HOT)) return State.WAITS_FOR_COOLING;
        return conditions.contains(Condition.NEEDS_CHARGER) ? State.WAITS_FOR_CHARGER : State.CONTINUES_SOON;
    }

    /** true if a scan of that many photos has to wait for the charger */
    static boolean needsCharger(int photos, int batteryPercent, Set<Condition> conditions) {
        if (conditions.contains(Condition.CHARGING)) return false;
        if (conditions.contains(Condition.ONLY_WHEN_CHARGING)) return true;
        if (photos <= MAX_AT_ONCE) return false;
        return (batteryPercent < MIN_BATTERY_PERCENT) || conditions.contains(Condition.CANCELLED);
    }

    // see loadProgress
    @TargetApi(Build.VERSION_CODES.N)
    private static Set<Condition> getConditions(Context context, int photos) {
        Set<Condition> conditions = EnumSet.noneOf(Condition.class);
        BatteryManager battery = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (sScanLock.isLocked()) conditions.add(Condition.SCANNING);
        if (sFailed) conditions.add(Condition.FAILED);
        if (isBlocked(context)) conditions.add(Condition.BLOCKED);
        if (isTooHot(context)) conditions.add(Condition.TOO_HOT);
        if (battery.isCharging()) conditions.add(Condition.CHARGING);
        if (Global.autoTagOnlyCharging) conditions.add(Condition.ONLY_WHEN_CHARGING);
        if (sCancelled) conditions.add(Condition.CANCELLED);
        int percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if (needsCharger(photos, percent, conditions)) conditions.add(Condition.NEEDS_CHARGER);
        return conditions;
    }

    // the image recognition, and so this class, is only used from android 7 on, see isSupported()
    @TargetApi(Build.VERSION_CODES.N)
    public static void loadProgress(final Context appContext, final ProgressListener listener) {
        sProgressWorker.execute(new Runnable() {
            @Override
            public void run() {
                final AutoTagDb.Progress progress =
                        AutoTagDb.getProgress(DatabaseHelper.getWritableDatabase(appContext));
                final State state = getState(progress.pending, getConditions(appContext, progress.pending));
                sUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onProgressLoaded(progress, state);
                    }
                });
            }
        });
    }

    private static AutoTagScanner.Result scan(Context context, AutoTagScanner.Control control) {
        SQLiteDatabase db = DatabaseHelper.getWritableDatabase(context);
        AutoTagDb.followMovedPhotos(db, System.currentTimeMillis() / 1000);
        if (AutoTagDb.countPending(db) == 0) return AutoTagScanner.Result.COMPLETE;
        long start = System.currentTimeMillis();
        try (TinyClipLabeler labeler = new TinyClipLabeler(context)) {
            AutoTagScanner.Result result = AutoTagScanner.scan(db, labeler, control);
            sFailed = (result == AutoTagScanner.Result.FAILED);
            Log.i(MediaDBRepository.LOG_TAG, "auto tag: " + result + " after "
                    + (System.currentTimeMillis() - start) + " ms, " + AutoTagDb.countPending(db) + " left");
            return result;
        }
    }

    /**
     * Android tells when the user restricted the app. Battery managers of phone makers do not, but
     * they were noticed when they stopped a scan.
     */
    private static boolean isBlocked(Context context) {
        if (getPrefs(context).getBoolean(PREF_WAS_FROZEN, false)) return true;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        ActivityManager activities = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        return (activities != null) && activities.isBackgroundRestricted();
    }

    /** Tells that the phone froze the app during a scan, although the scan keeps the phone awake. */
    private static void onFrozen(Context context, long millis) {
        Log.w(MediaDBRepository.LOG_TAG, "auto tag: the phone stopped the app for " + (millis / 1000) + " s");
        getPrefs(context).edit().putBoolean(PREF_WAS_FROZEN, true).apply();
    }

    /** The user is going to change the battery settings: look again whether they stop the app. */
    public static void forgetFrozen(Context context) {
        getPrefs(context).edit().remove(PREF_WAS_FROZEN).apply();
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences("autoTag", Context.MODE_PRIVATE);
    }

    private static boolean isTooHot(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return (power != null) && (power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE);
    }
}
