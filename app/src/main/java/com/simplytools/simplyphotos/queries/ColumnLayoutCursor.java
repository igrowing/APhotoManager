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
package com.simplytools.simplyphotos.queries;

import android.database.Cursor;
import android.database.CursorWrapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Presents a cursor in a fixed column layout. Columns the source cursor does not have read
 * as NULL at their expected position.
 *
 * Used for the MediaStore to local-db copy, which binds values by column position: newer
 * MediaStore versions reject legacy columns (bookmark, description, tags), so the source is
 * queried without them and padded back to the layout of the local "files" table.
 */
public class ColumnLayoutCursor extends CursorWrapper {
    private final String[] mLayout;
    /** layout index to source cursor index, or -1 if the source lacks the column */
    private final int[] mSourceIndex;

    public ColumnLayoutCursor(Cursor source, String[] layout) {
        super(source);
        mLayout = layout.clone();
        mSourceIndex = new int[layout.length];
        for (int i = 0; i < layout.length; i++) {
            mSourceIndex[i] = source.getColumnIndex(layout[i]);
        }
    }

    /** a copy of projection without the given column names, order kept */
    public static String[] without(String[] projection, String... removed) {
        List<String> remove = Arrays.asList(removed);
        List<String> result = new ArrayList<String>(projection.length);
        for (String column : projection) {
            if (!remove.contains(column)) result.add(column);
        }
        return result.toArray(new String[0]);
    }

    private int source(int layoutIndex) {
        if ((layoutIndex < 0) || (layoutIndex >= mSourceIndex.length)) {
            throw new IllegalArgumentException("column index " + layoutIndex
                    + " outside layout of " + mLayout.length + " columns");
        }
        return mSourceIndex[layoutIndex];
    }

    @Override
    public int getColumnCount() {
        return mLayout.length;
    }

    @Override
    public String[] getColumnNames() {
        return mLayout.clone();
    }

    @Override
    public String getColumnName(int columnIndex) {
        source(columnIndex);
        return mLayout[columnIndex];
    }

    @Override
    public int getColumnIndex(String columnName) {
        for (int i = 0; i < mLayout.length; i++) {
            if (mLayout[i].equals(columnName)) return i;
        }
        return -1;
    }

    @Override
    public int getColumnIndexOrThrow(String columnName) {
        int index = getColumnIndex(columnName);
        if (index < 0) throw new IllegalArgumentException("column '" + columnName + "' does not exist");
        return index;
    }

    @Override
    public boolean isNull(int columnIndex) {
        int s = source(columnIndex);
        return (s < 0) || super.isNull(s);
    }

    @Override
    public int getType(int columnIndex) {
        int s = source(columnIndex);
        return (s < 0) ? FIELD_TYPE_NULL : super.getType(s);
    }

    @Override
    public long getLong(int columnIndex) {
        int s = source(columnIndex);
        return (s < 0) ? 0L : super.getLong(s);
    }

    @Override
    public int getInt(int columnIndex) {
        int s = source(columnIndex);
        return (s < 0) ? 0 : super.getInt(s);
    }

    @Override
    public double getDouble(int columnIndex) {
        int s = source(columnIndex);
        return (s < 0) ? 0.0 : super.getDouble(s);
    }

    @Override
    public String getString(int columnIndex) {
        int s = source(columnIndex);
        return (s < 0) ? null : super.getString(s);
    }
}
