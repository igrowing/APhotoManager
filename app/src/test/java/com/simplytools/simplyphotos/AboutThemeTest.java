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

package com.simplytools.simplyphotos;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.preference.PreferenceManager;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.webkit.WebView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.android.util.UserTheme;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/** Bug: the About screen ignored the Appearance setting and was always light. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class AboutThemeTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void darkSetting_aboutIsDark() {
        AboutActivity about = openAbout("Dark");
        Context app = RuntimeEnvironment.getApplication();
        int dark = background(new ContextThemeWrapper(app, R.style.AppTheme_Dark));
        int light = background(new ContextThemeWrapper(app, R.style.AppTheme_Light));
        assertNotEquals("setup: the themes differ", light, dark);

        assertEquals(dark, background(about));
    }

    @Test
    public void lightSetting_aboutIsLight() {
        AboutActivity about = openAbout("Light");
        assertEquals(background(new ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.AppTheme_Light)),
                background(about));
    }

    @Test
    public void theTextPage_letsTheThemeShowThrough() {
        AboutActivity about = openAbout("Dark");
        WebView page = (WebView) about.findViewById(R.id.about_webview);
        assertEquals("a white page would stay white in the dark theme",
                Color.TRANSPARENT, Shadows.shadowOf(page).getBackgroundColor());

        TypedValue text = new TypedValue();
        new ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.AppTheme_Dark).getTheme()
                .resolveAttribute(android.R.attr.textColorPrimary, text, true);
        int darkText = RuntimeEnvironment.getApplication().getResources()
                .getColorStateList(text.resourceId, null).getDefaultColor();
        String html = Shadows.shadowOf(page).getLastLoadDataWithBaseURL().data;
        assertTrue("the text has the colour of the dark theme: " + html,
                html.contains(String.format(Locale.ROOT, "color:#%06X", darkText & 0xFFFFFF)));
    }

    @Test
    public void allPlaceholdersAreFilled() {
        WebView page = (WebView) openAbout("Light").findViewById(R.id.about_webview);
        String html = Shadows.shadowOf(page).getLastLoadDataWithBaseURL().data;
        assertTrue("the features are part of the page", html.contains("Auto-tagging"));
        assertFalse("a placeholder is left: " + html, html.contains("$"));
    }

    @Test
    public void menuButtonHasRoundDots_inBothThemes() {
        for (String theme : new String[]{"Light", "Dark"}) {
            AboutActivity about = openAbout(theme);
            assertEquals(theme, R.drawable.ic_menu_dots, menuButton(about));
            assertEquals(theme, R.drawable.ic_menu_dots, menuButton(about.getActionBar().getThemedContext()));
        }
    }

    private static int menuButton(Context context) {
        TypedArray button = context.obtainStyledAttributes(null, new int[]{android.R.attr.src},
                android.R.attr.actionOverflowButtonStyle, 0);
        try {
            return button.getResourceId(0, 0);
        } finally {
            button.recycle();
        }
    }

    private static AboutActivity openAbout(String theme) {
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putString(UserTheme.PREF_KEY_USER_THEME, theme).commit();
        return Robolectric.buildActivity(AboutActivity.class).setup().get();
    }

    private static int background(Context context) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.colorBackground, value, true);
        return value.data;
    }
}
