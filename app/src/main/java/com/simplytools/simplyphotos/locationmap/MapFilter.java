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

import android.content.Intent;

import java.util.ArrayList;
import java.util.List;

import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.VISIBILITY;
import com.simplytools.simplyphotos.queries.FotoSql;

/** One reason why the map does not show all photos. The map has a label for it that switches it off. */
public final class MapFilter {
    /** what the photos are selected by */
    public enum Kind {
        FAVORITES(R.drawable.ic_bar_favorites_on),
        SEARCH(R.drawable.ic_bar_search),
        FOLDER(R.drawable.ic_filter_folder),
        TAG(R.drawable.ic_filter_tag),
        DATE(R.drawable.ic_filter_date),
        AREA(R.drawable.ic_bar_map),
        /** an album, or what was chosen in the filter dialog */
        OTHER(R.drawable.ic_filter_other);

        final int iconId;

        Kind(int iconId) {
            this.iconId = iconId;
        }
    }

    private static final String EXTRA_KINDS = "mapFilterKinds";
    private static final String EXTRA_LABELS = "mapFilterLabels";
    private static final String EXTRA_CONDITIONS = "mapFilterConditions";

    public final Kind kind;
    public final String label;
    /** only its "where" is used */
    private final QueryParameter mCondition;

    public MapFilter(Kind kind, String label, QueryParameter condition) {
        if ((kind == null) || (label == null)) throw new IllegalArgumentException("kind and label must not be null");
        if ((condition == null) || !condition.hasWhere()) {
            throw new IllegalArgumentException("a filter needs a condition: " + label);
        }
        this.kind = kind;
        this.label = label;
        mCondition = new QueryParameter().getWhereFrom(condition, false);
    }

    /** @return all photos that match every one of the filters */
    static QueryParameter createQuery(List<MapFilter> filters) {
        QueryParameter query = new QueryParameter(FotoSql.getQuery(FotoSql.QUERY_TYPE_DEFAULT));
        for (MapFilter filter : filters) query.getWhereFrom(filter.mCondition, true);
        return FotoSql.setWhereVisibility(query, VISIBILITY.DEFAULT);
    }

    static void putInto(Intent intent, List<MapFilter> filters) {
        ArrayList<String> kinds = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<String> conditions = new ArrayList<>();
        for (MapFilter filter : filters) {
            kinds.add(filter.kind.name());
            labels.add(filter.label);
            conditions.add(filter.mCondition.toReParseableString());
        }
        intent.putStringArrayListExtra(EXTRA_KINDS, kinds);
        intent.putStringArrayListExtra(EXTRA_LABELS, labels);
        intent.putStringArrayListExtra(EXTRA_CONDITIONS, conditions);
    }

    /** @return empty if the intent has no filters */
    static List<MapFilter> getFrom(Intent intent) {
        List<MapFilter> filters = new ArrayList<>();
        List<String> kinds = intent.getStringArrayListExtra(EXTRA_KINDS);
        List<String> labels = intent.getStringArrayListExtra(EXTRA_LABELS);
        List<String> conditions = intent.getStringArrayListExtra(EXTRA_CONDITIONS);
        if ((kinds == null) || (labels == null) || (conditions == null)) return filters;
        for (int i = 0; i < kinds.size(); i++) {
            filters.add(new MapFilter(Kind.valueOf(kinds.get(i)), labels.get(i),
                    QueryParameter.parse(conditions.get(i))));
        }
        return filters;
    }
}
