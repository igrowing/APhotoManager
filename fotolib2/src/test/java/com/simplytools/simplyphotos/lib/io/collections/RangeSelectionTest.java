package com.simplytools.simplyphotos.lib.io.collections;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RangeSelectionTest {
    private static RangeSelection.PositionSelection selected(final int... positions) {
        return new RangeSelection.PositionSelection() {
            @Override
            public boolean isSelected(int position) {
                for (int p : positions) if (p == position) return true;
                return false;
            }
        };
    }

    @Test
    public void nearestBelowIsFound() {
        assertEquals(2, RangeSelection.findNearestSelected(9, 20, selected(2)));
    }

    @Test
    public void nearestAboveIsFound() {
        assertEquals(15, RangeSelection.findNearestSelected(3, 20, selected(15)));
    }

    @Test
    public void closerOfTwoWins() {
        assertEquals(12, RangeSelection.findNearestSelected(10, 20, selected(2, 12)));
    }

    @Test
    public void tieGoesToLowerPosition() {
        assertEquals(8, RangeSelection.findNearestSelected(10, 20, selected(8, 12)));
    }

    @Test
    public void noSelectionGivesMinusOne() {
        assertEquals(-1, RangeSelection.findNearestSelected(5, 20, selected()));
    }
}
