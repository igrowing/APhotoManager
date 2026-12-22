/*
 * This file is part of SimplyPhotos (fork of AndroFotoFinder / #APhotoManager by k3b).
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
package com.simplytools.simplyphotos.gallery.cursor;

import android.content.Context;
import android.database.Cursor;
import android.util.Log;

import com.simplytools.simplyphotos.Global;

/**
 * The fast-scroll label of every gallery row, formatted once so dragging costs no queries.
 *
 * Rebuilt whenever the cursor, the sort or the row count changes. A re-sort reloads the
 * gallery with a new cursor of the same size, so checking only the size kept showing the
 * labels of the previous order.
 */
public class FastScrollLabelCache {
    private Cursor mCursor = null;
    private int mSortId = 0;
    private String[] mLabels = null;

    /** label of row index, or null if it has none */
    public String get(Context context, Cursor cursor, int sortId, int index) {
        if (cursor == null) return null;
        if ((cursor != mCursor) || (sortId != mSortId) || (mLabels == null)
                || (mLabels.length != cursor.getCount())) {
            rebuild(context, cursor, sortId);
        }
        return ((index >= 0) && (index < mLabels.length)) ? mLabels[index] : null;
    }

    /** forget the labels, e.g. when the fragment lets go of its cursor */
    public void clear() {
        mCursor = null;
        mLabels = null;
    }

    private void rebuild(Context context, Cursor cursor, int sortId) {
        final int count = cursor.getCount();
        final String[] labels = new String[count];
        final int previous = cursor.getPosition();
        try {
            for (int i = 0; i < count; i++) {
                if (!cursor.moveToPosition(i)) break;
                labels[i] = FastScrollLabel.format(context, cursor, sortId);
            }
        } catch (IllegalStateException ex) {
            // cursor closed while a reload swapped it: keep the labels built so far
            Log.w(Global.LOG_CONTEXT, "FastScrollLabelCache: cursor closed while building labels", ex);
        } finally {
            if (!cursor.isClosed()) cursor.moveToPosition(previous);
        }
        mCursor = cursor;
        mSortId = sortId;
        mLabels = labels;
    }
}
