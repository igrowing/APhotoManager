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
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Build;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Collections;
import java.util.List;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.simplytools.simplyphotos.imagedetail.HugeImageLoader;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesBulkUpdateService;
import com.simplytools.simplyphotos.lib.recognition.ModelInput;
import com.simplytools.simplyphotos.lib.recognition.WordVectors;
import com.simplytools.simplyphotos.queries.MediaDBRepository;

/**
 * Image recognition with the model TinyCLIP, that is part of the app: photos never leave the phone.
 * The only class that knows ONNX Runtime. Needs android 7, see {@link AutoTagger#isSupported}.
 * The files in assets/recognition are made by assets-src/make_recognition.py.
 */
@TargetApi(Build.VERSION_CODES.N)
final class TinyClipLabeler implements AutoTagScanner.Labeler, Closeable {
    private static final String ASSETS = "recognition/";
    private static final String INPUT = "pixel_values";
    /** the photo is read that small: the model needs no more, and a large photo can not fill the memory */
    private static final int MAX_SIZE_PX = 640;
    /** the scan runs in the background: it leaves the other processor cores to the app */
    private static final int THREADS = 2;

    private final OrtEnvironment mEnvironment;
    private final OrtSession mSession;
    private final WordVectors mWords;

    /** @throws IllegalStateException if the recognition does not work on this phone */
    TinyClipLabeler(Context context) {
        AssetManager assets = context.getAssets();
        try (InputStream words = assets.open(ASSETS + "words.tsv");
             InputStream vectors = assets.open(ASSETS + "word_vectors.bin");
             InputStream model = assets.open(ASSETS + "tinyclip_image.onnx");
             OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            mWords = WordVectors.load(words, vectors);
            options.setIntraOpNumThreads(THREADS);
            mEnvironment = OrtEnvironment.getEnvironment();
            mSession = mEnvironment.createSession(readAll(model), options);
        } catch (IOException | OrtException | LinkageError ex) {
            throw new IllegalStateException("cannot start the image recognition", ex);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(in.available(), 1024));
        byte[] buffer = new byte[64 * 1024];
        int count;
        while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
        return out.toByteArray();
    }

    @Override
    public List<String> label(String path) throws IOException {
        float[] pixels = loadPixels(path);
        long[] shape = {1, pixels.length / (ModelInput.SIZE * ModelInput.SIZE), ModelInput.SIZE, ModelInput.SIZE};
        try (OnnxTensor input = OnnxTensor.createTensor(mEnvironment, FloatBuffer.wrap(pixels), shape);
             OrtSession.Result result = mSession.run(Collections.singletonMap(INPUT, input))) {
            return mWords.find(((float[][]) result.get(0).getValue())[0]);
        } catch (OrtException ex) {
            throw new IllegalStateException("image recognition failed", ex);
        }
    }

    private static float[] loadPixels(String path) throws IOException {
        Bitmap bitmap;
        try {
            bitmap = rotate(HugeImageLoader.loadImage(new File(path), MAX_SIZE_PX, MAX_SIZE_PX), path);
        } catch (OutOfMemoryError err) {
            throw new IOException("not enough memory for " + path, err);
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] argb = new int[width * height];
        bitmap.getPixels(argb, 0, width, 0, 0, width, height);
        bitmap.recycle();
        return ModelInput.fromPixels(argb, width, height);
    }

    /** @return the photo as it was seen when it was taken */
    private static Bitmap rotate(Bitmap bitmap, String path) throws IOException {
        if (bitmap == null) throw new IOException("not a readable image: " + path);
        int degrees = PhotoPropertiesBulkUpdateService.getRotationFromExifOrientation(path, null);
        if (degrees == 0) return bitmap;
        Matrix matrix = new Matrix();
        matrix.setRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, false);
        if (rotated != bitmap) bitmap.recycle();
        return rotated;
    }

    @Override
    public void close() {
        try {
            mSession.close();
        } catch (OrtException ex) {
            Log.w(MediaDBRepository.LOG_TAG, "auto tag: cannot close the recognition", ex);
        }
    }
}
