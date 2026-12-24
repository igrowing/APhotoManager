/*
 * Copyright (c) 2019 by k3b.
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

package com.simplytools.simplyphotos.backup;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import java.util.Date;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.android.util.LongTaskService;
import com.simplytools.simplyphotos.android.widget.ProgressableAsyncTask;
import com.simplytools.simplyphotos.lib.io.IProgessListener;
import com.simplytools.simplyphotos.lib.zip.IZipConfig;
import de.k3b.zip.LibZipGlobal;
import com.simplytools.simplyphotos.lib.zip.ZipConfigDto;
import de.k3b.zip.ZipStorage;

/**
 * Async ancapsulation of
 * {@link com.simplytools.simplyphotos.backup.Backup2ZipService}
 */
public class BackupAsyncTask extends ProgressableAsyncTask<IZipConfig> implements IProgessListener {

    private final String mDebugPrefix = "BackupAsyncTask ";
    private final Backup2ZipService service;
    private final Context mAppContext;
    /** keeps the app alive until the zip is complete */
    private LongTaskService.Task mLongTask;

    public BackupAsyncTask(Context context, ZipConfigDto mZipConfigData, ZipStorage zipStorage,
                           Date backupDate) {
        this.mAppContext = context.getApplicationContext();
        this.service = new Backup2ZipService(context.getApplicationContext(),
                mZipConfigData, zipStorage, backupDate, BackupOptions.ALL);
        // also without a visible activity: the notification shows the progress and may cancel
        this.service.setProgessListener(this);
    }

    @Override
    protected IZipConfig doInBackground(Object... voids) {
        mLongTask = LongTaskService.begin(mAppContext, R.string.backup_title);
        try {
            return this.service.execute();
        } catch (Exception ex) {
            Log.e(LibZipGlobal.LOG_TAG, mDebugPrefix + "backup failed", ex);
            return null;
        } finally {
            mLongTask.end();
            this.isActive.set(false);
        }
    }

    /** called on success */
    @Override
    protected void onPostExecute(IZipConfig zipConfig) {
        super.onPostExecute(zipConfig);
        if (activity != null) {
            if (LibZipGlobal.debugEnabled || Global.debugEnabled) {
                Log.d(LibZipGlobal.LOG_TAG, activity.getClass().getSimpleName() + ": " +
                        formatter.format(lastSize, lastSize)
                );
                Log.d(LibZipGlobal.LOG_TAG, activity.getClass().getSimpleName() + ": " +
                        activity.getText(R.string.backup_title) + " " +
                        zipConfig
                );
            }

            if (zipConfig != null) {
                finish(" onPostExecute ok ", Activity.RESULT_OK, null);
            } else {
                CharSequence lastError = (this.service != null) ? this.service.getLastError(LibZipGlobal.debugEnabled) : null;
                if (lastError == null) lastError = activity.getText(android.R.string.cancel);
                finish(" onPostExecute not ok ", Activity.RESULT_CANCELED, lastError);
            }
        } else {
            Toast.makeText(mAppContext, (zipConfig != null) ? R.string.backup_done : R.string.backup_failed,
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public boolean onProgress(int itemcount, int size, String message) {
        mLongTask.setProgress(itemcount, size);
        if (mLongTask.isCancelled()) cancel(false);
        boolean result = super.onProgress(itemcount, size, message);
        if (isCancelled()) {
            if (this.service != null) this.service.cancel();
        }
        return result;
    }
}
