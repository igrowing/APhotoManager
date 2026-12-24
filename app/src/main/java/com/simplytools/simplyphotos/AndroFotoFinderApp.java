/*
 * Copyright (c) 2015-2020 by k3b.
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
 
package com.simplytools.simplyphotos;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.annotation.NonNull;
import android.util.Log;
import android.widget.Toast;

import org.osmdroid.api.IMapView;
import org.osmdroid.config.Configuration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;

import com.simplytools.simplyphotos.lib.LibGlobal;
import com.simplytools.simplyphotos.android.GuiUtil;
import com.simplytools.simplyphotos.imagedetail.HugeImageLoader;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.queries.FotoSqlBase;
import com.simplytools.simplyphotos.queries.GlobalMediaContentObserver;
import com.simplytools.simplyphotos.queries.IMediaRepositoryApi;
import com.simplytools.simplyphotos.queries.MediaContent2DBUpdateService;
import com.simplytools.simplyphotos.queries.MediaContentproviderRepository;
import com.simplytools.simplyphotos.queries.MediaContentproviderRepositoryImpl;
import com.simplytools.simplyphotos.queries.MediaDBRepository;
import com.simplytools.simplyphotos.queries.MergedMediaRepository;
import com.simplytools.simplyphotos.android.osmdroid.forge.MapsForgeSupport;
import com.simplytools.simplyphotos.android.util.LogCat;
import com.simplytools.simplyphotos.android.util.PhotoChangeNotifyer;
import com.simplytools.simplyphotos.android.util.StorageAccess;
import com.simplytools.simplyphotos.android.widget.ActivityWithCallContext;
import com.simplytools.simplyphotos.android.widget.LocalizedActivity;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.PhotoAutoprocessingDto;
import com.simplytools.simplyphotos.lib.media.ExifInterface;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesImageReader;
import com.simplytools.simplyphotos.lib.zip.ZipConfigRepository;
import uk.co.senab.photoview.PhotoViewAttacher;
import uk.co.senab.photoview.gestures.CupcakeGestureDetector;

// import com.squareup.leakcanary.LeakCanary;
// import com.squareup.leakcanary.RefWatcher;

/**
 * Created by k3b on 14.07.2015.
 */
public class AndroFotoFinderApp extends Application {
    private static String fileNamePrefix = "androFotofinder.logcat-";

    public static MediaContent2DBUpdateService getMediaContent2DbUpdateService() {
        return MediaContent2DBUpdateService.instance;
    }

    private LogCat mCrashSaveToFile = null;


    public static final String LINK_URL_SQL = "https://github.com/k3b/APhotoManager/wiki/intentapi#sql";
    public static final String LINK_URL_ZIP_CONFIG = "https://github.com/k3b/APhotoManager/wiki/Backup-to-zip#TechnicalDetails";
    public static final String LINK_URL_CSV = "https://github.com/k3b/APhotoManager/wiki/Backup-to-zip#csv";
    public static final String LINK_URL_AUTOPROCESSING = "https://github.com/k3b/APhotoManager/wiki/AutoProcessing#TechnicalDetails";

    public static String getGetTeaserText(Context context, String linkUrlForDetails) {
        final String result = context.getString(R.string.bookmark_file_comment_format,
                context.getString(R.string.app_name),
                GuiUtil.getAppVersionName(context),
                new Date().toString());
        if (linkUrlForDetails != null)
            return result.replace(LINK_URL_SQL, linkUrlForDetails);
        return result;
    }

    /**
     * Populate the local media db from MediaStore when it is still empty and storage
     * access has been granted.
     *
     * @return true if the copy is being filled in the background, so the caller has to wait with
     *         {@link MediaContent2DBUpdateService#whenRebuilt} and then reload.
     *         On a fresh install the gallery is opened before
     *         the permission dialog is answered, so it used to stay empty until the
     *         app was restarted.
     */
    public static boolean ensureMediaDbRebuilt(Context context) {
        if (!Global.useAo10MediaImageDbReplacement) return false;
        if (MediaContent2DBUpdateService.instance == null) return false;
        if (!StorageAccess.isGranted(context)) return false;
        // first: the count below would wait for the running rebuild
        if (MediaContent2DBUpdateService.instance.isRebuilding()) return true;
        if (FotoSql.getCount(new QueryParameter().addWhere("1 = 1")) != 0) return false;

        MediaContent2DBUpdateService.instance.rebuildInBackground(null);
        return true;
    }

    public static void setMediaImageDbReplacement(Context context, boolean useMediaImageDbReplacement) {
        final IMediaRepositoryApi oldMediaDBApi = FotoSql.getMediaDBApi();
        if ((oldMediaDBApi == null) || (Global.useAo10MediaImageDbReplacement != useMediaImageDbReplacement)) {

            // menu must be recreated
            LocalizedActivity.setMustRecreate();

            Global.useAo10MediaImageDbReplacement = useMediaImageDbReplacement;

            final MediaContentproviderRepository mediaContentproviderRepository = new MediaContentproviderRepository(context);

            if (Global.useAo10MediaImageDbReplacement) {
                final SQLiteDatabase writableDatabase = DatabaseHelper.getWritableDatabase(context);
                final MediaDBRepository mediaDBRepository = new MediaDBRepository(writableDatabase);
                FotoSql.setMediaDBApi(new MergedMediaRepository(mediaDBRepository, mediaContentproviderRepository));

                MediaContent2DBUpdateService.instance = new MediaContent2DBUpdateService(context, writableDatabase);

                if (FotoSql.getCount(new QueryParameter().addWhere("1 = 1")) == 0) {
                    // database is empty; reload from Contentprovider.
                    // Only when we may actually read media: Application.onCreate runs before
                    // any permission dialog, and a rebuild at that moment sees an empty
                    // provider (or a rejected query), leaving the gallery permanently blank.
                    if (StorageAccess.isGranted(context)) {
                        MediaContent2DBUpdateService.instance.rebuild(context, null);
                    } else {
                        Log.i(Global.LOG_CONTEXT, "media db rebuild deferred: no storage access yet");
                    }
                }

                PhotoChangeNotifyer.registerContentObserver(context, GlobalMediaContentObserver.getInstance(context));

            } else {
                PhotoChangeNotifyer.unregisterContentObserver(context, GlobalMediaContentObserver.getInstance(context));
                if ((oldMediaDBApi != null) && (MediaContent2DBUpdateService.instance != null)) {
                    // switching from mediaImageDbReplacement to Contentprovider
                    MediaContent2DBUpdateService.instance.clearMediaCopy();
                }
                FotoSql.setMediaDBApi(mediaContentproviderRepository);
                MediaContent2DBUpdateService.instance = null;
            }
        }
    }

    /*
        private RefWatcher refWatcher;

        public static RefWatcher getRefWatcher(Context context) {
            AndroFotoFinderApp application = (AndroFotoFinderApp) context.getApplicationContext();
            return application.refWatcher;
        }

        @Override public void onCreate() {
            super.onCreate();
            LeakCanary.install(this);
        }
        */
    @Override public void onCreate() {
        // StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectAll().penaltyDialog().build());
        // StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().detectAll().penaltyDeath().build());
        FotoSqlBase.init();

        super.onCreate();

        LibGlobal.appName = getString(R.string.app_name);
        LibGlobal.appVersion = GuiUtil.getAppVersionName(this);

        Global.pickHistoryFile = getDatabasePath("pickHistory.geouri.txt");
        SettingsActivity.prefs2Global(this);

        // create sensible defaults for andorid-independant files from android string resources
        QueryParameter.sFileComment = getGetTeaserText(this, null);
        PhotoAutoprocessingDto.sFileComment = getGetTeaserText(this, LINK_URL_AUTOPROCESSING);
        ZipConfigRepository.sFileComment = "# " + getGetTeaserText(this, LINK_URL_ZIP_CONFIG);

        QueryParameter.sParserDefaultFrom = FotoSql.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE.toString();
        QueryParameter.sParserDefaultQueryTypeId = FotoSql.QUERY_TYPE_DEFAULT;
        QueryParameter.sParserDefaultSelect = new ArrayList<String>();
        Collections.addAll(QueryParameter.sParserDefaultSelect, FotoSql.DEFAULT_GALLERY_COLUMNS);
        mCrashSaveToFile = new LogCat(Global.LOG_CONTEXT, HugeImageLoader.LOG_TAG,
                PhotoViewAttacher.LOG_TAG, CupcakeGestureDetector.LOG_TAG,
                LibGlobal.LOG_TAG, ThumbNailUtils.LOG_TAG, IMapView.LOGTAG,
                ExifInterface.LOG_TAG, PhotoPropertiesImageReader.LOG_TAG,
                FotoSql.LOG_TAG,
                MediaDBRepository.LOG_TAG,
                MediaContentproviderRepositoryImpl.LOG_TAG) {

            @Override
            public void uncaughtException(Thread thread, Throwable ex) {
                Log.e(mTags[0], "\n\nUncaughtException. Last know Activity\n "
                        + ActivityWithCallContext.lastKnownCallContext + "\n");

                super.uncaughtException(thread, ex);
            }

            public void saveToFile(Activity activity) {
                final File logFile = getOutpuFile();
                String message = (logFile != null)
                        ? "saving errorlog ('LocCat') to " + logFile.getAbsolutePath()
                        : "Saving errorlog ('LocCat') is disabled. See Settings 'Diagnostics' for details";
                Log.e(Global.LOG_CONTEXT, message);
                final Context context = (activity != null) ? activity : AndroFotoFinderApp.this;
                Toast.makeText(context, message, Toast.LENGTH_LONG).show();

                saveLogCat(logFile, null, mTags);
            }

            private File getOutpuFile() {
                File logDirectory = Global.logCatDir;
                if (logDirectory == null) return null;

                // Datetime as part of the crash-log-filename
                // i.e. /mnt/sdcard/copy/log/androFotofinder.logcat-20160509-195217.txt

                File logFile = new File(logDirectory,
                        getLocalLogFileName(fileNamePrefix));

                // create log folder
                logDirectory.mkdirs();

                return logFile;
            }


        };

        ThumbNailUtils.init(this, null);

        // https://github.com/osmdroid/osmdroid/issues/366: the OpenStreetMap tile usage policy
        // bans apps that do not name themselves; the agent must name this app, not k3b's
        Configuration.getInstance().setUserAgentValue(getAppId() + " https://github.com/igrowing/APhotoManager");

        // #60: configure some of the mapsforge settings first
        MapsForgeSupport.createInstance(this);

        FotoSql.deleteMediaWithNullPath();

        Log.i(Global.LOG_CONTEXT, getAppId() + " created");
    }

    @NonNull
    private String getAppId() {
        return getString(R.string.app_name) + " " + GuiUtil.getAppVersionName(this);
    }

    @Override
    public void onTerminate() {
        Log.i(Global.LOG_CONTEXT, getAppId() + " terminated");
        if (mCrashSaveToFile != null) {
            mCrashSaveToFile.close();
        }
        mCrashSaveToFile = null;
        super.onTerminate();
    }

    public void saveToFile(Activity activity) {
        if (mCrashSaveToFile != null) {
            mCrashSaveToFile.saveToFile(activity);
        }
    }
    public void clear() {
        if (mCrashSaveToFile != null) {
            mCrashSaveToFile.clear();
        }
    }
}
