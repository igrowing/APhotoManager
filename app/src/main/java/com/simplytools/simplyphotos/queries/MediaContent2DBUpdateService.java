/*
 * Copyright (c) 2019-2020 by k3b.
 *
 * This file is part of AndroFotoFinder / #APhotoManager.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>
 */
package com.simplytools.simplyphotos.queries;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import com.simplytools.simplyphotos.android.util.PhotoChangeNotifyer;
import com.simplytools.simplyphotos.android.util.StorageAccess;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.autotag.AutoTagger;
import com.simplytools.simplyphotos.autotag.PlaceTagger;
import com.simplytools.simplyphotos.lib.io.IProgessListener;

import java.lang.ref.WeakReference;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * #155: takes care that changes from
 * {@link MediaContentproviderRepository} are transfered to {@link MediaDBRepository}.
 *
 * <p>Sync and rebuild run on one background thread, one at a time, so the user never has to
 * reload the media database by hand.</p>
 */
public class MediaContent2DBUpdateService {
    public static MediaContent2DBUpdateService instance = null;

    /** rebuild (which may also run on the ui thread at startup) and sync never overlap */
    private static final Object COPY_LOCK = new Object();
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();
    /** reading EXIF of a large copy takes minutes: it must not hold up syncs */
    private static final ExecutorService sGpsWorker = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    private final Context context;
    private final SQLiteDatabase writableDatabase;
    /** a sync is waiting to start: more requests until then need no second run */
    private final AtomicBoolean mSyncQueued = new AtomicBoolean(false);
    /** how often a running gps fill refreshes the gallery */
    private static final long GPS_FILL_REFRESH_MILLIS = 5000;
    /** rebuilds that are waiting or running */
    private final AtomicInteger mRebuilds = new AtomicInteger();
    private final AtomicBoolean mGpsFillQueued = new AtomicBoolean(false);
    private volatile WeakReference<PhotoChangeNotifyer.PhotoChangedListener> mSyncListener =
            new WeakReference<>(null);

    public MediaContent2DBUpdateService(Context context, SQLiteDatabase writableDatabase) {
        this.context = context.getApplicationContext();
        this.writableDatabase = writableDatabase;
    }

    public void clearMediaCopy() {
        DatabaseHelper.version2Upgrade_RecreateMediDbCopy(writableDatabase);
    }

    /** Rebuilds the copy on the calling thread. Shows how long it took. */
    public void rebuild(Context context, IProgessListener progessListener) {
        final String text = rebuildCopy(context, progessListener);
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }

    /** Rebuilds the copy in the background, then shows how long it took and runs onDone on the ui thread. */
    public void rebuildInBackground(final Runnable onDone) {
        mRebuilds.incrementAndGet();
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                final String text;
                try {
                    text = rebuildCopy(context, null);
                } catch (RuntimeException ex) {
                    mRebuilds.decrementAndGet();
                    throw ex;
                }
                sUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        mRebuilds.decrementAndGet();
                        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
                        // a gallery that resumed while the rebuild ran shows a half filled copy
                        PhotoChangeNotifyer.PhotoChangedListener gallery = mSyncListener.get();
                        if (gallery != null) gallery.onNotifyPhotoChanged();
                        if (onDone != null) onDone.run();
                    }
                });
                AutoTagger.scanWhileOpen(context);
                fillGpsInBackground("rebuild");
            }
        });
    }

    /**
     * @return true until a background rebuild is done. Do not query the media on the ui thread
     * meanwhile: it waits for the rebuild.
     */
    public boolean isRebuilding() {
        return mRebuilds.get() > 0;
    }

    /** Runs onDone on the ui thread when the rebuilds that were requested before are done. */
    public void whenRebuilt(final Runnable onDone) {
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                sUiHandler.post(onDone);
            }
        });
    }

    /**
     * Brings the copy in line with MediaStore in the background: new, changed and deleted media.
     * Requests that arrive while one is waiting are merged into it.
     *
     * @param listener told on the ui thread when something changed. null keeps the last one.
     */
    public void syncInBackground(final String why, PhotoChangeNotifyer.PhotoChangedListener listener) {
        if (listener != null) mSyncListener = new WeakReference<>(listener);
        if (!mSyncQueued.compareAndSet(false, true)) return;

        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                mSyncQueued.set(false);
                MediaDBRepository.SyncResult result;
                synchronized (COPY_LOCK) {
                    result = MediaDBRepository.Impl.syncMediaCopy(context, writableDatabase);
                }
                // before the positions: reading them takes minutes when the copy is new
                AutoTagger.scanWhileOpen(context);
                fillGpsInBackground(why);
                if ((result == null) || !result.hasChanges()) return;

                Log.i(MediaDBRepository.LOG_TAG, "media db sync (" + why + "): " + result);
                notifyGallery();
            }
        });
    }

    /** Same as {@link #syncInBackground}, on the calling thread: for a job while the app is closed. */
    public void sync(String why) {
        if (!StorageAccess.isGranted(context)) return;
        MediaDBRepository.SyncResult result;
        synchronized (COPY_LOCK) {
            result = MediaDBRepository.Impl.syncMediaCopy(context, writableDatabase);
        }
        MediaCopyGpsFiller.fill(writableDatabase, COPY_LOCK, null);
        PlaceTagger.fill(context, writableDatabase);
        Log.i(MediaDBRepository.LOG_TAG, "media db sync (" + why + "): " + result);
    }

    /**
     * MediaStore gives no positions on android 10+: reads them from the EXIF of photos that have
     * none yet. Requests that arrive while one is waiting are merged into it.
     */
    private void fillGpsInBackground(final String why) {
        if (!StorageAccess.isGranted(context)) return;
        if (!mGpsFillQueued.compareAndSet(false, true)) return;

        sGpsWorker.execute(new Runnable() {
            @Override
            public void run() {
                mGpsFillQueued.set(false);
                final long[] lastRefresh = {SystemClock.uptimeMillis()};
                final boolean[] unshown = {false};
                final int found = MediaCopyGpsFiller.fill(writableDatabase, COPY_LOCK, new Runnable() {
                    @Override
                    public void run() {
                        // the first read of a large copy takes minutes: show what is there so far
                        unshown[0] = true;
                        long now = SystemClock.uptimeMillis();
                        if (now - lastRefresh[0] < GPS_FILL_REFRESH_MILLIS) return;
                        lastRefresh[0] = now;
                        unshown[0] = false;
                        MediaDBRepository.markChanged("gps fill");
                        notifyGallery();
                    }
                });
                if (found > 0) {
                    Log.i(MediaDBRepository.LOG_TAG, "gps fill (" + why + "): " + found + " photos got a position");
                    if (unshown[0]) {
                        MediaDBRepository.markChanged("gps fill");
                        notifyGallery();
                    }
                }
                AutoTagger.onMediaCopyChanged(context);
            }
        });
    }

    private void notifyGallery() {
        final PhotoChangeNotifyer.PhotoChangedListener changed = mSyncListener.get();
        if (changed != null) {
            sUiHandler.post(new Runnable() {
                @Override
                public void run() {
                    changed.onNotifyPhotoChanged();
                }
            });
        }
    }

    private String rebuildCopy(Context context, IProgessListener progessListener) {
        long start = new Date().getTime();
        synchronized (COPY_LOCK) {
            clearMediaCopy();
            MediaDBRepository.Impl.updateMedaiCopy(context, writableDatabase, null, progessListener);
        }
        MediaDBRepository.markChanged("rebuild");
        start = (new Date().getTime() - start) / 1000;
        final String text = context.getString(R.string.load_db_done, start);
        if (progessListener != null) progessListener.onProgress(0, 0, text);
        return text;
    }
}
