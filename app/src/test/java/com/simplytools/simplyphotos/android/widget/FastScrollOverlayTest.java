package com.simplytools.simplyphotos.android.widget;

import static org.junit.Assert.assertEquals;

import android.app.Application;
import android.widget.ArrayAdapter;
import android.widget.GridView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bug 3: while dragging, the label named the photo in the top row, not the one mid-screen. */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class FastScrollOverlayTest {
    @Test
    public void labelsThePhotoInTheMiddleOfTheScreen() {
        // 20 cells visible starting at 100: the middle one is 110
        assertEquals(110, FastScrollOverlay.midScreenIndex(100, 20, 500));
    }

    /** the labels are read in the background and come when the list already stands still */
    @Test
    public void refreshLabel_asksAgainForTheShownPhoto() {
        Application context = RuntimeEnvironment.getApplication();
        GridView list = new GridView(context);
        list.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, new String[]{"a", "b"}));
        final List<Integer> asked = new ArrayList<>();
        FastScrollOverlay overlay = new FastScrollOverlay(context, list, new FastScrollOverlay.LabelProvider() {
            @Override
            public String getLabel(int index) {
                asked.add(index);
                return "";
            }
        });
        overlay.refreshLabel();
        assertEquals(Collections.singletonList(0), asked);
    }

    @Test
    public void staysInsideTheList() {
        assertEquals(499, FastScrollOverlay.midScreenIndex(495, 20, 500));
        assertEquals(0, FastScrollOverlay.midScreenIndex(0, 0, 500));
        assertEquals(0, FastScrollOverlay.midScreenIndex(3, 5, 0));
    }
}
