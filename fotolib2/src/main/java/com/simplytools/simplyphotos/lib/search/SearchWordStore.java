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

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Writes the words the photos can be found by to a file and reads them back. */
public final class SearchWordStore {
    /** first number of the file: another one is a file of another format */
    private static final int FORMAT = 0x53570001;

    private SearchWordStore() {
    }

    /** Does not close the stream. */
    public static void write(OutputStream out, List<SearchWord> words) throws IOException {
        DataOutputStream data = new DataOutputStream(out);
        data.writeInt(FORMAT);
        data.writeInt(words.size());
        for (SearchWord word : words) {
            data.writeUTF(word.text);
            data.writeBoolean(word.origin == SearchWord.Origin.OWN_TAG);
            data.writeInt(word.photos);
        }
        data.flush();
    }

    /**
     * Does not close the stream.
     *
     * @throws IOException if the file is damaged or incomplete
     */
    public static List<SearchWord> read(InputStream in) throws IOException {
        DataInputStream data = new DataInputStream(in);
        if (data.readInt() != FORMAT) throw new IOException("not a list of search words");
        int count = data.readInt();
        if (count < 0) throw new IOException("wrong number of search words: " + count);
        List<SearchWord> words = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String text = data.readUTF();
            SearchWord.Origin origin = data.readBoolean() ? SearchWord.Origin.OWN_TAG : SearchWord.Origin.FOUND;
            words.add(new SearchWord(text, origin, data.readInt()));
        }
        return words;
    }
}
