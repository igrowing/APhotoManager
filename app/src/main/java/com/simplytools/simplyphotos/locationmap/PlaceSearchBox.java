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
package com.simplytools.simplyphotos.locationmap;

import android.content.Context;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.AutoCompleteTextView;
import android.widget.BaseAdapter;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.geo.PlaceSearch;

/**
 * Text field that finds a town, region or country while the user types. It works without network:
 * nobody learns what the user is looking for.
 */
class PlaceSearchBox {
    private static final String LOG_TAG = "PlaceSearchBox";
    private static final int MAX_PLACES = 6;

    interface Listener {
        void onPlaceSelected(PlaceSearch.Place place);
    }

    private final AutoCompleteTextView mText;
    private final Listener mListener;
    private final PlaceAdapter mAdapter = new PlaceAdapter();
    /** read when the user taps the field; only used in the background */
    private PlaceSearch mPlaces = null;

    PlaceSearchBox(AutoCompleteTextView text, Listener listener) {
        mText = text;
        mListener = listener;
        mText.setAdapter(mAdapter);
        mText.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                // reads the list of places, so it is ready when the user has typed the first letters
                if (hasFocus) mAdapter.getFilter().filter("");
            }
        });
        mText.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                select(mAdapter.getItem(position));
            }
        });
        mText.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                boolean enter = (event != null) && (event.getKeyCode() == KeyEvent.KEYCODE_ENTER)
                        && (event.getAction() == KeyEvent.ACTION_DOWN);
                if (!enter && (actionId != EditorInfo.IME_ACTION_SEARCH)) return false;
                selectBest();
                return true;
            }
        });
    }

    /** the search key of the keyboard: takes the first place, also if the list is not shown yet */
    private void selectBest() {
        mAdapter.getFilter().filter(mText.getText(), new Filter.FilterListener() {
            @Override
            public void onFilterComplete(int count) {
                if (count > 0) {
                    select(mAdapter.getItem(0));
                } else if (mText.length() > 0) {
                    Toast.makeText(mText.getContext(), mText.getContext().getString(
                            R.string.photo_map_place_not_found, mText.getText()), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void select(PlaceSearch.Place place) {
        mText.setText(place.getLabel(), false);
        mText.dismissDropDown();
        mText.clearFocus();
        InputMethodManager keyboard =
                (InputMethodManager) mText.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(mText.getWindowToken(), 0);
        mListener.onPlaceSelected(place);
    }

    /** not on the ui thread */
    private synchronized List<PlaceSearch.Place> find(String text) {
        if (mPlaces == null) {
            Context context = mText.getContext();
            try (InputStream towns = context.getAssets().open("places.tsv");
                 InputStream regions = context.getAssets().open("regions.tsv")) {
                mPlaces = PlaceSearch.load(towns, regions);
            } catch (IOException ex) {
                throw new IllegalStateException("cannot read the list of places", ex);
            }
        }
        return mPlaces.find(text, MAX_PLACES);
    }

    private class PlaceAdapter extends BaseAdapter implements Filterable {
        private List<PlaceSearch.Place> mFound = Collections.emptyList();

        private final Filter mFilter = new Filter() {
            /** called in the background */
            @Override
            protected FilterResults performFiltering(CharSequence text) {
                FilterResults results = new FilterResults();
                List<PlaceSearch.Place> found = Collections.emptyList();
                try {
                    if (text != null) found = find(text.toString());
                } catch (RuntimeException ex) {
                    Log.e(LOG_TAG, "cannot search for a place", ex);
                }
                results.values = found;
                results.count = found.size();
                return results;
            }

            // the values come from performFiltering
            @SuppressWarnings("unchecked")
            @Override
            protected void publishResults(CharSequence text, FilterResults results) {
                mFound = (List<PlaceSearch.Place>) results.values;
                notifyDataSetChanged();
            }

            @Override
            public CharSequence convertResultToString(Object place) {
                return ((PlaceSearch.Place) place).getLabel();
            }
        };

        @Override
        public Filter getFilter() {
            return mFilter;
        }

        @Override
        public int getCount() {
            return mFound.size();
        }

        @Override
        public PlaceSearch.Place getItem(int position) {
            return mFound.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            TextView view = (TextView) ((convertView != null) ? convertView
                    : LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_dropdown_item_1line, parent, false));
            view.setText(getItem(position).getLabel());
            return view;
        }
    }
}
