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

/** a word the user can search for */
public final class SearchWord {
    /** where a word comes from */
    public enum Origin {
        /** a tag the user gave */
        OWN_TAG,
        /** recognized in the picture, a place, or part of a folder or file name */
        FOUND
    }

    public final String text;
    public final Origin origin;
    /** number of photos that have the word */
    public final int photos;

    SearchWord(String text, Origin origin, int photos) {
        this.text = text;
        this.origin = origin;
        this.photos = photos;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof SearchWord)) return false;
        SearchWord word = (SearchWord) other;
        return (photos == word.photos) && (origin == word.origin) && text.equals(word.text);
    }

    @Override
    public int hashCode() {
        return 31 * text.hashCode() + photos;
    }

    @Override
    public String toString() {
        return text + " (" + photos + ")";
    }
}
