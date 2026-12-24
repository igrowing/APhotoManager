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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The text of the search field: words separated by spaces, the last one may still be typed. */
public final class SearchText {
    private SearchText() {
    }

    /** @return the word that is being typed, or "" after a space */
    static String unfinishedWord(String text) {
        return text.substring(text.lastIndexOf(' ') + 1);
    }

    /** @return the text with word in place of the unfinished one, ready for the next word */
    public static String complete(String text, String word) {
        return text.substring(0, text.lastIndexOf(' ') + 1) + word + " ";
    }

    /** @return the words that contain what is being typed; those that start with it come first */
    public static List<SearchWord> suggest(List<SearchWord> words, String text) {
        String typed = unfinishedWord(text).toLowerCase(Locale.ROOT);
        if (typed.isEmpty()) return words;
        List<SearchWord> starting = new ArrayList<>();
        List<SearchWord> containing = new ArrayList<>();
        for (SearchWord word : words) {
            int found = word.text.toLowerCase(Locale.ROOT).indexOf(typed);
            if (found == 0) starting.add(word);
            if (found > 0) containing.add(word);
        }
        starting.addAll(containing);
        return starting;
    }
}
