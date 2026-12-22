package com.simplytools.simplyphotos.android.widget;

import static org.junit.Assert.assertEquals;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Bug 3: while dragging, the label named the photo in the top row, not the one mid-screen. */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class FastScrollOverlayTest {
    @Test
    public void labelsThePhotoInTheMiddleOfTheScreen() {
        // 20 cells visible starting at 100: the middle one is 110
        assertEquals(110, FastScrollOverlay.midScreenIndex(100, 20, 500));
    }

    @Test
    public void staysInsideTheList() {
        assertEquals(499, FastScrollOverlay.midScreenIndex(495, 20, 500));
        assertEquals(0, FastScrollOverlay.midScreenIndex(0, 0, 500));
        assertEquals(0, FastScrollOverlay.midScreenIndex(3, 5, 0));
    }
}
