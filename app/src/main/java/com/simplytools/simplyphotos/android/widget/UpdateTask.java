/*
 * Copyright (c) 2017-2020 by k3b.
 *
 * This file is part of AndroFotoFinder / #APhotoManager.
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

import android.app.Activity;
import android.content.Context;
import android.util.Log;

import java.io.File;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.queries.IMediaRepositoryApi;
import com.simplytools.simplyphotos.android.util.AndroidFileCommands;
import com.simplytools.simplyphotos.android.util.LongTaskService;
import com.simplytools.simplyphotos.lib.io.IProgessListener;
import com.simplytools.simplyphotos.lib.io.PhotoAutoprocessingDto;
import com.simplytools.simplyphotos.lib.io.collections.SelectedFiles;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesDiffCopy;

/** update exif changes in asynch task mit chow dialog */
public class UpdateTask extends AsyncTaskWithProgressDialog<SelectedFiles> implements IProgessListener {
    private static final String mDebugPrefix = "UpdateTaskAsync-";
    public static final int EXIF_RESULT_ID = 522;

    private PhotoPropertiesDiffCopy exifChanges;
    private final AndroidFileCommands cmd;

    private boolean move;
    private File destDirFolder;
    private PhotoAutoprocessingDto autoProccessData;
    private final Context mAppContext;
    /** keeps the app alive while the files are changed */
    private LongTaskService.Task mLongTask;

    public UpdateTask(int resIdDlgTitle, Activity ctx, AndroidFileCommands cmd,
                      PhotoPropertiesDiffCopy exifChanges) {
        this(resIdDlgTitle, ctx, cmd, exifChanges, true, null, null);
    }

    public UpdateTask(int resIdDlgTitle, Activity ctx, AndroidFileCommands cmd,
                      boolean move, File destDirFolder,
                      PhotoAutoprocessingDto autoProccessData) {
        this(resIdDlgTitle, ctx, cmd, null, move, destDirFolder, autoProccessData);
    }

    private UpdateTask(int resIdDlgTitle, Activity ctx, AndroidFileCommands cmd,
                       PhotoPropertiesDiffCopy exifChanges,
                       boolean move, File destDirFolder,
                       PhotoAutoprocessingDto autoProccessData) {
        super(ctx, resIdDlgTitle);
        this.mAppContext = ctx.getApplicationContext();
        this.exifChanges = exifChanges;
        this.cmd = cmd;
        this.move = move;
        this.autoProccessData = autoProccessData;
        this.destDirFolder = destDirFolder;
    }

    @Override
    protected Integer doInBackground(SelectedFiles... params) {
        publishProgress("...");
        mLongTask = LongTaskService.begin(mAppContext, R.string.long_task_update);
        try {
            return update(params[0]);
        } finally {
            mLongTask.end();
        }
    }

    private int update(SelectedFiles items) {
        int result = 0;
        if (exifChanges != null) {

            if (true) {
                result = cmd.applyExifChanges(move, exifChanges, items, null);
            } else {
                // disabled: does not work because of overlapping transactions
                IMediaRepositoryApi api = FotoSql.getMediaDBApi();
                try {
                    api.beginTransaction();
                    result = cmd.applyExifChanges(true, exifChanges, items, null);
                    api.setTransactionSuccessful();
                } finally {
                    api.endTransaction();
                }
            }
        } else {
            result = cmd.moveOrCopyFilesTo(move, items, destDirFolder, autoProccessData, this);
        }
        return result;
    }

    @Override
    protected void onPostExecute(Integer itemCount) {
        if (Global.debugEnabled) {
            Log.d(Global.LOG_CONTEXT, mDebugPrefix + " onPostExecute " + itemCount);
        }
        Activity parent = this.getActivity();
        super.onPostExecute(itemCount);
        if (parent != null) {
            parent.setResult(EXIF_RESULT_ID, parent.getIntent());
            parent.finish();
        }
    }

    @Override
    public void destroy() {
        if (exifChanges != null) exifChanges.close();
        exifChanges = null;
        super.destroy();
    }

    public boolean isEmpty() {
        return (exifChanges == null);
    }

    /**
     * called every time when command makes some little progress. Can be mapped to async progress-bar
     *
     * @param itemcount
     * @param total
     * @param message
     */
    @Override
    public boolean onProgress(int itemcount, int total, String message) {
        publishProgress(itemcount, total, message);
        mLongTask.setProgress(itemcount, total);
        return !isCancelled() && !mLongTask.isCancelled();
    }
}

