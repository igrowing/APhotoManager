package com.simplytools.simplyphotos.lib.io.collections;

/**
 * "Massive selection": a long click on a distant item selects every item between it and the
 * nearest already selected item.
 */
public final class RangeSelection {
    /** tells whether the item at a list position is selected */
    public interface PositionSelection {
        boolean isSelected(int position);
    }

    private RangeSelection() {
    }

    /**
     * @return the position of the selected item nearest to {@code position}, ties go to the
     * lower position. -1 if nothing is selected.
     */
    public static int findNearestSelected(int position, int count, PositionSelection selection) {
        if (selection == null) throw new IllegalArgumentException("selection must not be null");
        for (int distance = 1; (position - distance >= 0) || (position + distance < count); distance++) {
            int below = position - distance;
            if ((below >= 0) && (below < count) && selection.isSelected(below)) return below;
            int above = position + distance;
            if ((above >= 0) && (above < count) && selection.isSelected(above)) return above;
        }
        return -1;
    }
}
