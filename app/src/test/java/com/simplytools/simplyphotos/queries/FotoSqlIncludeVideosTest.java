package com.simplytools.simplyphotos.queries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FotoSqlIncludeVideosTest {
    @Test
    public void publicFilterAlsoAcceptsVideosWhenEnabled() {
        String where = FotoSql.includeVideos(FotoSql.FILTER_EXPR_PRIVATE_PUBLIC + " AND x = 1", true);
        assertTrue(where, where.contains("media_type in (1001,1,3)"));
        assertTrue(where, where.endsWith(" AND x = 1"));
    }

    @Test
    public void filterIsUntouchedWhenDisabled() {
        assertEquals(FotoSql.FILTER_EXPR_PRIVATE_PUBLIC, FotoSql.includeVideos(FotoSql.FILTER_EXPR_PRIVATE_PUBLIC, false));
    }

    @Test
    public void nullWhereStaysNull() {
        assertNull(FotoSql.includeVideos(null, true));
    }
}
