package com.simplytools.simplyphotos.locationmap;

import android.content.Intent;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.TileSystem;
import org.osmdroid.views.MapView;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import com.simplytools.simplyphotos.Common;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.queries.FotoSql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Bug: on sharp screens the names of cities and places on the map were too small to read. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, qualifiers = "xxhdpi")
public class MapTextSizeTest {
    @After
    public void tearDown() {
        DatabaseHelper.resetForTests();
    }

    @Test
    public void tilesGrowWithTheScreenDensity() {
        Intent intent = new Intent().putExtra(Common.EXTRA_QUERY,
                FotoSql.getQuery(FotoSql.QUERY_TYPE_DEFAULT).toReParseableString());
        PhotoMapActivity activity = Robolectric.buildActivity(PhotoMapActivity.class, intent).setup().get();
        MapView map = activity.findViewById(R.id.mapview);

        assertTrue(map.isTilesScaledToDpi());
        assertEquals("a 256 pixel tile at density 3", 3 * 256, TileSystem.getTileSize());
    }
}
