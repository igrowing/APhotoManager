package com.simplytools.simplyphotos.gallery.cursor;

import static org.junit.Assert.assertEquals;

import android.app.Application;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.simplytools.simplyphotos.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Bug 4: the two empty folder path bars left a blank strip between the app bar and the
 * first row of photos.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class GalleryPathBarTest {
    private final Context context = RuntimeEnvironment.getApplication();

    @Test
    public void emptyPathBarsTakeNoSpaceInTheLayout() {
        View root = LayoutInflater.from(context).inflate(R.layout.fragment_gallery, null, false);
        assertEquals(View.GONE, root.findViewById(R.id.parent_scroller).getVisibility());
        assertEquals(View.GONE, root.findViewById(R.id.child_scroller).getVisibility());
    }

    @Test
    public void pathBarShowsOnlyWhenItHasButtons() {
        FrameLayout bar = new FrameLayout(context);
        LinearLayout buttons = new LinearLayout(context);

        GalleryCursorFragment.showOnlyIfFilled(bar, buttons);
        assertEquals(View.GONE, bar.getVisibility());

        buttons.addView(new Button(context));
        GalleryCursorFragment.showOnlyIfFilled(bar, buttons);
        assertEquals(View.VISIBLE, bar.getVisibility());
    }
}
