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
package com.simplytools.simplyphotos.lib.search;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class SearchWordsTest {
    private final SearchWordCollector collector = new SearchWordCollector();

    private String words() {
        return collector.getWords().toString();
    }

    @Test
    public void ownTagsFirst_thenTheMostFrequent() {
        collector.addPhoto("/storage/emulated/0/DCIM/Camera/IMG_20261210_135516.jpg", ";zoo;;cat;", ";Dog;", null);
        collector.addPhoto("/storage/emulated/0/DCIM/Camera/PXL_1.jpg", null, ";Dog;", null);
        collector.addPhoto("/storage/emulated/0/Pictures/x.jpg", ";cat;", ";Dog;", null);
        assertEquals("[cat (2), zoo (1), Dog (3), Camera (2), Pictures (1)]", words());
    }

    @Test
    public void wordCountsOncePerPhoto_howeverItIsWritten() {
        collector.addPhoto("/storage/1A2B-3C4D/Dog/dog-DOG.jpg", null, ";Dog;", null);
        collector.addPhoto("/storage/1A2B-3C4D/a.jpg", ";dog;", null, null);
        assertEquals("[Dog (2)]", words());
        assertEquals("a tag of the user", SearchWord.Origin.OWN_TAG, collector.getWords().get(0).origin);
    }

    @Test
    public void namesGiveWordsAndFoldersAlsoYears() {
        collector.addPhoto("/storage/emulated/0/2019 Sommer in Köln/geburtstag_2020-dsc0815_ab.jpg", null, null, null);
        assertEquals("[2019 (1), geburtstag (1), Köln (1), Sommer (1)]", words());
    }

    @Test
    public void storedWordsAreReadBack() throws IOException {
        collector.addPhoto("/storage/emulated/0/東京/a.jpg", ";cat;", ";Dog;", ";Verbània;");
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        SearchWordStore.write(file, collector.getWords());
        assertEquals(collector.getWords(), SearchWordStore.read(new ByteArrayInputStream(file.toByteArray())));
    }

    @Test
    public void damagedStoreIsAnError() throws IOException {
        collector.addPhoto(null, ";cat;", null, null);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        SearchWordStore.write(file, collector.getWords());
        byte[] cut = Arrays.copyOf(file.toByteArray(), file.size() - 1);
        assertThrows(IOException.class, () -> SearchWordStore.read(new ByteArrayInputStream(cut)));
        assertThrows(IOException.class, () -> SearchWordStore.read(new ByteArrayInputStream(new byte[20])));
    }

    @Test
    public void separatorsAndLooseAccents() {
        collector.addPhoto("/storage/emulated/0/x.jpg", null, null, null);
        collector.addPhoto("--Cafe\u0301  (old+town)__.jpg", null, null, null);
        assertEquals("[Cafe\u0301 (1), old (1), town (1)]", words());
    }

    @Test
    public void namesInOtherScripts() {
        collector.addPhoto("/storage/emulated/0/東京/отпуск.jpg", null, null, null);
        assertEquals("[отпуск (1), 東京 (1)]", words());
    }

    @Test
    public void placeWithAndWithoutAccents_isListedOnce() {
        collector.addPhoto(null, null, null, ";Verbània;Verbania;Italy;");
        assertEquals("[Italy (1), Verbània (1)]", words());
    }

    @Test
    public void suggestsWhatContainsTheTypedWord() {
        collector.addPhoto(null, null, ";hotdog;Dog;beach;", null);
        List<SearchWord> all = collector.getWords();
        assertEquals("[Dog (1), hotdog (1)]", SearchText.suggest(all, "beach dO").toString());
        assertEquals("after a space everything", all, SearchText.suggest(all, "beach "));
        assertEquals(all, SearchText.suggest(all, ""));
    }

    @Test
    public void tappedWordReplacesTheTypedPart() {
        assertEquals("dog ", SearchText.complete("", "dog"));
        assertEquals("beach dog ", SearchText.complete("beach do", "dog"));
        assertEquals("beach dog ", SearchText.complete("beach ", "dog"));
    }
}
