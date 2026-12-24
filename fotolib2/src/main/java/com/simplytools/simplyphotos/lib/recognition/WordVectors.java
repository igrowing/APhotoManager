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
package com.simplytools.simplyphotos.lib.recognition;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The words that the image recognition can find. The model describes a photo by a vector; the
 * more it points into the direction of the vector of a word, the better the word fits.
 */
public final class WordVectors {
    /** numbers in a vector */
    public static final int LENGTH = 512;

    static final int MAX_WORDS = 5;
    /**
     * A word is only taken if it fits that much better than the average word, in standard
     * deviations. Found with 96 photos: a lower value finds more, but also more that is wrong.
     */
    private static final double MIN_SCORE = 2.6;

    /** the word, followed by more general words */
    private final List<String[]> mWords;
    private final float[][] mVectors;

    private WordVectors(List<String[]> words, float[][] vectors) {
        mWords = words;
        mVectors = vectors;
    }

    /**
     * @param words   lines "word[tab more general word]..."
     * @param vectors for each word {@link #LENGTH} numbers (float, little endian)
     * @throws IOException if both do not fit together
     */
    public static WordVectors load(InputStream words, InputStream vectors) throws IOException {
        List<String[]> names = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(words, Charset.forName("UTF-8")));
        String line;
        while ((line = reader.readLine()) != null) {
            if (!line.isEmpty()) names.add(line.split("\t"));
        }

        float[][] values = new float[names.size()][LENGTH];
        byte[] buffer = new byte[LENGTH * 4];
        DataInputStream in = new DataInputStream(vectors);
        try {
            for (float[] value : values) {
                in.readFully(buffer);
                ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(value);
            }
        } catch (EOFException ex) {
            throw new IOException("less vectors than words", ex);
        }
        if (in.read() >= 0) throw new IOException("more vectors than words");
        return new WordVectors(names, values);
    }

    /** @return the words that fit to the photo, the best first, then more general words */
    public List<String> find(float[] photo) {
        if (photo.length != LENGTH) throw new IllegalArgumentException("vector with " + photo.length + " numbers");

        double[] scores = getScores(photo);
        Set<String> found = new LinkedHashSet<>();
        Set<String> general = new LinkedHashSet<>();
        for (int i = 0; i < MAX_WORDS; i++) {
            int best = indexOfMax(scores);
            if ((best < 0) || (scores[best] < MIN_SCORE)) break;
            scores[best] = Double.NEGATIVE_INFINITY;
            String[] words = mWords.get(best);
            found.add(words[0]);
            for (int j = 1; j < words.length; j++) general.add(words[j]);
        }
        found.addAll(general);
        return new ArrayList<>(found);
    }

    /** @return how much better than the average each word fits, in standard deviations */
    private double[] getScores(float[] photo) {
        double[] scores = new double[mVectors.length];
        double sum = 0;
        for (int i = 0; i < scores.length; i++) {
            for (int j = 0; j < LENGTH; j++) scores[i] += mVectors[i][j] * photo[j];
            sum += scores[i];
        }
        double mean = sum / scores.length;
        double squares = 0;
        for (double score : scores) squares += (score - mean) * (score - mean);
        double deviation = Math.sqrt(squares / scores.length);
        // NaN or no difference at all: the model does not work
        if (!(deviation > 0)) throw new IllegalStateException("the model has no opinion about the photo");
        for (int i = 0; i < scores.length; i++) scores[i] = (scores[i] - mean) / deviation;
        return scores;
    }

    private static int indexOfMax(double[] values) {
        int best = -1;
        for (int i = 0; i < values.length; i++) {
            if ((best < 0) || (values[i] > values[best])) best = i;
        }
        return best;
    }
}
