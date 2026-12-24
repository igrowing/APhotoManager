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
package com.simplytools.simplyphotos.lib.gallery;

/**
 * Decides whether a released horizontal swipe turns the page. A pager alone needs a fast, long
 * enough drag that no child view keeps to itself, so it misses many short or quick swipes.
 */
public final class PageSwipe {
    /** share of the page width a slow swipe must have travelled to turn the page */
    public static final float SHORT_SWIPE_SHARE = 0.15f;
    /** a swipe that takes no longer than this is a flick: it may be much shorter */
    public static final long FLICK_MILLIS = 300;

    private PageSwipe() {
    }

    /**
     * @param movedX    finger position on release minus position on touch down, horizontal
     * @param movedY    the same, vertical
     * @param millis    time between touch down and release
     * @param pageWidth width of one page, in the same unit as the movement
     * @param minFlick  shortest flick that counts, so that a tap is no swipe
     * @return +1 for the next page, -1 for the previous one, 0 to stay
     */
    public static int step(float movedX, float movedY, long millis, int pageWidth, int minFlick) {
        if (pageWidth <= 0) return 0;
        float length = Math.abs(movedX);
        if (length <= Math.abs(movedY)) return 0;
        boolean flick = (millis <= FLICK_MILLIS) && (length >= minFlick);
        if (!flick && (length < pageWidth * SHORT_SWIPE_SHARE)) return 0;
        return (movedX < 0) ? +1 : -1;
    }
}
