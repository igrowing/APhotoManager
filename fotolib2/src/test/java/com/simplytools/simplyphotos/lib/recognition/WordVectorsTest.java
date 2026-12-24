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

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WordVectorsTest {
    private static final String ASSETS = "../app/src/main/assets/recognition/";
    private static final int WORDS = 100;

    /** word number i points into direction i */
    private static WordVectors createWords() throws IOException {
        StringBuilder words = new StringBuilder("Dog\tAnimal\tPet\nPet\tAnimal\n");
        for (int i = 2; i < WORDS; i++) words.append("word").append(i).append('\n');
        return WordVectors.load(new ByteArrayInputStream(words.toString().getBytes(StandardCharsets.UTF_8)),
                vectors(WORDS));
    }

    private static InputStream vectors(int count) {
        ByteBuffer buffer = ByteBuffer.allocate(count * WordVectors.LENGTH * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < count; i++) buffer.putFloat((i * WordVectors.LENGTH + i) * 4, 1);
        return new ByteArrayInputStream(buffer.array());
    }

    private static float[] photo(float... values) {
        return Arrays.copyOf(values, WordVectors.LENGTH);
    }

    @Test
    public void bestWordsFirst_thenGeneralWordsOnce() throws IOException {
        assertEquals(Arrays.asList("Pet", "Dog", "Animal"), createWords().find(photo(0.8f, 0.9f)));
    }

    @Test
    public void unsureWordsAreLeftOut() throws IOException {
        assertEquals(Arrays.asList("Dog", "Animal", "Pet"), createWords().find(photo(0.9f, 0, 0.1f)));
        float[] everything = new float[WordVectors.LENGTH];
        for (int i = 0; i < everything.length; i++) everything[i] = i % 2;
        assertEquals(Collections.emptyList(), createWords().find(everything));
    }

    @Test
    public void notMoreThanFiveWords() throws IOException {
        assertEquals(WordVectors.MAX_WORDS, createWords().find(photo(0, 0, 1, 1, 1, 1, 1, 1)).size());
    }

    @Test(expected = IllegalStateException.class)
    public void brokenModel_isAnError() throws IOException {
        createWords().find(photo(Float.NaN));
    }

    @Test(expected = IOException.class)
    public void lessVectorsThanWords() throws IOException {
        WordVectors.load(new ByteArrayInputStream("a\nb".getBytes(StandardCharsets.UTF_8)), vectors(1));
    }

    @Test(expected = IOException.class)
    public void moreVectorsThanWords() throws IOException {
        WordVectors.load(new ByteArrayInputStream("a".getBytes(StandardCharsets.UTF_8)), vectors(2));
    }

    /** the files that are shipped with the app fit together: each word finds itself */
    @Test
    public void filesOfTheApp() throws IOException {
        WordVectors words;
        try (InputStream names = new FileInputStream(ASSETS + "words.tsv");
             InputStream vectors = new FileInputStream(ASSETS + "word_vectors.bin")) {
            words = WordVectors.load(names, vectors);
        }
        float[] first = new float[WordVectors.LENGTH];
        try (InputStream vectors = new FileInputStream(ASSETS + "word_vectors.bin")) {
            byte[] bytes = new byte[WordVectors.LENGTH * 4];
            assertEquals(bytes.length, vectors.read(bytes));
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(first);
        }
        List<String> found = words.find(first);
        assertEquals("Dog", found.get(0));
        assertTrue("" + found, found.contains("Animal"));
    }
}
