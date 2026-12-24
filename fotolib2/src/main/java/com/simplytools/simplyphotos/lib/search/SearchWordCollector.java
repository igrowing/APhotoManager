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

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Collects the words the photos can be found by: tags, places and the words in folder and file
 * names. A word counts once per photo, no matter how it is written ("Dog", "dog").
 */
public final class SearchWordCollector {
    /** the mount point of the internal storage or of an SD card */
    private static final Pattern STORAGE_ROOT = Pattern.compile("^/(storage/emulated/\\d+|storage/[^/]+|sdcard)/");
    private static final Pattern YEAR = Pattern.compile("(19|20)\\d\\d");
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    /** names that cameras give to every photo */
    private static final Set<String> CAMERA_NAMES = new HashSet<>(Arrays.asList(
            "img", "dcim", "dsc", "dscn", "dscf", "pxl", "vid", "mvimg", "pano", "burst", "cover", "image"));
    /** from here on the scripts write words with fewer letters */
    private static final char FIRST_CJK = '\u2e80';

    private static final class Entry {
        final String text;
        SearchWord.Origin origin;
        int photos = 0;

        Entry(String text, SearchWord.Origin origin) {
            this.text = text;
            this.origin = origin;
        }
    }

    /** by the word in lower case */
    private final Map<String, Entry> mEntries = new HashMap<>();
    private final Map<String, List<String>> mWordsOfFolder = new HashMap<>();
    private final Map<String, List<String>> mNamesOfPlace = new HashMap<>();
    /** the words of the current photo, in lower case */
    private final Set<String> mSeen = new HashSet<>();

    /**
     * Adds the words of one photo.
     *
     * @param path       full path of the photo, or null
     * @param ownTags    tags of the user like ";dog;;beach;", or null
     * @param labels     what was recognized like ";dog;beach;", or null
     * @param placeNames names of the place like ";Verbania;Italy;", or null
     */
    public void addPhoto(String path, String ownTags, String labels, String placeNames) {
        mSeen.clear();
        for (String tag : split(ownTags)) add(tag, SearchWord.Origin.OWN_TAG);
        for (String label : split(labels)) add(label, SearchWord.Origin.FOUND);
        for (String name : namesOfPlace(placeNames)) add(name, SearchWord.Origin.FOUND);
        if (path == null) return;

        int nameStart = path.lastIndexOf('/') + 1;
        String folder = path.substring(0, nameStart);
        List<String> folderWords = mWordsOfFolder.get(folder);
        if (folderWords == null) {
            folderWords = wordsOfFolder(STORAGE_ROOT.matcher(folder).replaceFirst(""));
            mWordsOfFolder.put(folder, folderWords);
        }
        for (String word : folderWords) add(word, SearchWord.Origin.FOUND);

        int nameEnd = path.lastIndexOf('.');
        String name = path.substring(nameStart, (nameEnd > nameStart) ? nameEnd : path.length());
        for (String word : wordsOfFile(name)) add(word, SearchWord.Origin.FOUND);
    }

    /** @return the tags of the user first, then the other words, each the most frequent first */
    public List<SearchWord> getWords() {
        List<SearchWord> words = new ArrayList<>(mEntries.size());
        for (Entry entry : mEntries.values()) words.add(new SearchWord(entry.text, entry.origin, entry.photos));
        Collections.sort(words, new Comparator<SearchWord>() {
            @Override
            public int compare(SearchWord a, SearchWord b) {
                if (a.origin != b.origin) return a.origin.compareTo(b.origin);
                if (a.photos != b.photos) return Integer.compare(b.photos, a.photos);
                return a.text.compareToIgnoreCase(b.text);
            }
        });
        return words;
    }

    /** a town is listed with and without its accents: one of them is enough here */
    private List<String> namesOfPlace(String placeNames) {
        List<String> names = mNamesOfPlace.get(placeNames);
        if (names == null) {
            names = new ArrayList<>();
            Set<String> plainNames = new HashSet<>();
            for (String name : split(placeNames)) {
                String plain = ACCENTS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD)).replaceAll("");
                if (plainNames.add(plain.toLowerCase(Locale.ROOT))) names.add(name);
            }
            mNamesOfPlace.put(placeNames, names);
        }
        return names;
    }

    private void add(String word, SearchWord.Origin origin) {
        String key = word.toLowerCase(Locale.ROOT);
        if (!mSeen.add(key)) return;
        Entry entry = mEntries.get(key);
        if (entry == null) {
            entry = new Entry(word, origin);
            mEntries.put(key, entry);
        } else if (origin == SearchWord.Origin.OWN_TAG) {
            entry.origin = origin;
        }
        entry.photos++;
    }

    private static List<String> split(String tags) {
        List<String> result = new ArrayList<>();
        if (tags != null) {
            for (String tag : tags.split(";")) {
                String trimmed = tag.trim();
                if (!trimmed.isEmpty()) result.add(trimmed);
            }
        }
        return result;
    }

    /** the words in a name, without numbers, camera names and very short parts */
    private static List<String> wordsOfFile(String name) {
        List<String> words = new ArrayList<>();
        for (String part : partsOf(name)) {
            if (isWord(part)) words.add(part);
        }
        return words;
    }

    /** as for a file, and the years: folders are often named by them */
    private static List<String> wordsOfFolder(String folder) {
        List<String> words = new ArrayList<>();
        for (String part : partsOf(folder)) {
            if (isWord(part) || YEAR.matcher(part).matches()) words.add(part);
        }
        return words;
    }

    /** Splits at everything that is no letter or digit. Without a regex: they are slow on android. */
    private static List<String> partsOf(String name) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        int next;
        for (int i = 0; i < name.length(); i = next) {
            int character = name.codePointAt(i);
            next = i + Character.charCount(character);
            if (!isLetterOrDigit(character)) {
                if (i > start) parts.add(name.substring(start, i));
                start = next;
            }
        }
        if (start < name.length()) parts.add(name.substring(start));
        return parts;
    }

    /** accents may be characters of their own */
    private static boolean isLetterOrDigit(int character) {
        if (Character.isLetterOrDigit(character)) return true;
        int type = Character.getType(character);
        return (type == Character.NON_SPACING_MARK) || (type == Character.COMBINING_SPACING_MARK)
                || (type == Character.ENCLOSING_MARK);
    }

    private static boolean isWord(String part) {
        for (int i = 0; i < part.length(); i++) {
            if (Character.isDigit(part.charAt(i))) return false;
        }
        int minLength = (part.charAt(0) >= FIRST_CJK) ? 2 : 3;
        return (part.length() >= minLength) && !CAMERA_NAMES.contains(part.toLowerCase(Locale.ROOT));
    }
}
