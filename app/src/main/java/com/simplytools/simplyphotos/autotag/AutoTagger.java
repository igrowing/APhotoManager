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

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.android.util.LongTaskService;
import com.simplytools.simplyphotos.android.util.StorageAccess;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.MediaDBRepository;

/**
 * Decides when photos are recognized: a few new ones at once, many in a job while the phone is
 * charging ({@link AutoTagJobService}), or all of them now when the user asks for it.
 */
public final class AutoTagger {
    /** up to that many new photos are recognized while the app is open */
    static final int MAX_AT_ONCE = 50;

    /** one scan at a time */
    private static final ReentrantLock sScanLock = new ReentrantLock();
    /** the user started a scan: a scan in the background makes room for it */
    private static volatile boolean sUserScan = false;
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();
    /** not the thread of the scan: it has to show how far that one is */
    private static final ExecutorService sProgressWorker = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    private AutoTagger() {
    }

    /** the image recognition needs android 6 and the local copy of the media database */
    public static boolean isSupported() {
        return isSupported(Build.VERSION.SDK_INT, AndroFotoFinderApp.getMediaContent2DbUpdateService() != null);
    }

    static boolean isSupported(int sdkInt, boolean hasMediaCopy) {
        return hasMediaCopy && (sdkInt >= Build.VERSION_CODES.M);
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
        int pending = AutoTagDb.countPending(db);
        if (pending == 0) return;
        if (pending > MAX_AT_ONCE) {
            AutoTagJobService.scheduleScan(context, 0);
            return;
        }
        scanInBackground(context, new AutoTagScanner.Control() {
            @Override
            public boolean mayContinue(int done, int total) {
                return true;
            }
        });
    }

    /**
     * Recognizes photos on the calling thread, unless another scan is running.
     *
     * @return null if another scan is running
     */
    static AutoTagScanner.Result scanInBackground(final Context context, final AutoTagScanner.Control control) {
        if (sUserScan || !sScanLock.tryLock()) return null;
        try {
            return scan(context, new AutoTagScanner.Control() {
                @Override
                public boolean mayContinue(int done, int total) {
                    return !sUserScan && !isTooHot(context) && control.mayContinue(done, total);
                }
            });
        } finally {
            sScanLock.unlock();
        }
    }

    /** "Scan now": goes on while the app is closed, with a notification that shows how far it is. */
    public static void scanNow(final Context appContext) {
        if (sUserScan) return;
        sUserScan = true;
        final LongTaskService.Task task = LongTaskService.begin(appContext, R.string.auto_tag_progress_title);
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                AutoTagScanner.Result result = AutoTagScanner.Result.FAILED;
                // waits until a scan in the background has made room
                sScanLock.lock();
                try {
                    result = scan(appContext, new AutoTagScanner.Control() {
                        @Override
                        public boolean mayContinue(int done, int total) {
                            task.setProgress(done, total);
                            return !task.isCancelled();
                        }
                    });
                } catch (RuntimeException ex) {
                    Log.e(MediaDBRepository.LOG_TAG, "auto tag: scan failed", ex);
                } finally {
                    sScanLock.unlock();
                    sUserScan = false;
                    task.end();
                }
                showResult(appContext, result);
            }
        });
    }

    /** gets the result of {@link #loadProgress} on the ui thread */
    public interface ProgressListener {
        void onProgressLoaded(AutoTagDb.Progress progress);
    }

    public static void loadProgress(final Context appContext, final ProgressListener listener) {
        sProgressWorker.execute(new Runnable() {
            @Override
            public void run() {
                final AutoTagDb.Progress progress =
                        AutoTagDb.getProgress(DatabaseHelper.getWritableDatabase(appContext));
                sUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onProgressLoaded(progress);
                    }
                });
            }
        });
    }

    private static void showResult(final Context context, final AutoTagScanner.Result result) {
        sUiHandler.post(new Runnable() {
            @Override
            public void run() {
                int text = R.string.auto_tag_stopped;
                if (result == AutoTagScanner.Result.COMPLETE) text = R.string.auto_tag_complete;
                if (result == AutoTagScanner.Result.FAILED) text = R.string.auto_tag_failed;
                Toast.makeText(context, text, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static AutoTagScanner.Result scan(Context context, AutoTagScanner.Control control) {
        SQLiteDatabase db = DatabaseHelper.getWritableDatabase(context);
        AutoTagDb.followMovedPhotos(db, System.currentTimeMillis() / 1000);
        if (AutoTagDb.countPending(db) == 0) return AutoTagScanner.Result.COMPLETE;
        long start = System.currentTimeMillis();
        try (MlKitLabeler labeler = new MlKitLabeler(context)) {
            AutoTagScanner.Result result = AutoTagScanner.scan(db, labeler, control);
            Log.i(MediaDBRepository.LOG_TAG, "auto tag: " + result + " after "
                    + (System.currentTimeMillis() - start) + " ms, " + AutoTagDb.countPending(db) + " left");
            return result;
        }
    }

    private static boolean isTooHot(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return (power != null) && (power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE);
    }
}
