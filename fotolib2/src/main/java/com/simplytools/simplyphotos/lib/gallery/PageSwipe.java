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
 * Decides whether a slow horizontal swipe turns the page. A pager alone needs a fast flick or
 * a drag over more than half the page.
 */
public final class PageSwipe {
    /** share of the page width a released swipe must have travelled to turn the page */
    public static final float SHORT_SWIPE_SHARE = 0.15f;

    private PageSwipe() {
    }

    /**
     * @param downX     where the finger touched down
     * @param upX       where it left the screen
     * @param pageWidth width of one page, in the same unit
     * @return +1 for the next page, -1 for the previous one, 0 to stay
     */
    public static int step(float downX, float upX, int pageWidth) {
        if (pageWidth <= 0) return 0;
        float moved = downX - upX;
        if (Math.abs(moved) < pageWidth * SHORT_SWIPE_SHARE) return 0;
        return (moved > 0) ? +1 : -1;
    }
}
