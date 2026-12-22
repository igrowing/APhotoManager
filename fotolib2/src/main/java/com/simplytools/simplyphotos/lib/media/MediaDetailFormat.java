package com.simplytools.simplyphotos.lib.media;

import java.util.Locale;

/** Pure text formatting for the details of a photo or video. */
public final class MediaDetailFormat {
    private MediaDetailFormat() {
    }

    /** 3725000 becomes "1:02:05", 65000 becomes "1:05", 5400 becomes "0:05" */
    public static String duration(long milliSecs) {
        if (milliSecs < 0) throw new IllegalArgumentException("duration must not be negative: " + milliSecs);
        long totalSecs = Math.round(milliSecs / 1000.0);
        long hours = totalSecs / 3600;
        long minutes = (totalSecs % 3600) / 60;
        long secs = totalSecs % 60;
        return (hours > 0)
                ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
                : String.format(Locale.US, "%d:%02d", minutes, secs);
    }

    /** 0.004 becomes "1/250 s", 2.0 becomes "2 s" */
    public static String exposureTime(double seconds) {
        if (seconds <= 0) throw new IllegalArgumentException("exposure time must be positive: " + seconds);
        if (seconds >= 1) {
            return trimmed(seconds) + " s";
        }
        return "1/" + Math.round(1 / seconds) + " s";
    }

    /** 1500000 becomes "1.5 Mbit/s", 96000 becomes "96 kbit/s" */
    public static String bitrate(long bitsPerSecond) {
        if (bitsPerSecond < 0) throw new IllegalArgumentException("bitrate must not be negative");
        if (bitsPerSecond >= 1000000) return trimmed(bitsPerSecond / 1000000.0) + " Mbit/s";
        return trimmed(bitsPerSecond / 1000.0) + " kbit/s";
    }

    /** 1536 becomes "1.5 KB" */
    public static String fileSize(long bytes) {
        if (bytes < 0) throw new IllegalArgumentException("size must not be negative");
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return trimmed(bytes / 1024.0) + " KB";
        if (bytes < 1024L * 1024 * 1024) return trimmed(bytes / (1024.0 * 1024)) + " MB";
        return trimmed(bytes / (1024.0 * 1024 * 1024)) + " GB";
    }

    /**
     * Parses the ISO 6709 location of videos like "+48.8583+002.2945/" or "+48.8583-002.2945+035.0/".
     *
     * @return {latitude, longitude} or null if the text is not a location
     */
    public static double[] parseIso6709(String text) {
        if (text == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)(?:[+-]\\d+(?:\\.\\d+)?)?/?$")
                .matcher(text.trim());
        if (!m.matches()) return null;
        return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
    }

    /** one decimal, without a useless ".0" */
    private static String trimmed(double value) {
        String text = String.format(Locale.US, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }
}
