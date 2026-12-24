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

import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.IOException;
import java.util.List;

import com.simplytools.simplyphotos.queries.MediaDBRepository;

/**
 * Runs the image recognition over all photos that were not recognized since they last changed.
 * Every photo is saved at once, so the scan may be stopped or killed at any time and continues
 * where it was.
 */
final class AutoTagScanner {
    private static final int CHUNK_SIZE = 50;

    /** that many failures in a row are not the photos' fault: the recognition itself does not work */
    static final int MAX_FAILURES_IN_A_ROW = 5;

    /** recognizes what is in a photo */
    interface Labeler {
        /**
         * @return names of the things in the photo, empty when nothing was recognized
         * @throws IOException if the photo can not be read
         */
        List<String> label(String path) throws IOException;
    }

    /** decides after each photo whether the scan goes on */
    interface Control {
        /** @param done photos handled by this scan. total: photos this scan has to handle */
        boolean mayContinue(int done, int total);
    }

    enum Result {
        COMPLETE,
        /** {@link Control} stopped the scan: there is more to do */
        STOPPED,
        /** the image recognition does not work */
        FAILED
    }

    private AutoTagScanner() {
    }

    static Result scan(SQLiteDatabase db, Labeler labeler, Control control) {
        final int total = AutoTagDb.countPending(db);
        int done = 0;
        int unreadable = 0;
        int failuresInARow = 0;
        long beforeId = Long.MAX_VALUE;
        List<AutoTagDb.Photo> photos;
        while (!(photos = AutoTagDb.nextPhotos(db, beforeId, CHUNK_SIZE)).isEmpty()) {
            for (AutoTagDb.Photo photo : photos) {
                if (!control.mayContinue(done, total)) return Result.STOPPED;
                beforeId = photo.id;
                AutoTagDb.startAttempt(db, photo);
                try {
                    if (photo.path == null) throw new IOException("photo without path: " + photo.id);
                    AutoTagDb.saveLabels(db, photo, labeler.label(photo.path));
                    failuresInARow = 0;
                } catch (IOException ex) {
                    unreadable++;
                    if (unreadable == 1) Log.w(MediaDBRepository.LOG_TAG, "auto tag: can not read " + photo.path, ex);
                } catch (RuntimeException ex) {
                    failuresInARow++;
                    Log.w(MediaDBRepository.LOG_TAG, "auto tag: recognition failed for " + photo.path, ex);
                    if (failuresInARow >= MAX_FAILURES_IN_A_ROW) return Result.FAILED;
                }
                done++;
            }
        }
        if (unreadable > 0) {
            Log.w(MediaDBRepository.LOG_TAG, "auto tag: " + unreadable + " photos could not be read");
        }
        control.mayContinue(done, total);
        return Result.COMPLETE;
    }
}
