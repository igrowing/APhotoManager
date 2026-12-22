package com.simplytools.simplyphotos.lib.media;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MediaDetailFormatTest {
    @Test
    public void durationShowsHoursOnlyWhenNeeded() {
        assertEquals("1:02:05", MediaDetailFormat.duration(3725000));
        assertEquals("1:05", MediaDetailFormat.duration(65000));
        assertEquals("0:05", MediaDetailFormat.duration(5400));
    }

    @Test
    public void exposureTimeIsAFractionBelowOneSecond() {
        assertEquals("1/250 s", MediaDetailFormat.exposureTime(0.004));
        assertEquals("2 s", MediaDetailFormat.exposureTime(2.0));
        assertEquals("1.5 s", MediaDetailFormat.exposureTime(1.5));
    }

    @Test(expected = IllegalArgumentException.class)
    public void exposureTimeMustBePositive() {
        MediaDetailFormat.exposureTime(0);
    }

    @Test
    public void bitrateAndSizeUseReadableUnits() {
        assertEquals("1.5 Mbit/s", MediaDetailFormat.bitrate(1500000));
        assertEquals("96 kbit/s", MediaDetailFormat.bitrate(96000));
        assertEquals("1.5 KB", MediaDetailFormat.fileSize(1536));
        assertEquals("12 B", MediaDetailFormat.fileSize(12));
        assertEquals("2 MB", MediaDetailFormat.fileSize(2 * 1024 * 1024));
    }

    @Test
    public void iso6709LocationIsParsed() {
        assertArrayEquals(new double[]{48.8583, 2.2945}, MediaDetailFormat.parseIso6709("+48.8583+002.2945/"), 1e-9);
        assertArrayEquals(new double[]{-33.5, -70.25}, MediaDetailFormat.parseIso6709("-33.5-070.25+012.0/"), 1e-9);
    }

    @Test
    public void notALocationGivesNull() {
        assertNull(MediaDetailFormat.parseIso6709("hello"));
        assertNull(MediaDetailFormat.parseIso6709(null));
    }
}
