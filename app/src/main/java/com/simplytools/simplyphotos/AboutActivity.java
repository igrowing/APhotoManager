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
import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.TextView;

import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.android.GuiUtil;
import com.simplytools.simplyphotos.android.widget.LocalizedActivity;

import java.util.Locale;

/**
 * About as a full screen instead of a dialog: the former About dialog content plus the
 * database statistics that used to live behind the "Details" menu item.
 */
public class AboutActivity extends LocalizedActivity {
    public static void showActivity(Context context) {
        context.startActivity(new Intent(context, AboutActivity.class));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        setTitle(getString(R.string.about_summary, getString(R.string.version_postfix)));

        WebView webView = (WebView) findViewById(R.id.about_webview);
        // the page has no colours of its own: it shows the theme's background and text colours
        webView.setBackgroundColor(Color.TRANSPARENT);
        // loadData() would cut the page at the first "#" (e.g. in &#39;): it is read as a url fragment
        webView.loadDataWithBaseURL(null, themeStyle() + buildAboutHtml(), "text/html", "UTF-8", null);

        ((TextView) findViewById(R.id.about_database)).setText(buildDatabaseText());

        ((Button) findViewById(R.id.about_ok)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    /** css with the text and link colours of the app theme, light or dark */
    private String themeStyle() {
        return "<style>body{color:" + cssColor(android.R.attr.textColorPrimary)
                + ";background:transparent}a{color:" + cssColor(android.R.attr.textColorLink) + "}</style>";
    }

    private String cssColor(int themeAttribute) {
        TypedArray a = obtainStyledAttributes(new int[]{themeAttribute});
        try {
            return String.format(Locale.ROOT, "#%06X", a.getColor(0, Color.GRAY) & 0xFFFFFF);
        } finally {
            a.recycle();
        }
    }

    private String buildAboutHtml() {
        String html = getResources().getString(R.string.about_content);
        String versionName = GuiUtil.getAppVersionName(this);
        if (versionName != null) {
            html = html.replace("$versionName$", versionName);
        }
        html = html.replace("$translate$", getText(R.string.about_translate));
        html = html.replace("$about$", getText(R.string.about_content_about));
        return html;
    }

    /** the app database details that the "Details" menu item used to show */
    private String buildDatabaseText() {
        StringBuilder result = new StringBuilder();
        try {
            long images = FotoSql.getCount(new QueryParameter().addWhere("media_type = 1"));
            long videos = FotoSql.getCount(new QueryParameter().addWhere("media_type = 3"));
            long total = FotoSql.getCount(new QueryParameter().addWhere("1 = 1"));
            result.append(getString(R.string.about_database_header)).append('\n')
                    .append("Photos: ").append(images).append('\n')
                    .append("Videos: ").append(videos).append('\n')
                    .append("Total: ").append(total);
        } catch (RuntimeException ex) {
            result.append(getString(R.string.about_database_header)).append('\n')
                    .append("not available: ").append(ex.getMessage());
        }
        return result.toString();
    }
}
