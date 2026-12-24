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
import android.graphics.Bitmap;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.MlKit;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.simplytools.simplyphotos.imagedetail.HugeImageLoader;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesBulkUpdateService;

/**
 * Image recognition with the model that is part of the app: photos never leave the phone.
 * The only class that knows ML Kit. Needs android 6, see {@link AutoTagger#isSupported}.
 */
final class MlKitLabeler implements AutoTagScanner.Labeler, Closeable {
    /** the model gets a small copy: it needs no more, and a large photo can not fill the memory */
    private static final int MAX_SIZE_PX = 640;
    private static final float MIN_CONFIDENCE = 0.7f;
    private static final int TIMEOUT_SECONDS = 30;

    private static boolean sInitialized = false;

    private final ImageLabeler mLabeler;

    MlKitLabeler(Context context) {
        initialize(context);
        mLabeler = ImageLabeling.getClient(new ImageLabelerOptions.Builder()
                .setConfidenceThreshold(MIN_CONFIDENCE)
                .build());
    }

    /** done here and not by ML Kit's own content provider, which would slow down every app start */
    private static synchronized void initialize(Context context) {
        if (sInitialized) return;
        MlKit.initialize(context.getApplicationContext());
        sInitialized = true;
    }

    @Override
    public List<String> label(String path) throws IOException {
        Bitmap bitmap = load(path);
        try {
            int rotation = PhotoPropertiesBulkUpdateService.getRotationFromExifOrientation(path, null);
            List<ImageLabel> found = Tasks.await(
                    mLabeler.process(InputImage.fromBitmap(bitmap, rotation)), TIMEOUT_SECONDS, TimeUnit.SECONDS);
            List<String> labels = new ArrayList<>(found.size());
            for (ImageLabel label : found) labels.add(label.getText());
            bitmap.recycle();
            return labels;
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException("image recognition failed", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("image recognition interrupted", ex);
        }
    }

    private static Bitmap load(String path) throws IOException {
        Bitmap bitmap;
        try {
            bitmap = HugeImageLoader.loadImage(new File(path), MAX_SIZE_PX, MAX_SIZE_PX);
        } catch (OutOfMemoryError err) {
            throw new IOException("not enough memory for " + path, err);
        }
        if (bitmap == null) throw new IOException("not a readable image: " + path);
        return bitmap;
    }

    @Override
    public void close() {
        mLabeler.close();
    }
}
