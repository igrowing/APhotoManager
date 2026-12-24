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

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Testers had to swipe over most of the screen to get to the next photo. */
public class PageSwipeTest {
    @Test
    public void shortSlowSwipe_turnsThePage() {
        assertEquals("finger moved left: next photo", +1, PageSwipe.step(-200f, 0f, 800, 1000, 30));
        assertEquals("finger moved right: previous photo", -1, PageSwipe.step(200f, 50f, 800, 1000, 30));
    }

    @Test
    public void flick_mayBeMuchShorter() {
        assertEquals(+1, PageSwipe.step(-40f, 10f, 80, 1000, 30));
        assertEquals("the same way, but slow", 0, PageSwipe.step(-40f, 10f, 800, 1000, 30));
    }

    @Test
    public void tapOrVerticalMove_staysOnThePhoto() {
        assertEquals(0, PageSwipe.step(-10f, 0f, 50, 1000, 30));
        assertEquals(0, PageSwipe.step(-200f, 300f, 80, 1000, 30));
    }

    @Test
    public void notMeasured_doesNothing() {
        assertEquals(0, PageSwipe.step(-800f, 0f, 80, 0, 30));
    }
}
