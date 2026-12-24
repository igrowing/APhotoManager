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
package com.simplytools.simplyphotos.tagDB;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.io.collections.SelectedFiles;
import com.simplytools.simplyphotos.queries.FotoSql;

/**
 * A favorite is a photo with the tag "favorite". So it is stored in the photo like any other tag,
 * and is found by the search and the tag filter.
 */
public final class Favorites {
    /** not translated: it is written into the photos */
    public static final String TAG = "favorite";

    /** one after the other, in the order of the taps */
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    /** gets the result of {@link #toggle} on the ui thread */
    public interface Listener {
        /** @param tags the tags the photo has now */
        void onSaved(List<String> tags);

        void onFailed();
    }

    /** gets the result of {@link #load} on the ui thread */
    public interface LoadListener {
        /** @param tags the tags of the photo, or null if the app does not know the photo */
        void onLoaded(List<String> tags);
    }

    private Favorites() {
    }

    public static boolean isFavorite(List<String> tags) {
        return (tags != null) && tags.contains(TAG);
    }

    /** loads the tags of the photo in the background, after the changes that are still being saved */
    public static void load(final String path, final LoadListener listener) {
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                final List<String> tags = loadTags(path);
                sUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onLoaded(tags);
                    }
                });
            }
        });
    }

    /** @return the tags of the photo, or null if the app does not know the photo; not on the ui thread */
    public static List<String> loadTags(String path) {
        Long id = FotoSql.execGetPathIdMap(path).get(path);
        return (id == null) ? null : loadTags(new SelectedFiles(new String[]{path}, new Long[]{id}, null));
    }

    private static List<String> loadTags(SelectedFiles photo) {
        List<TagSql.TagWorflowItem> items = TagSql.loadTagWorflowItems(photo.toIdString(), null);
        if (items.isEmpty()) return null;
        List<String> tags = items.get(0).tags;
        return (tags != null) ? tags : Collections.<String>emptyList();
    }

    /** @return the tags after the change: with the favorite tag if it was missing, else without */
    public static List<String> toggled(List<String> tags) {
        List<String> result = new ArrayList<>();
        if (tags != null) result.addAll(tags);
        if (!result.remove(TAG)) result.add(TAG);
        return result;
    }

    /**
     * Makes the photo a favorite, or takes that back.
     *
     * @param tags the tags the photo has now, or null
     */
    public static void toggle(final Activity activity, final long id, final String path, List<String> tags,
                              final Listener listener) {
        final boolean favorite = !isFavorite(tags);
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                final List<String> saved = save(activity, id, path, favorite);
                sUiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (saved == null) {
                            listener.onFailed();
                        } else {
                            listener.onSaved(saved);
                        }
                    }
                });
            }
        });
    }

    /** @return the tags the photo has now, or null if it could not be changed */
    static List<String> save(Activity activity, long id, String path, boolean favorite) {
        List<String> change = Collections.singletonList(TAG);
        try {
            // the gallery may still show the id the photo had before it was saved the last time
            Long currentId = FotoSql.execGetPathIdMap(path).get(path);
            SelectedFiles photo = new SelectedFiles(
                    new String[]{path}, new Long[]{(currentId != null) ? currentId : id}, null);
            new TagWorflow().init(activity, photo, null)
                    .updateTags(favorite ? change : null, favorite ? null : change);
            // errors while writing are only logged: look what was stored
            List<String> tags = loadTags(photo);
            if ((tags != null) && (isFavorite(tags) == favorite)) return tags;
        } catch (RuntimeException ex) {
            Log.e(Global.LOG_CONTEXT, "cannot change the favorite " + path, ex);
        }
        return null;
    }
}
