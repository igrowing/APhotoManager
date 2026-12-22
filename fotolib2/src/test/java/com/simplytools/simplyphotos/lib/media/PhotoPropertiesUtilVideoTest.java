package com.simplytools.simplyphotos.lib.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhotoPropertiesUtilVideoTest {
    @Test
    public void commonVideoExtensionsAreVideos() {
        assertTrue(PhotoPropertiesUtil.isVideo("/sdcard/DCIM/VID_1.mp4"));
        assertTrue(PhotoPropertiesUtil.isVideo("/sdcard/DCIM/VID_1.MP4"));
        assertTrue(PhotoPropertiesUtil.isVideo("/sdcard/DCIM/clip.3gp"));
        assertTrue(PhotoPropertiesUtil.isVideo("/sdcard/DCIM/clip.webm"));
    }

    @Test
    public void photosAndNullAreNotVideos() {
        assertFalse(PhotoPropertiesUtil.isVideo("/sdcard/DCIM/a.jpg"));
        assertFalse(PhotoPropertiesUtil.isVideo("/sdcard/DCIM/mp4.jpg"));
        assertFalse(PhotoPropertiesUtil.isVideo(null));
    }
}
