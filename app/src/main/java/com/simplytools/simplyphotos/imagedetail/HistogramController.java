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

package com.simplytools.simplyphotos.imagedetail;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Log;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.media.Histogram;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesUtil;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows the histogram of the current photo over the image detail view while the user has
 * turned it on in the menu. The choice is remembered; it starts turned off. Videos get none.
 * Checkboxes on the histogram switch single channels off; all start on and are remembered too.
 */
class HistogramController {
    private static final String PREFS_NAME = "image_detail";
    private static final String PREF_SHOW_HISTOGRAM = "showHistogram";
    /** 256 bins need no more pixels than this, and a small decode is fast */
    private static final int DECODE_SIZE = 256;
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();

    private final View mOverlay;
    private final HistogramView mHistogramView;
    private final SharedPreferences mPrefs;
    private boolean mEnabled;
    private String mCurrentPath = null;
    /** path whose histogram is shown; null while none or while it is computed */
    private String mShownPath = null;
    /** set on the ui thread; a result for another path arrived too late and is dropped */
    private String mRequestedPath = null;

    HistogramController(Activity activity) {
        mOverlay = activity.findViewById(R.id.histogram_overlay);
        mHistogramView = (HistogramView) activity.findViewById(R.id.histogram);
        mPrefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        mEnabled = mPrefs.getBoolean(PREF_SHOW_HISTOGRAM, false);

        bindChannel(activity, R.id.histogram_red, HistogramView.Channel.RED);
        bindChannel(activity, R.id.histogram_green, HistogramView.Channel.GREEN);
        bindChannel(activity, R.id.histogram_blue, HistogramView.Channel.BLUE);
        bindChannel(activity, R.id.histogram_luminance, HistogramView.Channel.LUMINANCE);
    }

    private void bindChannel(Activity activity, int checkBoxId, final HistogramView.Channel channel) {
        CheckBox checkBox = (CheckBox) activity.findViewById(checkBoxId);
        if ((checkBox == null) || (mHistogramView == null)) return;

        final String prefKey = "showHistogram_" + channel.name();
        boolean visible = mPrefs.getBoolean(prefKey, true);
        checkBox.setChecked(visible);
        mHistogramView.setChannelVisible(channel, visible);
        checkBox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean isChecked) {
                mHistogramView.setChannelVisible(channel, isChecked);
                mPrefs.edit().putBoolean(prefKey, isChecked).apply();
            }
        });
    }

    boolean isEnabled() {
        return mEnabled;
    }

    void setEnabled(boolean enabled) {
        mEnabled = enabled;
        mPrefs.edit().putBoolean(PREF_SHOW_HISTOGRAM, enabled).apply();
        update();
    }

    /** @param path of the photo now shown, null if none */
    void onPhotoChanged(String path) {
        mCurrentPath = path;
        update();
    }

    private void update() {
        if ((mOverlay == null) || (mHistogramView == null)) return;

        final String path = mCurrentPath;
        final boolean show = mEnabled && (path != null) && !PhotoPropertiesUtil.isVideo(path);
        mOverlay.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show || path.equals(mShownPath) || path.equals(mRequestedPath)) return;

        mShownPath = null;
        mRequestedPath = path;
        mHistogramView.setHistogram(null);
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                final Histogram histogram = compute(path);
                mOverlay.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!path.equals(mRequestedPath)) return;
                        mRequestedPath = null;
                        mShownPath = path;
                        mHistogramView.setHistogram(histogram);
                    }
                });
            }
        });
    }

    /** @return null if the photo cannot be decoded */
    private static Histogram compute(String path) {
        Bitmap bitmap = HugeImageLoader.loadImage(new File(path), DECODE_SIZE, DECODE_SIZE);
        if (bitmap == null) {
            Log.w(Global.LOG_CONTEXT, "HistogramController: cannot decode " + path);
            return null;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        bitmap.recycle();
        return Histogram.fromArgbPixels(pixels);
    }
}
