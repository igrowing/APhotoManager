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
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.util.Log;

import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import com.simplytools.simplyphotos.FotoGalleryActivity;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;

/**
 * Keeps the app alive while the user waits for a long task (move, copy, delete, backup, scan), also
 * when the screen is off or another app is used. Shows the progress and a cancel button in a
 * notification. The service does not run the task itself: {@link #begin} before, {@link Task#end} after it.
 */
public class LongTaskService extends Service {
    private static final String CHANNEL_ID = "long_task";
    private static final int NOTIFICATION_ID = 7300;
    private static final String ACTION_CANCEL = "cancel";
    private static final String PREF_ASKED = "askedForNotifications";
    private static final int REQUEST_NOTIFICATIONS = 7300;
    private static final long REFRESH_MILLIS = 1000;
    /** a task that hangs must not drain the battery forever */
    private static final long MAX_WAKE_MILLIS = 6L * 60 * 60 * 1000;

    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());
    /** the running tasks, the newest last. Guarded by itself. */
    private static final List<Task> sTasks = new ArrayList<>();
    /** only used on the ui thread */
    private static LongTaskService sInstance = null;

    private PowerManager.WakeLock mWakeLock;
    private int mLastStartId;

    /** a running task. All methods may be called from any thread. */
    public static final class Task {
        private final int titleId;
        private volatile boolean cancelled = false;
        private volatile int done = 0;
        private volatile int total = 0;
        private long lastRefresh = 0;

        private Task(int titleId) {
            this.titleId = titleId;
        }

        /** true after the user pressed cancel in the notification */
        public boolean isCancelled() {
            return cancelled;
        }

        public void setProgress(int done, int total) {
            this.done = done;
            this.total = total;
            long now = SystemClock.uptimeMillis();
            synchronized (this) {
                if (now - lastRefresh < REFRESH_MILLIS) return;
                lastRefresh = now;
            }
            refresh();
        }

        public void end() {
            synchronized (sTasks) {
                sTasks.remove(this);
            }
            refresh();
        }
    }

    /** Call it while the app is visible: android does not allow the start from the background. */
    public static Task begin(Context context, int titleId) {
        Context appContext = context.getApplicationContext();
        Task task = new Task(titleId);
        synchronized (sTasks) {
            sTasks.add(task);
        }
        try {
            ContextCompat.startForegroundService(appContext, new Intent(appContext, LongTaskService.class));
        } catch (IllegalStateException | SecurityException ex) {
            // the task still runs, only without protection
            Log.w(Global.LOG_CONTEXT, "LongTaskService: not allowed to start", ex);
        }
        return task;
    }

    /** Asks once for the permission to show the progress. The tasks also work without it. */
    public static void askForNotifications(Activity activity) {
        if ((activity == null) || (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)) return;
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity.getApplicationContext());
        if (prefs.getBoolean(PREF_ASKED, false)) return;
        prefs.edit().putBoolean(PREF_ASKED, true).apply();
        activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
    }

    private static Task getNewestTask() {
        synchronized (sTasks) {
            return sTasks.isEmpty() ? null : sTasks.get(sTasks.size() - 1);
        }
    }

    private static void refresh() {
        sUiHandler.post(new Runnable() {
            @Override
            public void run() {
                // null: not started yet. onStartCommand will see the current state
                if (sInstance != null) sInstance.showNewestTask();
            }
        });
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if ((intent != null) && ACTION_CANCEL.equals(intent.getAction())) {
            Task task = getNewestTask();
            if (task != null) task.cancelled = true;
        }
        sInstance = this;
        mLastStartId = startId;
        // android requires this after every start, even when the task has ended meanwhile
        int type = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC : 0;
        ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(getNewestTask()), type);
        if (mWakeLock == null) {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            mWakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SimplyPhotos:LongTask");
            mWakeLock.setReferenceCounted(false);
        }
        mWakeLock.acquire(MAX_WAKE_MILLIS);
        showNewestTask();
        return START_NOT_STICKY;
    }

    private void showNewestTask() {
        Task task = getNewestTask();
        if (task == null) {
            sInstance = null;
            // not if another task has started meanwhile
            stopSelf(mLastStartId);
            return;
        }
        NotificationManagerCompat notifications = NotificationManagerCompat.from(this);
        if (!notifications.areNotificationsEnabled()) return;
        try {
            notifications.notify(NOTIFICATION_ID, createNotification(task));
        } catch (SecurityException ex) {
            Log.w(Global.LOG_CONTEXT, "LongTaskService: no permission for notifications", ex);
        }
    }

    private Notification createNotification(Task task) {
        NotificationManagerCompat.from(this).createNotificationChannel(
                new NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                        .setName(getString(R.string.long_task_channel))
                        .build());
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, FotoGalleryActivity.class).setAction(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder result = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(getString((task == null) ? R.string.app_name : task.titleId))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        if (task != null) {
            PendingIntent cancel = PendingIntent.getService(this, 0,
                    new Intent(this, LongTaskService.class).setAction(ACTION_CANCEL),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            result.addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(android.R.string.cancel), cancel);
            result.setProgress(task.total, task.done, task.total == 0);
            if (task.total > 0) result.setContentText(task.done + " / " + task.total);
        }
        return result.build();
    }

    @Override
    public void onDestroy() {
        if (sInstance == this) sInstance = null;
        if ((mWakeLock != null) && mWakeLock.isHeld()) mWakeLock.release();
        super.onDestroy();
    }
}
