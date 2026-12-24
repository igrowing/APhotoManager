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
package com.simplytools.simplyphotos.lib.media;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

/**
 * Bug: saving EXIF data renamed the photo and wrote a new file. Android took that for another
 * photo, without date and tags; and when writing failed the photo was lost.
 */
public class ExifSaveTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private File photo;

    @Before
    public void setUp() throws IOException {
        photo = new File(folder.getRoot(), "a.jpg");
        try (InputStream in = getClass().getResourceAsStream("images/NoExif.jpg")) {
            Files.copy(in, photo.toPath());
        }
    }

    @Test
    public void savingKeepsTheSameFile() throws IOException {
        // a second name of the same file: it only sees the change if the file is not replaced
        Path sameFile = folder.getRoot().toPath().resolve("link.jpg");
        Files.createLink(sameFile, photo.toPath());

        ExifInterfaceEx exif = new ExifInterfaceEx(photo.getPath(), null, null, "test");
        exif.setTags(Collections.singletonList("favorite"));
        exif.saveAttributes();

        assertEquals(Collections.singletonList("favorite"),
                new ExifInterfaceEx(photo.getPath(), null, null, "test").getTags());
        assertArrayEquals(Files.readAllBytes(photo.toPath()), Files.readAllBytes(sameFile));
        assertFalse("temporary file", new File(photo.getPath() + ".tmp").exists());
    }

    @Test
    public void failedSave_leavesThePhotoAsItWas() throws IOException {
        byte[] before = Files.readAllBytes(photo.toPath());
        ExifInterfaceEx exif = new ExifInterfaceEx(photo.getPath(), null, null, "test") {
            @Override
            public void saveJpegAttributes(InputStream in, OutputStream out, byte[] thumbnail) throws IOException {
                out.write(1);
                throw new IOException("disk full");
            }
        };
        try {
            exif.saveAttributes();
            fail("the error must be reported");
        } catch (IOException expected) {
            assertEquals("disk full", expected.getMessage());
        }
        assertArrayEquals(before, Files.readAllBytes(photo.toPath()));
        assertFalse("temporary file", new File(photo.getPath() + ".tmp").exists());
    }
}
