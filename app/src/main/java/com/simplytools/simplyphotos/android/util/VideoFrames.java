/*
 * Copyright (c) 2026 by SimplyTools
 *
 * This file is part of SimplyPhoto.
 *
 * SimplyPhoto is free software: you can redistribute it and/or modify it under the terms of
 * the GNU General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version.
 */
package com.simplytools.simplyphotos.android.util;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.util.Log;

import com.simplytools.simplyphotos.Global;

import java.io.IOException;

/** Poster frames of video files, for gallery cells and the viewer. */
public class VideoFrames {
    private static final String LOG_TAG = Global.LOG_CONTEXT + "-VideoFrames";

    private VideoFrames() {
    }

    /**
     * Decodes a frame of the video, scaled so that its longer side is at most maxSize.
     * Blocking: call it from a background thread.
     *
     * @return the frame or null if the file can not be decoded
     */
    public static Bitmap loadFrame(String path, int maxSize) {
        if (path == null) throw new IllegalArgumentException("path must not be null");
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(path);
            Bitmap frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) return null;
            int longer = Math.max(frame.getWidth(), frame.getHeight());
            if (longer <= maxSize) return frame;
            float scale = maxSize / (float) longer;
            return Bitmap.createScaledBitmap(frame, Math.max(1, Math.round(frame.getWidth() * scale)),
                    Math.max(1, Math.round(frame.getHeight() * scale)), true);
        } catch (RuntimeException ex) {
            Log.w(LOG_TAG, "can not read a frame of " + path, ex);
            return null;
        } finally {
            try {
                retriever.release();
            } catch (IOException | RuntimeException ex) {
                Log.w(LOG_TAG, "can not release the retriever for " + path, ex);
            }
        }
    }
}
