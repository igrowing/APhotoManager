package com.simplytools.simplyphotos.queries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import com.simplytools.simplyphotos.lib.database.QueryParameter;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

/**
 * Bug 2: the gallery query did not select the column it sorted by (size, latitude,
 * date modified, rating), so the fast-scroll label could not show the sort value.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class FotoSqlSortColumnsTest {

    private static List<String> columnsAfterSort(int sortId) {
        QueryParameter q = new QueryParameter(FotoSql.queryDetail);
        FotoSql.setSort(q, sortId, true);
        return Arrays.asList(q.toColumns());
    }

    @Test
    public void sortSelectsTheColumnItOrdersBy() {
        assertTrue(columnsAfterSort(FotoSql.SORT_BY_FILE_LEN).contains(FotoSql.SQL_COL_SIZE));
        assertTrue(columnsAfterSort(FotoSql.SORT_BY_LOCATION).contains(FotoSql.SQL_COL_LAT));
        assertTrue(columnsAfterSort(FotoSql.SORT_BY_MODIFICATION).contains(FotoSql.SQL_COL_LAST_MODIFIED));
        assertTrue(columnsAfterSort(FotoSql.SORT_BY_RATING).contains(FotoSql.SQL_COL_EXT_RATING));
    }

    @Test
    public void sortingTwiceDoesNotDuplicateColumns() {
        QueryParameter q = new QueryParameter(FotoSql.queryDetail);
        FotoSql.setSort(q, FotoSql.SORT_BY_FILE_LEN, true);
        int once = q.toColumns().length;
        FotoSql.setSort(q, FotoSql.SORT_BY_FILE_LEN, false);
        assertEquals(once, q.toColumns().length);
    }
}
