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

package com.simplytools.simplyphotos.queries;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.simplytools.simplyphotos.android.util.PhotoChangeNotifyer;
import com.simplytools.simplyphotos.android.util.StorageAccess;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Self-healing gallery: photos and videos that another app deleted keep their row in the local
 * media copy and would show as placeholder squares. When a cell fails to load and its file is
 * gone, the row is removed from the local copy (MediaStore is left alone) and the gallery is
 * told to requery.
 *
 * <p>Removals are collected for {@link #BATCH_DELAY_MS}, so scrolling over many dead entries
 * costs one delete and one requery.</p>
 */
public final class MissingMediaCleaner {
    private static final String LOG_TAG = MediaDBRepository.LOG_TAG;
    private static final long BATCH_DELAY_MS = 500;

    private static final ScheduledExecutorService sWorker = Executors.newSingleThreadScheduledExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    /** ids waiting for the next {@link #flush()}; guarded by itself */
    private static final Set<Long> sPending = new HashSet<>();
    private static boolean sFlushScheduled = false;
    private static WeakReference<PhotoChangeNotifyer.PhotoChangedListener> sListener = new WeakReference<>(null);

    private MissingMediaCleaner() {
    }

    /**
     * Called from a background thread when the media at path could not be loaded. If the file
     * is gone its row is removed shortly after, and listener is notified on the ui thread.
     */
    public static void onLoadFailed(Context context, long id, String path,
                                    PhotoChangeNotifyer.PhotoChangedListener listener) {
        // The local copy outlives a permission the user revoked in the system settings. Without
        // file access every file looks missing, and the whole copy would be wiped.
        if (!StorageAccess.isGranted(context)) return;
        if (!reportIfMissing(id, path)) return;

        boolean schedule;
        synchronized (sPending) {
            sListener = new WeakReference<>(listener);
            schedule = !sFlushScheduled;
            sFlushScheduled = true;
        }
        if (schedule) {
            sWorker.schedule(new Runnable() {
                @Override
                public void run() {
                    flushAndNotify();
                }
            }, BATCH_DELAY_MS, TimeUnit.MILLISECONDS);
        }
    }

    /** @return true if path names a file that is not on disk any more; it is queued for removal */
    static boolean reportIfMissing(long id, String path) {
        if (!MediaDBRepository.Impl.isMissingFile(path)) return false;
        synchronized (sPending) {
            sPending.add(id);
        }
        return true;
    }

    /** Removes all queued rows from the local copy. @return number of removed rows */
    static int flush() {
        List<Long> ids;
        synchronized (sPending) {
            ids = new ArrayList<>(sPending);
            sPending.clear();
            sFlushScheduled = false;
        }
        if (ids.isEmpty()) return 0;

        int removed = FotoSql.deleteMediaFromLocalCopy("missing file", ids);
        Log.i(LOG_TAG, "MissingMediaCleaner: removed " + removed + " of " + ids.size()
                + " entries whose file was deleted by another app");
        return removed;
    }

    private static void flushAndNotify() {
        final PhotoChangeNotifyer.PhotoChangedListener listener;
        synchronized (sPending) {
            listener = sListener.get();
        }
        if ((flush() > 0) && (listener != null)) {
            sUiHandler.post(new Runnable() {
                @Override
                public void run() {
                    listener.onNotifyPhotoChanged();
                }
            });
        }
    }
}
