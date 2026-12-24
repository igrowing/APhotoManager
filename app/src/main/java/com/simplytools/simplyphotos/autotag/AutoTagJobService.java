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
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.queries.MediaContent2DBUpdateService;
import com.simplytools.simplyphotos.queries.MediaDBRepository;

/**
 * Recognizes photos when the app is closed. Android stops a job
 * after some minutes: then the next job continues where this one was.
 */
@TargetApi(Build.VERSION_CODES.M)
public class AutoTagJobService extends JobService {
    /** there is known work */
    static final int JOB_SCAN = 7301;
    /** looks for photos that came while the app was closed */
    static final int JOB_LOOK_FOR_NEW = 7302;

    private static final long LOOK_FOR_NEW_MILLIS = 6L * 60 * 60 * 1000;
    private static final long CONTINUE_AFTER_MILLIS = 60L * 1000;
    private static final long CONTINUE_LATER_MILLIS = 15L * 60 * 1000;

    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();

    /** the running jobs by their id: true when android wants the job to stop */
    private final Map<Integer, AtomicBoolean> mStopped = new ConcurrentHashMap<>();

    /** Starts or cancels the regular job after the setting may have changed. */
    public static void update(Context context) {
        if (!AutoTagger.isSupported()) return;
        JobScheduler scheduler = getScheduler(context);
        if (!AutoTagger.isEnabled(context)) {
            scheduler.cancel(JOB_SCAN);
            scheduler.cancel(JOB_LOOK_FOR_NEW);
            return;
        }
        if (!isScheduled(scheduler, JOB_LOOK_FOR_NEW)) {
            schedule(scheduler, newJob(context, JOB_LOOK_FOR_NEW).setPeriodic(LOOK_FOR_NEW_MILLIS));
        }
        // waits for something else than the setting says now
        if ((findJob(scheduler, JOB_SCAN) != null) && !isScheduled(scheduler, JOB_SCAN)) continueScan(context, 0);
    }

    static void scheduleScan(Context context, long delayMillis) {
        JobScheduler scheduler = getScheduler(context);
        // scheduling again would stop the job if it is running
        if (!isScheduled(scheduler, JOB_SCAN)) continueScan(context, delayMillis);
    }

    /** replaces the scan job, that may be about to end */
    private static void continueScan(Context context, long delayMillis) {
        schedule(getScheduler(context), newJob(context, JOB_SCAN).setMinimumLatency(delayMillis));
    }

    private static JobInfo.Builder newJob(Context context, int id) {
        JobInfo.Builder job = new JobInfo.Builder(id, new ComponentName(context, AutoTagJobService.class))
                .setRequiresCharging(Global.autoTagOnlyCharging)
                .setPersisted(true);
        // older versions of android: AutoTagger looks at the battery
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) job.setRequiresBatteryNotLow(true);
        return job;
    }

    private static void schedule(JobScheduler scheduler, JobInfo.Builder job) {
        if (scheduler.schedule(job.build()) != JobScheduler.RESULT_SUCCESS) {
            Log.w(MediaDBRepository.LOG_TAG, "auto tag: android refused the job");
        }
    }

    /** true if the job is there and waits for what the setting says: older versions waited for the charger */
    private static boolean isScheduled(JobScheduler scheduler, int id) {
        JobInfo job = findJob(scheduler, id);
        return (job != null) && (job.isRequireCharging() == Global.autoTagOnlyCharging);
    }

    private static JobInfo findJob(JobScheduler scheduler, int id) {
        for (JobInfo job : scheduler.getAllPendingJobs()) {
            if (job.getId() == id) return job;
        }
        return null;
    }

    private static JobScheduler getScheduler(Context context) {
        return (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        if (!AutoTagger.isEnabled(this)) return false;
        final AtomicBoolean stopped = new AtomicBoolean();
        mStopped.put(params.getJobId(), stopped);
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                long continueAfter = -1;
                try {
                    continueAfter = work(params.getJobId(), stopped);
                } catch (RuntimeException ex) {
                    Log.e(MediaDBRepository.LOG_TAG, "auto tag: job failed", ex);
                }
                // after onStopJob android ignores the end of the job and has the next one already
                if (stopped.get()) return;
                jobFinished(params, false);
                if (continueAfter >= 0) continueScan(getApplicationContext(), continueAfter);
            }
        });
        return true;
    }

    /** @return milliseconds until the next job has to continue, or -1 when nothing is left to do */
    private long work(int jobId, final AtomicBoolean stopped) {
        MediaContent2DBUpdateService copy = AndroFotoFinderApp.getMediaContent2DbUpdateService();
        if ((jobId == JOB_LOOK_FOR_NEW) && (copy != null)) copy.sync("auto tag job");

        AutoTagScanner.Result result = AutoTagger.scanInBackground(getApplicationContext(),
                new AutoTagScanner.Control() {
                    @Override
                    public boolean mayContinue(int done, int total) {
                        return !stopped.get();
                    }
                });
        // null: the open app is scanning. Look later whether it got to the end
        return ((result == null) || (result == AutoTagScanner.Result.STOPPED)) ? CONTINUE_LATER_MILLIS : -1;
    }

    /** the time of the job is over, or the phone was unplugged */
    @Override
    public boolean onStopJob(JobParameters params) {
        AtomicBoolean stopped = mStopped.remove(params.getJobId());
        if (stopped != null) stopped.set(true);
        if (params.getJobId() == JOB_SCAN) {
            continueScan(getApplicationContext(), CONTINUE_AFTER_MILLIS);
        } else {
            scheduleScan(getApplicationContext(), CONTINUE_AFTER_MILLIS);
        }
        return false;
    }
}
