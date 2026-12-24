/*
 * Copyright (c) 2015-2019 by k3b.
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
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceCategory;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.widget.Toast;

import java.io.File;

import com.simplytools.simplyphotos.autotag.AutoTagDb;
import com.simplytools.simplyphotos.autotag.AutoTagJobService;
import com.simplytools.simplyphotos.autotag.AutoTagger;
import com.simplytools.simplyphotos.lib.LibGlobal;
import com.simplytools.simplyphotos.imagedetail.HugeImageLoader;
import com.simplytools.simplyphotos.android.util.PhotoPropertiesMediaFilesScanner;
import com.simplytools.simplyphotos.android.util.PhotoPropertiesMediaFilesScannerExifInterface;
import com.simplytools.simplyphotos.android.util.PhotoPropertiesMediaFilesScannerImageMetaReader;
import com.simplytools.simplyphotos.android.util.UserTheme;
import com.simplytools.simplyphotos.android.widget.ActivityWithCallContext;
import com.simplytools.simplyphotos.android.widget.LocalizedActivity;
import com.simplytools.simplyphotos.lib.tagDB.TagRepository;
import com.simplytools.simplyphotos.queries.MediaContent2DBUpdateService;
import de.k3b.zip.LibZipGlobal;
import io.github.lonamiwebs.stringlate.utilities.Api;
import uk.co.senab.photoview.PhotoViewAttacher;
import uk.co.senab.photoview.log.LogManager;

public class SettingsActivity extends PreferenceActivity {
    private static final long AUTO_TAG_PROGRESS_MILLIS = 2000;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private boolean mResumed = false;

    private static final String PREF_KEY_USE_MEDIA_IMAGE_DB_REPLACEMENT = "useMediaImageDbReplacement";
    private static Boolean sOldEnableNonStandardIptcMediaScanner = null;
    private SharedPreferences prefsInstance = null;
    private ListPreference defaultLocalePreference;  // #21: Support to change locale at runtime
    private ListPreference themePreference;  // #21: Support to change locale at runtime

    private int INSTALL_REQUEST_CODE = 1927;

    public static void global2Prefs(Context context) {
        fixDefaults(context, null, null);

        SharedPreferences prefsInstance = PreferenceManager
                .getDefaultSharedPreferences(context);

        SharedPreferences.Editor prefs = prefsInstance.edit();
        prefs.putBoolean("debugEnabled", Global.debugEnabled);
        prefs.putBoolean("debugEnabledViewItem", Global.debugEnabledViewItem);
        prefs.putBoolean("debugEnabledSql", Global.debugEnabledSql);
        prefs.putBoolean("debugEnabledMap", Global.debugEnabledMap);
        prefs.putBoolean("debugEnabledZip", LibZipGlobal.debugEnabled);

        prefs.putBoolean("debugEnabledMemory", Global.debugEnabledMemory);

        prefs.putBoolean("debugEnabledJpgMetaIo", LibGlobal.debugEnabledJpgMetaIo);
        prefs.putBoolean("debugEnabledJpg", LibGlobal.debugEnabledJpg);

        prefs.putBoolean("datePickerUseDecade", LibGlobal.datePickerUseDecade);

        /** #100: true: private images get the extension ".jpg-p" which hides them from other gallery-apps and image pickers.  */
        prefs.putBoolean("renamePrivateJpg", LibGlobal.renamePrivateJpg);

        // #26
        prefs.putBoolean("initialImageDetailResolutionHigh", Global.initialImageDetailResolutionHigh);

        prefs.putBoolean("debugEnableLibs", PhotoViewAttacher.DEBUG);

        prefs.putBoolean("clearSelectionAfterCommand", Global.clearSelectionAfterCommand);
        prefs.putBoolean("showVideos", Global.showVideos);
        prefs.putBoolean("autoTag", Global.autoTag);
        prefs.putBoolean("autoTagOnlyCharging", Global.autoTagOnlyCharging);
        prefs.putBoolean("xmp_file_schema_long", LibGlobal.preferLongXmpFormat);

        prefs.putBoolean("mapsForgeEnabled", Global.mapsForgeEnabled);
        if (Global.allow_emulate_ao10) {
            prefs.putBoolean(PREF_KEY_USE_MEDIA_IMAGE_DB_REPLACEMENT, Global.useAo10MediaImageDbReplacement);
        }

        prefs.putBoolean("locked", Global.locked);
        prefs.putString("passwordHash", Global.passwordHash);

        prefs.putString("imageDetailThumbnailIfBiggerThan", "" + Global.imageDetailThumbnailIfBiggerThan);
        prefs.putString("maxSelectionMarkersInMap", "" + Global.maxSelectionMarkersInMap);
        prefs.putString("slideshowIntervalInMilliSecs", "" + Global.slideshowIntervalInMilliSecs);
        prefs.putString("actionBarHideTimeInMilliSecs", "" + Global.actionBarHideTimeInMilliSecs);
        prefs.putString("gridCellSpacing", "" + Global.gridCellSpacing);
        prefs.putString("pickHistoryMax", "" + Global.pickHistoryMax);

        prefs.putString("reportDir", (Global.reportDir != null) ? Global.reportDir.getAbsolutePath() : null);
        prefs.putString("logCatDir", (Global.logCatDir != null) ? Global.logCatDir.getAbsolutePath() : null);
        prefs.putString("thumbCacheRoot", (Global.thumbCacheRoot != null) ? Global.thumbCacheRoot.getAbsolutePath() : null);
        prefs.putString("mapsForgeDir", (Global.mapsForgeDir != null) ? Global.mapsForgeDir.getAbsolutePath() : null);

        prefs.putString("pickHistoryFile", (Global.pickHistoryFile != null) ? Global.pickHistoryFile.getAbsolutePath() : null);

        prefs.putString("mediaUpdateStrategy", LibGlobal.mediaUpdateStrategy);

        prefs.apply();

    }

    public static void prefs2Global(Context context) {
        File previousCacheRoot = Global.thumbCacheRoot;
        File previousMapsForgeDir = Global.mapsForgeDir;

        final SharedPreferences prefs = PreferenceManager
                .getDefaultSharedPreferences(context.getApplicationContext());
        Global.debugEnabled                     = getPref(prefs, "debugEnabled", Global.debugEnabled);
        LibGlobal.debugEnabled = Global.debugEnabled;

        Global.debugEnabledViewItem             = getPref(prefs, "debugEnabledViewItem", Global.debugEnabledViewItem);
        Global.debugEnabledSql                  = getPref(prefs, "debugEnabledSql", Global.debugEnabledSql);

        Global.debugEnabledMap                  = getPref(prefs, "debugEnabledMap", Global.debugEnabledMap);

        LibZipGlobal.debugEnabled               = getPref(prefs, "debugEnabledZip", LibZipGlobal.debugEnabled);

        Global.debugEnabledMemory               = getPref(prefs, "debugEnabledMemory", Global.debugEnabledMemory);

        LibGlobal.datePickerUseDecade           = getPref(prefs, "datePickerUseDecade", LibGlobal.datePickerUseDecade);

        Global.locked                           = getPref(prefs, "locked", Global.locked);
        Global.passwordHash                     = getPref(prefs, "passwordHash", Global.passwordHash);

        LibGlobal.debugEnabledJpg = getPref(prefs, "debugEnabledJpg", LibGlobal.debugEnabledJpg);
        LibGlobal.debugEnabledJpgMetaIo     = getPref(prefs, "debugEnabledJpgMetaIo", LibGlobal.debugEnabledJpgMetaIo);

        /** #100: true: private images get the extension ".jpg-p" which hides them from other gallery-apps and image pickers.  */
        LibGlobal.renamePrivateJpg          = getPref(prefs, "renamePrivateJpg", LibGlobal.renamePrivateJpg);

        // one setting for several 3d party debug-flags
        boolean debug3rdParty                   = getPref(prefs, "debugEnableLibs", PhotoViewAttacher.DEBUG);

        PhotoViewAttacher.DEBUG                 = debug3rdParty;
        HugeImageLoader.DEBUG                   = debug3rdParty;
        ThumbNailUtils.DEBUG = debug3rdParty;
        LogManager.setDebugEnabled(debug3rdParty);
        com.nostra13.universalimageloader.utils.L.writeDebugLogs(debug3rdParty);
        com.nostra13.universalimageloader.utils.L.writeLogs(debug3rdParty);

        // details osmdroid debugging only if Global.debugEnabledMap && debug3rdParty
        // OpenStreetMapTileProviderConstants.DEBUG_TILE_PROVIDERS = Global.debugEnabledMap && debug3rdParty;
        // OpenStreetMapTileProviderConstants.DEBUGMODE = Global.debugEnabledMap && debug3rdParty;

        // #26
        Global.initialImageDetailResolutionHigh = getPref(prefs, "initialImageDetailResolutionHigh", Global.initialImageDetailResolutionHigh);

        Global.clearSelectionAfterCommand       = getPref(prefs, "clearSelectionAfterCommand", Global.clearSelectionAfterCommand);
        Global.showVideos                       = getPref(prefs, "showVideos", Global.showVideos);
        Global.autoTag                          = getPref(prefs, "autoTag", Global.autoTag);
        Global.autoTagOnlyCharging              = getPref(prefs, "autoTagOnlyCharging", Global.autoTagOnlyCharging);
        LibGlobal.preferLongXmpFormat       = getPref(prefs, "xmp_file_schema_long", LibGlobal.preferLongXmpFormat);

        Global.mapsForgeEnabled                 = getPref(prefs, "mapsForgeEnabled", Global.mapsForgeEnabled);

        boolean useAo10MediaImageDbReplacement = Global.useAo10MediaImageDbReplacement;
        if (Global.allow_emulate_ao10) {
            useAo10MediaImageDbReplacement = getPref(prefs, PREF_KEY_USE_MEDIA_IMAGE_DB_REPLACEMENT, Global.useAo10MediaImageDbReplacement);
        }
        AndroFotoFinderApp.setMediaImageDbReplacement(context.getApplicationContext(), useAo10MediaImageDbReplacement);
        AutoTagJobService.update(context.getApplicationContext());

        Global.imageDetailThumbnailIfBiggerThan = getPref(prefs, "imageDetailThumbnailIfBiggerThan"     , Global.imageDetailThumbnailIfBiggerThan);

        Global.maxSelectionMarkersInMap         = getPref(prefs, "maxSelectionMarkersInMap"     , Global.maxSelectionMarkersInMap);
        Global.slideshowIntervalInMilliSecs = getPref(prefs, "slideshowIntervalInMilliSecs", Global.slideshowIntervalInMilliSecs);
        Global.actionBarHideTimeInMilliSecs     = getPref(prefs, "actionBarHideTimeInMilliSecs" , Global.actionBarHideTimeInMilliSecs);
        Global.gridCellSpacing                  = getPref(prefs, "gridCellSpacing", Global.gridCellSpacing);
        Global.pickHistoryMax = getPref(prefs, "pickHistoryMax"               , Global.pickHistoryMax);

        Global.reportDir                        = getPref(prefs, "reportDir", Global.reportDir);
        LibGlobal.zipFileDir                    = Global.reportDir;

        Global.logCatDir                        = getPref(prefs, "logCatDir", Global.logCatDir);

        Global.thumbCacheRoot                   = getPref(prefs, "thumbCacheRoot", Global.thumbCacheRoot);
        Global.mapsForgeDir                     = getPref(prefs, "mapsForgeDir", Global.mapsForgeDir);

        Global.pickHistoryFile                  = getPref(prefs, "pickHistoryFile", Global.pickHistoryFile);

        LibGlobal.mediaUpdateStrategy       = getPref(prefs, "mediaUpdateStrategy", LibGlobal.mediaUpdateStrategy);

        /*
        // bool
        debugEnabled
        debugEnabledViewItem
        debugEnabledSql
        debugEnabledMemory
        initialImageDetailResolutionHigh
        clearSelectionAfterCommand

        // int
        maxSelectionMarkersInMap
        slideshowIntervalInMilliSecs
        actionBarHideTimeInMilliSecs

        // file
        reportDir
        logCatDir

        */

        fixDefaults(context, previousCacheRoot, previousMapsForgeDir);
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        LocalizedActivity.fixThemeAndLocale(this);    // #21: Support to change locale at runtime
        super.onCreate(savedInstanceState);
        LocalizedActivity.fixTitle(this);

        if (Global.debugEnabled) {
            // todo create junit integration tests with arabic locale from this.
            StringFormatResourceTests.test(this);
        }

        final Intent intent = getIntent();
        if (Global.debugEnabled && (intent != null)) {
            Log.d(Global.LOG_CONTEXT, "SettingsActivity onCreate " + intent.toUri(Intent.URI_INTENT_SCHEME));
        }

        this.addPreferencesFromResource(R.xml.preferences);

        initRebuildMediaDb();
        initAutoTag();
        prefsInstance = PreferenceManager
                .getDefaultSharedPreferences(this);
        global2Prefs(this.getApplication());

        // #21: Support to change locale at runtime
        defaultLocalePreference =
                (ListPreference) findPreference(Global.PREF_KEY_USER_LOCALE);
        defaultLocalePreference.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                setLanguage((String) newValue);
                LocalizedActivity.recreate(SettingsActivity.this);
                return true; // change is allowed
            }
        });

        themePreference = (ListPreference) findPreference(UserTheme.PREF_KEY_USER_THEME);
        themePreference.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                setUserTheme((String) newValue);
                LocalizedActivity.recreate(SettingsActivity.this);
                return true; // change is allowed
            }
        });

        // #21: Support to change locale at runtime
        updateSummary();
    }

    @Override
    public void onPause() {
        mResumed = false;
        mHandler.removeCallbacks(mShowAutoTagProgress);
        prefs2Global(this);
        super.onPause();
    }

    private static void fixDefaults(Context context, File previousCacheRoot, File previousMapsForgeDir) {
        boolean mustSave = false;

        // default: a litte bit more than screen size
        if ((Global.imageDetailThumbnailIfBiggerThan < 0) && (context instanceof Activity)) {
            Display display = ((Activity) context).getWindowManager().getDefaultDisplay();
            Point size = new Point();
            display.getSize(size);
            Global.imageDetailThumbnailIfBiggerThan = (int) (1.2 * Math.max(size.x, size.y));
            mustSave = true;
        }

        if (!isValidThumbDir(Global.thumbCacheRoot)) {
            File defaultThumbRoot = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), ".thumbCache");
            if (!isValidThumbDir(defaultThumbRoot)) {
                defaultThumbRoot = context.getDir(".thumbCache", MODE_PRIVATE);
                isValidThumbDir(defaultThumbRoot);
            }

            Global.thumbCacheRoot = defaultThumbRoot;
            mustSave = true;
        }

        if (Global.mapsForgeDir == null) // || (!previousMapsForgeDir.exists()))
        {
            File externalStorageDirectory = Environment.getExternalStorageDirectory();
            if (externalStorageDirectory == null) externalStorageDirectory = Environment.getDataDirectory();
            Global.mapsForgeDir = new File(externalStorageDirectory, "osmdroid");
            mustSave = true;
        }

        if (mustSave) {
            global2Prefs(context);
        }
        if ((previousCacheRoot != null) && (!previousCacheRoot.equals(Global.thumbCacheRoot))) {
            ThumbNailUtils.init(context, previousCacheRoot);
        }
        TagRepository.setInstance(Global.reportDir);
        LibGlobal.zipFileDir                    = Global.reportDir;

        // true if first run or change
        if ((sOldEnableNonStandardIptcMediaScanner == null) || (sOldEnableNonStandardIptcMediaScanner.booleanValue() != Global.Media.enableIptcMediaScanner)) {
            PhotoPropertiesMediaFilesScanner.setInstance((Global.Media.enableIptcMediaScanner) ? new PhotoPropertiesMediaFilesScannerImageMetaReader(context) : new PhotoPropertiesMediaFilesScannerExifInterface(context));
            sOldEnableNonStandardIptcMediaScanner = Global.Media.enableIptcMediaScanner;
        }
    }

    private static boolean isValidThumbDir(File thumbCacheRoot) {
        if (thumbCacheRoot == null) return false;

        File parent = thumbCacheRoot.getParentFile();
        if ((parent != null) && (parent.exists())) {
            thumbCacheRoot.mkdirs();
            return thumbCacheRoot.canWrite();
        }
        return false;
    }

    /** load File preference from SharedPreferences */
    private static File getPref(SharedPreferences prefs, String key, File defaultValue) {
        String value         = prefs.getString(key, null);
        if (isNullOrEmpty(value)) return defaultValue;

        return new File(value);
    }

    /** load value from SharedPreferences */
    private static String getPref(SharedPreferences prefs, String key, String defaultValue) {
        String value = prefs.getString(key, defaultValue);
        if (isNullOrEmpty(value)) return defaultValue;
        return value;
    }

    /** load value from SharedPreferences */
    private static int getPref(SharedPreferences prefs, String key, int defaultValue) {
        String value         = prefs.getString(key, null);
        if (isNullOrEmpty(value)) return defaultValue;

        // #73 fix NumberFormatException
        try {
            return Integer.valueOf(value);
        } catch (Exception ex) {
            Log.i(Global.LOG_CONTEXT, "SettingsActivity.getPref(key=" + key
                    +"): " + value+
                    " => " + ex.getMessage(),ex);
        }
        return defaultValue;
    }

    private static boolean isNullOrEmpty(String value) {
        return (value == null) || (value.trim().length() == 0);
    }

    /** load value from SharedPreferences */
    private static boolean getPref(SharedPreferences prefs, String key, boolean defaultValue) {
        return prefs.getBoolean(key, defaultValue);
    }

    public static void showActivity(Activity parent) {
        Intent intent = new Intent(parent, SettingsActivity.class);
        parent.startActivity(intent);
    }
	
	// #21: Support to change locale at runtime
    // This is used to show the status of some preference in the description
    private void updateSummary() {
        final String languageKey = prefsInstance.getString(Global.PREF_KEY_USER_LOCALE, "");
        setLanguage(languageKey);

        setUserTheme(UserTheme.getThemeKey(this));
    }

    private void setUserTheme(String newValue) {
        if (setPrefSummayFromKey(newValue, this.themePreference, R.array.pref_themes_names)) {
            LocalizedActivity.setMustRecreate();
        }
    }

    // #21: Support to change locale at runtime
    private void setLanguage(String languageKey) {
        setPrefSummayFromKey(languageKey, defaultLocalePreference, R.array.pref_locale_names);
    }

    /**
     * @return true if existing listPreference.summary was modified
     */
    private boolean setPrefSummayFromKey(String key, ListPreference listPreference, int arrayResourceId) {
        int index = listPreference.findIndexOfValue(key);
        String summary = "";

        if (index >= 0) {
            String[] names = this.getResources().getStringArray(arrayResourceId);
            if (index < names.length) {
                summary = names[index];
            }
        }

        CharSequence oldSummary = listPreference.getSummary();
        listPreference.setSummary(summary);
        return ((oldSummary != null) && (oldSummary.length() > 0)
                && (summary != null) && !summary.contentEquals(oldSummary));
    }

    private void initAutoTag() {
        if (!AutoTagger.isSupported()) {
            PreferenceCategory autoTag = (PreferenceCategory) findPreference("pref_category_auto_tag");
            if (autoTag != null) getPreferenceScreen().removePreference(autoTag);
            return;
        }
        // at once, so the status shows what the change does
        Preference.OnPreferenceChangeListener onChange = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                if ("autoTag".equals(preference.getKey())) {
                    Global.autoTag = (Boolean) newValue;
                } else {
                    Global.autoTagOnlyCharging = (Boolean) newValue;
                }
                AutoTagJobService.update(getApplicationContext());
                return true;
            }
        };
        findPreference("autoTag").setOnPreferenceChangeListener(onChange);
        findPreference("autoTagOnlyCharging").setOnPreferenceChangeListener(onChange);
        // can only be tapped while the battery settings stop the scan
        findPreference("autoTagStatus").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                AutoTagger.forgetFrozen(getApplicationContext());
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
                return true;
            }
        });
    }

    private static int getStateText(AutoTagger.State state) {
        switch (state) {
            case COMPLETE: return R.string.auto_tag_complete;
            case SCANNING: return R.string.auto_tag_scanning;
            case FAILED: return R.string.auto_tag_failed;
            case BLOCKED: return R.string.auto_tag_blocked;
            case WAITS_FOR_CHARGER: return R.string.auto_tag_waits_for_charger;
            case WAITS_FOR_COOLING: return R.string.auto_tag_waits_for_cooling;
            default: return R.string.auto_tag_continues_soon;
        }
    }

    /** shows how far the scan is, as long as the settings are visible */
    private final Runnable mShowAutoTagProgress = new Runnable() {
        @Override
        public void run() {
            final Preference status = findPreference("autoTagStatus");
            if (status == null) return;
            AutoTagger.loadProgress(getApplicationContext(), new AutoTagger.ProgressListener() {
                @Override
                public void onProgressLoaded(AutoTagDb.Progress progress, AutoTagger.State state) {
                    if (!mResumed) return;
                    String scanned = getString(R.string.auto_tag_scanned,
                            progress.photos - progress.pending, progress.photos);
                    status.setSelectable(state == AutoTagger.State.BLOCKED);
                    // switched off: it neither works nor waits
                    status.setSummary(status.isEnabled() ? scanned + " " + getString(getStateText(state)) : scanned);
                    // e.g. the scan was just switched on, or the phone has cooled down
                    if ((state == AutoTagger.State.CONTINUES_SOON) || (state == AutoTagger.State.BLOCKED)) {
                        AutoTagger.scanWhileOpen(getApplicationContext());
                    }
                    mHandler.postDelayed(mShowAutoTagProgress, AUTO_TAG_PROGRESS_MILLIS);
                }
            });
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        mResumed = true;
        mShowAutoTagProgress.run();
    }

    private void initRebuildMediaDb() {
        if (AndroFotoFinderApp.getMediaContent2DbUpdateService() == null) {
            // the gallery reads MediaStore directly: there is no local copy to rebuild
            PreferenceCategory maintenance = (PreferenceCategory) findPreference("pref_category_maintenance");
            if (maintenance != null) getPreferenceScreen().removePreference(maintenance);
            return;
        }
        Preference rebuild = findPreference("rebuildMediaDb");
        if (rebuild != null) {
            rebuild.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    confirmRebuildMediaDb();
                    return true;
                }
            });
        }
    }

    /** a rebuild erases data only this app keeps (tags, ratings, ...): ask first */
    private void confirmRebuildMediaDb() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_rebuild_media_db_title)
                .setMessage(R.string.settings_rebuild_media_db_warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.settings_rebuild_media_db_confirm, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        MediaContent2DBUpdateService service = AndroFotoFinderApp.getMediaContent2DbUpdateService();
                        if (service == null) return;
                        Log.i(Global.LOG_CONTEXT, "SettingsActivity: media db rebuild confirmed");
                        Toast.makeText(SettingsActivity.this, R.string.load_db_started, Toast.LENGTH_SHORT).show();
                        service.rebuildInBackground(null);
                    }
                })
                .show();
    }

    private void onDebugClearLogCat() {
        ((AndroFotoFinderApp) getApplication()).clear();
        Toast.makeText(this, R.string.settings_debug_clear_title, Toast.LENGTH_SHORT).show();
        Log.e(Global.LOG_CONTEXT, "SettingsActivity-ClearLogCat()");
    }

    private void onDebugSaveLogCat() {
        Log.e(Global.LOG_CONTEXT, "SettingsActivity-SaveLogCat(): " + ActivityWithCallContext.readCallContext(getIntent()));
        ((AndroFotoFinderApp) getApplication()).saveToFile(this);
    }

    private void onTranslate() {
        if (!Api.isInstalled(this)) {
            // either ask or catch ActivityNotFoundException

            if (Api.canInstall(this)) {
                // either ask or catch ActivityNotFoundException
                final AlertDialog.Builder builder = new AlertDialog.Builder(this);

                builder.setTitle(R.string.settings_translate_title);
                builder.setMessage(R.string.message_translate_not_installed)
                        .setCancelable(false)
                        .setPositiveButton(android.R.string.yes,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(
                                            final DialogInterface dialog,
                                            final int id) {
                                        Log.i(Global.LOG_CONTEXT, "SettingsActivity-Stringlate-start-install");
                                        Api.install(SettingsActivity.this, INSTALL_REQUEST_CODE);
                                    }
                                }
                        )
                        .setNegativeButton(android.R.string.no,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(
                                            final DialogInterface dialog,
                                            final int id) {
                                        dialog.cancel();
                                    }
                                }
                        );

                builder.create().show();
            } else { // neither stringlate nor f-droid-app-store installed
                Log.i(Global.LOG_CONTEXT, "SettingsActivity-Stringlate-install-appstore not found");
            }
        } else { // stringlate already installed
            translate();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == INSTALL_REQUEST_CODE) {
            if (Api.isInstalled(this)) {
                Log.i(Global.LOG_CONTEXT, "SettingsActivity-Stringlate-install-success");
                translate();
            } else {
                Log.i(Global.LOG_CONTEXT, "SettingsActivity-Stringlate-install-error or canceled");
            }
        }
    }

    private void translate() {
        Log.i(Global.LOG_CONTEXT, "SettingsActivity-Stringlate-install-success");
        Api.translate(this, "https://github.com/k3b/APhotoManager");
    }
}
