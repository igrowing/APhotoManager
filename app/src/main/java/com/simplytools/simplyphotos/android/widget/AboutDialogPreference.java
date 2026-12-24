/*
 * Copyright (C) 2014 k3b
 * 
 * This file is part of de.k3b.android.toGoZip (https://github.com/k3b/ToGoZip/) .
 * 
 * This program is free software: you can redistribute it and/or modify it 
 * under the terms of the GNU General Public License as published by 
 * the Free Software Foundation, either version 3 of the License, or 
 * (at your option) any later version. 
 * 
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS 
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License 
 * for more details. 
 * 
 * You should have received a copy of the GNU General Public License along with 
 * this program. If not, see <http://www.gnu.org/licenses/>
 */
package com.simplytools.simplyphotos.android.widget;

import android.content.Context;
import android.view.Menu;
import android.view.MenuItem;

import com.simplytools.simplyphotos.R;

/**
 * The menu item "About".
 * Created by k3b on 11.11.2014.
 */
public final class AboutDialogPreference {
    private AboutDialogPreference() {
    }

    public static void onPrepareOptionsMenu(Context context, Menu menu) {
        MenuItem item = menu.findItem(R.id.cmd_about);

        if (item != null) {
            item.setTitle(R.string.about_menu_title);
        }
    }
}
