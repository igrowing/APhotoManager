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
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import com.simplytools.simplyphotos.lib.LibGlobal;
import com.simplytools.simplyphotos.directory.DirectoryGui;
import com.simplytools.simplyphotos.gallery.cursor.GalleryCursorFragment;
import com.simplytools.simplyphotos.imagedetail.ImageDetailActivityViewPager;
import com.simplytools.simplyphotos.locationmap.GeoEditActivity;
import com.simplytools.simplyphotos.queries.AndroidAlbumUtils;
import com.simplytools.simplyphotos.queries.FotoViewerParameter;
import com.simplytools.simplyphotos.queries.MediaContent2DBUpdateService;
import com.simplytools.simplyphotos.queries.Queryable;
import com.simplytools.simplyphotos.android.util.GarbageCollector;
import com.simplytools.simplyphotos.android.util.IntentUtil;
import com.simplytools.simplyphotos.android.util.PhotoChangeNotifyer;
import com.simplytools.simplyphotos.android.util.StorageAccess;
import com.simplytools.simplyphotos.android.widget.AboutDialogPreference;
import com.simplytools.simplyphotos.android.widget.BaseQueryActivity;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.IDirectory;
import com.simplytools.simplyphotos.lib.io.collections.SelectedItems;

/**
 * Gallery: Show zeoro or more images in a grid optionally filtered by a
 * * base query plus
 * * sub query (either path or date or geo or tag or in-any)
 *
 * Use cases
 * * stand alone gallery (i.e. from file manager with intent-uri of image.jpg/virtual-album/directory)
 * * sub gallery drill down from other activity with intent containing file-uri/query-extra and/or filter-extra
 * * as picker for
 * * * ACTION_PICK uri=geo:... pick geo via image
 * * * ACTION_PICK pick image old android-2.1 api
 * * * ACTION_GET_CONTENT image new android-4.4 api
 */
public class FotoGalleryActivity extends BaseQueryActivity implements
        OnGalleryInteractionListener {
    /**
     * intent parameters supported by FotoGalleryActivity: EXTRA_...
     */

    // multi selection support
    private SelectedItems mSelectedItems = null;

    private Queryable mGalleryGui;
    /** Slideshow, Show on map and Sort at the bottom */
    private static final int REQUEST_SEARCH = 7401;

    private GalleryToolbar mToolbar = null;

    private DirectoryGui mDirGui;

    /**
     * shows a new instance of FotoGalleryActivity.
     * @param debugContext
     * @param context     calling activity
     * @param query       if != null set initial filter to new FotoGalleryActivity
     * @param requestCode if != 0 start for result. else start without result
     */
    public static void showActivity(String debugContext, Activity context, QueryParameter query, int requestCode) {
        Intent intent = new Intent(context, FotoGalleryActivity.class);

        AndroidAlbumUtils.saveFilterAndQuery(context, null, intent, null, null, query);

        IntentUtil.startActivity(debugContext, context, requestCode, intent);
    }

    /** true while the user still has to grant storage access. */
    private boolean mStorageAccessMissing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Global.debugMemory(mDebugPrefix, "onCreate");
        super.onCreate(savedInstanceState);
        final Intent intent = getIntent();

        // android 6+ needs runtime permissions and android 11+ needs "All files access".
        // Without this the gallery stays empty on android 10 and newer.
        mStorageAccessMissing = StorageAccess.requestIfNeeded(this);

        if (BuildConfig.DEBUG) {
            // not implemented yet
            LibGlobal.itpcWriteSupport = false;
        }
        if (Global.debugEnabled && (intent != null)) {
            Log.d(Global.LOG_CONTEXT, mDebugPrefix + "onCreate " + intent.toUri(Intent.URI_INTENT_SCHEME));
        }

        setContentView(R.layout.activity_gallery); // .gallery_activity);

        onCreateData(savedInstanceState);

        FragmentManager fragmentManager = getFragmentManager();
        mGalleryGui = (Queryable) fragmentManager.findFragmentById(R.id.galleryCursor);

        if (mGalleryGui instanceof GalleryCursorFragment) {
            this.mSelectedItems = ((GalleryCursorFragment) mGalleryGui).getSelectedItems();
        }

        // on tablet seperate dir navigator fragment
        mDirGui = (DirectoryGui) fragmentManager.findFragmentById(R.id.directoryFragment);

        if (FotoViewerParameter.galleryHasEmbeddedDirPicker) {
            if (mDirGui == null) {
                // on small screen/cellphone DirectoryGui is part of gallery
                mDirGui = (DirectoryGui) fragmentManager.findFragmentById(R.id.galleryCursor);
            } else {
                mHasEmbeddedDirPicker = true;
            }
        } else {
            if (mDirGui != null) {
                fragmentManager.beginTransaction().remove((Fragment) mDirGui).commit();
                mDirGui = null;
            }
        }

        createToolbar();
        if (!isPickIntent()) useTitleAsFolderPicker();
        setTitle();
        reloadGui("onCreate");
    }

    @Override
    protected boolean searchesAllPhotos() {
        return true;
    }

    /** Slideshow, Show on map and Sort at the bottom of the gallery */
    private void createToolbar() {
        mToolbar = new GalleryToolbar(this, new GalleryToolbar.Actions() {
            @Override
            public void onSlideshow() {
                GalleryCursorFragment gallery = getGalleryFragment();
                if (gallery != null) gallery.startSlideshow("toolbar slideshow");
            }

            @Override
            public void onShowMap() {
                GalleryCursorFragment gallery = getGalleryFragment();
                if (gallery != null) gallery.showOnMap("toolbar map", getMapFilters());
            }

            @Override
            public void onToggleFavorites() {
                toggleFavoritesOnly();
            }

            @Override
            public void onSearch() {
                SearchActivity.showActivity(FotoGalleryActivity.this, getSearchText(), getAllPhotosQuery(),
                        REQUEST_SEARCH);
            }

            @Override
            public void onSortChosen(MenuItem sortItem) {
                onOptionsItemSelected(sortItem);
                updateToolbar();
            }
        });
        mToolbar.setBottomReservedListener(new GalleryToolbar.BottomReservedListener() {
            @Override
            public void onBottomReservedChanged(int px) {
                // the last row can be scrolled above the toolbar
                View grid = findViewById(R.id.gridView);
                if (grid != null) {
                    grid.setPadding(grid.getPaddingLeft(), grid.getPaddingTop(), grid.getPaddingRight(), px);
                    ((ViewGroup) grid).setClipToPadding(false);
                }
            }
        });
        updateToolbar();
    }

    private void updateToolbar() {
        if (mToolbar == null) return;
        GalleryCursorFragment gallery = getGalleryFragment();
        GalleryToolbar.Mode mode;
        if (isPickIntent()) {
            mode = LockScreen.isLocked(this) ? GalleryToolbar.Mode.PICK_LOCKED : GalleryToolbar.Mode.PICK;
        } else if ((gallery != null) && gallery.isMultiSelectionActive()) {
            mode = GalleryToolbar.Mode.HIDDEN;
        } else if (LockScreen.isLocked(this)) {
            mode = GalleryToolbar.Mode.LOCKED;
        } else {
            mode = GalleryToolbar.Mode.FULL;
        }
        mToolbar.setMode(mode);
        mToolbar.showFavorites(isFavoritesOnly() ? GalleryToolbar.Shown.FAVORITES : GalleryToolbar.Shown.ALL);
        mToolbar.showSort(getCurrentSortID(), isCurrentSortAscending());
    }

    /** null if the gallery is not the cursor fragment */
    private GalleryCursorFragment getGalleryFragment() {
        return (mGalleryGui instanceof GalleryCursorFragment) ? (GalleryCursorFragment) mGalleryGui : null;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mGalleryGui instanceof GalleryCursorFragment) {
            this.mSelectedItems = ((GalleryCursorFragment) mGalleryGui).getSelectedItems();
        }
        // the user may come back from the "All files access" system screen
        if (mStorageAccessMissing && StorageAccess.isGranted(this)) {
            mStorageAccessMissing = false;
            reloadGui("storage-access-granted");
        }

        // Fresh install: the permission dialog is answered *after* onCreate, so the media
        // db could not be filled there. Filling it here (and reloading) is what makes the
        // photos appear without restarting the app, which is what used to be needed.
        if (!mStorageAccessMissing && AndroFotoFinderApp.ensureMediaDbRebuilt(this)) {
            waitForMediaDb();
        }
        if (!mStorageAccessMissing) {
            // pick up what other apps added, changed or deleted while we were away, then read the
            // positions and recognize the photos. A new copy needs that, too
            MediaContent2DBUpdateService sync = AndroFotoFinderApp.getMediaContent2DbUpdateService();
            if (sync != null) {
                PhotoChangeNotifyer.PhotoChangedListener gallery =
                        (mGalleryGui instanceof PhotoChangeNotifyer.PhotoChangedListener)
                                ? (PhotoChangeNotifyer.PhotoChangedListener) mGalleryGui : null;
                sync.syncInBackground("gallery resumed", gallery);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == StorageAccess.REQUEST_RUNTIME) {
            if (StorageAccess.isGranted(this)) {
                mStorageAccessMissing = false;
                reloadGui("storage-permission-granted");
            }
        }
    }

    /** Shows that the photos are being read, and shows them when done. */
    private void waitForMediaDb() {
        final View loading = findViewById(R.id.media_db_loading);
        if (loading.getVisibility() == View.VISIBLE) return;
        loading.setVisibility(View.VISIBLE);
        AndroFotoFinderApp.getMediaContent2DbUpdateService().whenRebuilt(new Runnable() {
            @Override
            public void run() {
                if (isDestroyed()) return;
                loading.setVisibility(View.GONE);
                reloadGui("media db rebuilt");
            }
        });
    }

    @Override
    protected void onDestroy() {
        Global.debugMemory(mDebugPrefix, "onDestroy start");
        super.onDestroy();

        // to avoid memory leaks
        GarbageCollector.freeMemory(findViewById(R.id.root_view));
        mGalleryGui = null;
        mDirGui = null;

        System.gc();
        Global.debugMemory(mDebugPrefix, "onDestroy end");
        // RefWatcher refWatcher = AndroFotoFinderApp.getRefWatcher(this);
        // refWatcher.watch(this);
    }

    /** true if another app asked us to pick a photo: no folder changes, no gallery commands */
    private boolean isPickIntent() {
        Intent intent = this.getIntent();
        String action = (intent != null) ? intent.getAction() : null;
        return Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (!isPickIntent()) {
            MenuInflater inflater = getMenuInflater();

            inflater.inflate(R.menu.menu_gallery_non_selected_only, menu);
            inflater.inflate(R.menu.menu_gallery_non_multiselect, menu);

            Global.fixMenu(this, menu);
        }

        final boolean result = super.onCreateOptionsMenu(menu);
        return result;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        // the menu is prepared again after every sort and when a selection starts or ends
        updateToolbar();
        AboutDialogPreference.onPrepareOptionsMenu(this, menu);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.cmd_settings:
                SettingsActivity.showActivity(this);
                return true;
            case R.id.cmd_about:
                AboutActivity.showActivity(this);
                return true;
            default:
                return onOptionsItemSelected(item, this.mSelectedItems);
        }

    }

    /**
     * Call back from sub-activities.<br/>
     * Process Change StartTime (longpress start), Select StopTime before stop
     * (longpress stop) or filter change for detailReport
     */
    @Override
    protected void onActivityResult(final int requestCode,
                                    final int resultCode, final Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (mGalleryGui instanceof Fragment) {
            ((Fragment) mGalleryGui).onActivityResult(requestCode, resultCode, intent);
        }

        switch (requestCode) {
            case REQUEST_SEARCH:
                if (resultCode == RESULT_OK) search(SearchActivity.getSearchText(intent));
                break;
            case ImageDetailActivityViewPager.ACTIVITY_ID:
                if (resultCode == ImageDetailActivityViewPager.RESULT_CHANGE) {
                    invalidateDirectories(mDebugPrefix + "#onActivityResult from ImageDetailActivityViewPager");
                }
                break;
            case GeoEditActivity.RESULT_ID:
                if (resultCode == ImageDetailActivityViewPager.RESULT_CHANGE) {
                    invalidateDirectories(mDebugPrefix + "#onActivityResult from GeoEditActivity");
                }
                break;
            default:
                break;
        }
    }

    /** called by Fragment: a fragment Item was clicked */
    @Override
    public void onGalleryImageClick(long imageId, Uri imageUri, int position) {
        Global.debugMemory(mDebugPrefix, "onGalleryImageClick");
        QueryParameter imageDetailQuery = this.mGalleryQueryParameter.calculateEffectiveGalleryContentQuery();
        ImageDetailActivityViewPager.showActivity("[1]#" + imageId, this, imageUri, position, imageDetailQuery, ImageDetailActivityViewPager.ACTIVITY_ID);
    }

    @Override
    protected void defineDirectoryNavigation(IDirectory directoryRoot) {
        if (mDirGui != null) {
            mDirGui.defineDirectoryNavigation(directoryRoot, mGalleryQueryParameter.getDirQueryID(),
                    mGalleryQueryParameter.getCurrentSubFilterSettings().getPath());
        }
    }

    @Override
    protected void reloadGui(String why) {
        if (mGalleryGui != null) {
            QueryParameter query = this.mGalleryQueryParameter.calculateEffectiveGalleryContentQuery();
            if (query != null) {
                this.mGalleryGui.requery(this, query, mDebugPrefix + why);
            }
        }

        if (mDirGui != null) {
            String currentPath = this.mGalleryQueryParameter.getCurrentSubFilterSettings().getPath();
            if (currentPath != null) {
                mDirGui.navigateTo(currentPath);
            }
        }
    }

    @Override
    public String toString() {
        return mDebugPrefix + "->" + this.mGalleryGui;
    }


}
