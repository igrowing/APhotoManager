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
package com.simplytools.simplyphotos;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.simplytools.simplyphotos.android.widget.HistoryEditText;
import com.simplytools.simplyphotos.android.widget.LocalizedActivity;
import com.simplytools.simplyphotos.autotag.SearchWordsLoader;
import com.simplytools.simplyphotos.gallery.cursor.MiniGallery;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.search.SearchText;
import com.simplytools.simplyphotos.lib.search.SearchWord;
import com.simplytools.simplyphotos.queries.FotoSql;

/**
 * The search screen. One half has a field to type in and all words the photos can be found by; a
 * tapped word goes into the field. The other half shows the photos that the text finds. The search
 * text is the result of the activity.
 */
public class SearchActivity extends LocalizedActivity {
    /** the search text, as parameter and as result */
    private static final String EXTRA_SEARCH_TEXT = "searchText";
    private static final String STATE_FIRST_PHOTO = "firstPhoto";

    private EditText mText;
    private TextView mNoWords;
    private HistoryEditText mHistory;
    private GridView mPhotoGrid;
    private MiniGallery mPhotos;
    private ArrayAdapter<SearchWord> mShownWords;
    /** null until they are loaded */
    private List<SearchWord> mAllWords = null;

    /**
     * @param searchText the current search, or null
     * @param allPhotos  what is searched, in the order to show
     */
    public static void showActivity(Activity context, String searchText, QueryParameter allPhotos,
                                    int requestCode) {
        context.startActivityForResult(new Intent(context, SearchActivity.class)
                .putExtra(EXTRA_SEARCH_TEXT, searchText)
                .putExtra(Common.EXTRA_QUERY, allPhotos.toReParseableString()), requestCode);
    }

    /** @return the text to search for, or null if intent is not a result of this activity */
    public static String getSearchText(Intent intent) {
        return (intent == null) ? null : intent.getStringExtra(EXTRA_SEARCH_TEXT);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);

        mText = (EditText) findViewById(R.id.search_text);
        mNoWords = (TextView) findViewById(R.id.search_no_words);
        mHistory = new HistoryEditText(this, new int[]{R.id.search_history}, mText);
        String oldText = getSearchText(getIntent());
        // the space ends the last word, so the list shows all words again
        if ((savedInstanceState == null) && (oldText != null)) setText(oldText + " ");

        mText.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                // a hardware enter key is reported when it goes down and when it goes up
                if ((event == null) || (event.getAction() == KeyEvent.ACTION_DOWN)) search();
                return true;
            }
        });
        mText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // only the result matters
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // only the result matters
            }

            @Override
            public void afterTextChanged(Editable s) {
                showWords();
                mPhotos.showWhenTyped(s.toString());
            }
        });
        findViewById(R.id.search_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setText(null);
            }
        });
        findViewById(R.id.search_go).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                search();
            }
        });
        createWordList();
        createPhotos();
    }

    private void createPhotos() {
        String query = getIntent().getStringExtra(Common.EXTRA_QUERY);
        mPhotoGrid = (GridView) findViewById(R.id.search_photos);
        mPhotos = new MiniGallery(this, mPhotoGrid, (TextView) findViewById(R.id.search_no_photos),
                (query == null) ? FotoSql.queryDetail : QueryParameter.parse(query),
                new Runnable() {
                    @Override
                    public void run() {
                        hideKeyboard();
                    }
                });
    }

    /** after a rotation the field has its text again only now */
    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        mPhotos.show(mText.getText().toString(),
                (savedInstanceState == null) ? 0 : savedInstanceState.getInt(STATE_FIRST_PHOTO, 0));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FIRST_PHOTO, mPhotoGrid.getFirstVisiblePosition());
    }

    @Override
    protected void onResume() {
        super.onResume();
        mPhotos.reloadIfChanged();
    }

    @Override
    protected void onDestroy() {
        mPhotos.close();
        super.onDestroy();
    }

    /** it covers the photos */
    private void hideKeyboard() {
        InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(mText.getWindowToken(), 0);
    }

    private void createWordList() {
        mShownWords = new ArrayAdapter<SearchWord>(this, R.layout.list_item_search_word, new ArrayList<SearchWord>()) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                SearchWord word = getItem(position);
                view.setText(getString((word.origin == SearchWord.Origin.OWN_TAG)
                        ? R.string.search_own_tag : R.string.search_word, word.text, word.photos));
                return view;
            }
        };
        GridView list = (GridView) findViewById(R.id.search_words);
        list.setAdapter(mShownWords);
        list.setEmptyView(mNoWords);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                setText(SearchText.complete(mText.getText().toString(), mShownWords.getItem(position).text));
                hideKeyboard();
            }
        });
        SearchWordsLoader.load(getApplicationContext(), new SearchWordsLoader.Listener() {
            @Override
            public void onWordsLoaded(List<SearchWord> words) {
                mAllWords = words;
                if (!isDestroyed()) showWords();
            }
        });
    }

    private void showWords() {
        boolean loading = (mAllWords == null);
        mNoWords.setText(loading ? R.string.search_words_loading : R.string.search_words_none);
        List<SearchWord> words = loading ? Collections.<SearchWord>emptyList()
                : SearchText.suggest(mAllWords, mText.getText().toString());
        mShownWords.setNotifyOnChange(false);
        mShownWords.clear();
        mShownWords.addAll(words);
        mShownWords.notifyDataSetChanged();
    }

    private void setText(String text) {
        mText.setText(text);
        mText.setSelection(mText.length());
    }

    /** an empty text ends the search */
    private void search() {
        String text = mText.getText().toString().trim();
        if (!text.isEmpty()) mHistory.saveHistory();
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_SEARCH_TEXT, text));
        finish();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
