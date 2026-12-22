package com.simplytools.simplyphotos;

import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Bug: tapping "About" or "Settings" in the gallery menu crashed the app.
 * About: AboutActivity was never declared in the manifest (ActivityNotFoundException).
 * Settings: updateSummary() cast the plain "about" Preference to AboutDialogPreference.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class MenuScreensTest {

    private static void assertDeclared(Class<? extends Activity> activity) throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        // throws NameNotFoundException when the manifest lacks the activity
        assertNotNull(context.getPackageManager().getActivityInfo(
                new ComponentName(context, activity), PackageManager.GET_META_DATA));
    }

    @Test
    public void aboutActivityIsDeclared() throws Exception {
        assertDeclared(AboutActivity.class);
    }

    @Test
    public void settingsActivityIsDeclared() throws Exception {
        assertDeclared(SettingsActivity.class);
    }

    @Test
    public void aboutActivityOpens() {
        assertNotNull(Robolectric.buildActivity(AboutActivity.class).setup().get());
    }

    @Test
    public void settingsActivityOpens() {
        assertNotNull(Robolectric.buildActivity(SettingsActivity.class).setup().get());
    }
}
