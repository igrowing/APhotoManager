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
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.OperationCanceledException;
import android.util.Log;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.queries.FotoSql;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The fast-scroll label of every gallery row, formatted once so dragging costs no queries.
 *
 * <p>The labels are read in the background with an own cursor, because reading all rows takes
 * long in a big gallery, and longer while a sync writes to the database. All methods must be called
 * on the ui thread.</p>
 */
public class FastScrollLabelCache {
    /** one at a time: only the labels of the latest gallery content count */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mOnReady;

    /** null while they are read */
    private String[] mLabels = null;
    /** stops the running read, or null */
    private CancellationSignal mRunning = null;

    /** @param onReady is called on the ui thread when the labels of the last {@link #load} are there */
    public FastScrollLabelCache(Runnable onReady) {
        mOnReady = onReady;
    }

    /**
     * Forgets the labels and starts to read new ones.
     *
     * @param query what the gallery shows, in the same order
     */
    public void load(final Context context, final QueryParameter query, final int sortId) {
        clear();
        final CancellationSignal signal = new CancellationSignal();
        mRunning = signal;
        WORKER.execute(new Runnable() {
            @Override
            public void run() {
                final String[] labels = read(context, query, sortId, signal);
                if (labels == null) return;
                mUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (mRunning != signal) return;
                        mRunning = null;
                        mLabels = labels;
                        mOnReady.run();
                    }
                });
            }
        });
    }

    /**
     * @param count number of photos the gallery shows. Labels that were read when there were more
     *              or less photos belong to other rows and are not used.
     * @return label of row index, or null if it has none or the labels are not there yet
     */
    public String get(int index, int count) {
        if ((mLabels == null) || (mLabels.length != count)) return null;
        return ((index >= 0) && (index < count)) ? mLabels[index] : null;
    }

    /** forget the labels, e.g. when the fragment lets go of its cursor */
    public void clear() {
        if (mRunning != null) mRunning.cancel();
        mRunning = null;
        mLabels = null;
    }

    /** @return null if canceled or if the photos cannot be read */
    private static String[] read(Context context, QueryParameter query, int sortId, CancellationSignal signal) {
        if (signal.isCanceled()) return null;
        try (Cursor cursor = FotoSql.getMediaDBApi().createCursorForQuery(
                null, "fast scroll labels", query, null, signal)) {
            // the repository has logged why
            if (cursor == null) return null;
            String[] labels = new String[cursor.getCount()];
            for (int i = 0; (i < labels.length) && cursor.moveToNext(); i++) {
                if (signal.isCanceled()) return null;
                labels[i] = FastScrollLabel.format(context, cursor, sortId);
            }
            return labels;
        } catch (OperationCanceledException ex) {
            // the gallery shows something else by now
            return null;
        } catch (RuntimeException ex) {
            // the gallery still works: it shows the number of the photo instead
            Log.e(Global.LOG_CONTEXT, "cannot read the fast scroll labels: " + query.toSqlString(), ex);
            return null;
        }
    }
}
