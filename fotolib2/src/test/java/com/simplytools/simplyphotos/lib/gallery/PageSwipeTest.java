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
    public void shortSwipe_turnsThePage() {
        assertEquals("finger moved left: next photo", +1, PageSwipe.step(800f, 600f, 1000));
        assertEquals("finger moved right: previous photo", -1, PageSwipe.step(200f, 400f, 1000));
    }

    @Test
    public void tinyMove_staysOnThePhoto() {
        assertEquals(0, PageSwipe.step(800f, 700f, 1000));
        assertEquals(0, PageSwipe.step(500f, 500f, 1000));
    }

    @Test
    public void notMeasured_doesNothing() {
        assertEquals(0, PageSwipe.step(800f, 0f, 0));
    }
}
