package com.simplytools.simplyphotos;

import static org.junit.Assert.assertEquals;

import android.app.Application;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.simplytools.simplyphotos.android.util.UserTheme;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Bug: on a fresh install the app follows the system theme, but after changing any
 * setting (for example the space between thumbnails) the theme turned light, because
 * preferences.xml declared "Light" as the default of user_theme and persisted it.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class SettingsThemeDefaultTest {

    @Test
    public void openingSettingsKeepsFollowingTheSystemTheme() {
        Robolectric.buildActivity(SettingsActivity.class).create().resume().get();

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication());
        prefs.edit().putInt("gridCellSpacing", 10).commit();

        assertEquals(UserTheme.THEME_SYSTEM, UserTheme.getThemeKey(RuntimeEnvironment.getApplication()));
        assertEquals(UserTheme.THEME_SYSTEM, prefs.getString(UserTheme.PREF_KEY_USER_THEME, UserTheme.THEME_SYSTEM));
    }
}
