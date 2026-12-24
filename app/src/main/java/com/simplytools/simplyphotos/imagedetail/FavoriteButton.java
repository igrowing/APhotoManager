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
package com.simplytools.simplyphotos.imagedetail;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.tagDB.Favorites;

/**
 * The star in the toolbar of the photo. It does the same as the star of a photo in the gallery:
 * a tap makes the photo a favorite or takes that back, and it is lit if the photo has any tag.
 */
class FavoriteButton {
    private static final float ALPHA_UNKNOWN_PHOTO = 0.4f;

    private final Activity mActivity;
    private final TextView mButton;
    private String mPath = null;
    private long mId = -1;
    /** null until they are loaded, or if the app does not know the photo */
    private List<String> mTags = null;
    /** answers that belong to an older photo or tap are ignored */
    private int mRequest = 0;

    FavoriteButton(Activity activity, TextView button) {
        mActivity = activity;
        mButton = button;
        showTags(null);
    }

    /** the photo was swiped, or its data was read again */
    void onPhotoChanged(long id, String path) {
        final int request = ++mRequest;
        boolean samePhoto = (path != null) && path.equals(mPath);
        mId = id;
        mPath = path;
        if (!samePhoto) showTags(null);
        if (path == null) {
            mButton.setAlpha(ALPHA_UNKNOWN_PHOTO);
            return;
        }
        Favorites.load(path, new Favorites.LoadListener() {
            @Override
            public void onLoaded(List<String> tags) {
                if (request != mRequest) return;
                showTags(tags);
                mButton.setAlpha((tags == null) ? ALPHA_UNKNOWN_PHOTO : 1f);
            }
        });
    }

    void toggle() {
        if (mTags == null) return;

        final Context context = mActivity.getApplicationContext();
        final int request = ++mRequest;
        final List<String> oldTags = mTags;
        // shown at once; writing into the photo takes a moment
        showTags(Favorites.toggled(oldTags));
        Favorites.toggle(mActivity, mId, mPath, oldTags, new Favorites.Listener() {
            @Override
            public void onSaved(List<String> tags) {
                if (request == mRequest) showTags(tags);
                Toast.makeText(context, Favorites.isFavorite(tags)
                        ? R.string.favorite_added : R.string.favorite_removed, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailed() {
                if (request == mRequest) showTags(oldTags);
                Toast.makeText(context, R.string.favorite_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showTags(List<String> tags) {
        mTags = tags;
        boolean lit = (tags != null) && !tags.isEmpty();
        mButton.setEnabled(tags != null);
        mButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                0, lit ? R.drawable.ic_bar_favorites_on : R.drawable.ic_bar_favorites, 0, 0);
        mButton.setContentDescription(mActivity.getString(lit ? R.string.star_lit : R.string.star_empty));
    }
}
