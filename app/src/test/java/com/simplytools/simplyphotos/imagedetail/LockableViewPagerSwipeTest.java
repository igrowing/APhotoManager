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

package com.simplytools.simplyphotos.imagedetail;

import android.app.Activity;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.viewpager.widget.PagerAdapter;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.assertEquals;

/** Bug: browsing photo by photo needed a long horizontal swipe. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class LockableViewPagerSwipeTest {
    private static final int WIDTH = 1000;

    private LockableViewPager pager;
    private boolean mPageHoldsGesture;

    @Before
    public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        pager = new LockableViewPager(activity);
        pager.setAdapter(new PagerAdapter() {
            @Override
            public int getCount() {
                return 3;
            }

            @Override
            public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
                return view == object;
            }

            @NonNull
            @Override
            public Object instantiateItem(@NonNull ViewGroup container, int position) {
                // like the zoomable photo view: it consumes the touch and keeps the gesture to itself
                View page = new View(container.getContext()) {
                    @Override
                    public boolean onTouchEvent(MotionEvent event) {
                        if (mPageHoldsGesture) getParent().requestDisallowInterceptTouchEvent(true);
                        return mPageHoldsGesture;
                    }
                };
                container.addView(page);
                return page;
            }

            @Override
            public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
                container.removeView((View) object);
            }
        });
        activity.setContentView(pager, new ViewGroup.LayoutParams(WIDTH, WIDTH));
        pager.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY));
        pager.layout(0, 0, WIDTH, WIDTH);
        pager.setCurrentItem(1, false);
    }

    /** a slow drag from fromX to toX: half a second, so it is no fling */
    private void slowSwipe(float fromX, float toX) {
        long down = SystemClock.uptimeMillis();
        int steps = 10;
        send(MotionEvent.ACTION_DOWN, down, down, fromX);
        for (int i = 1; i <= steps; i++) {
            send(MotionEvent.ACTION_MOVE, down, down + i * 50L, fromX + (toX - fromX) * i / steps);
        }
        send(MotionEvent.ACTION_UP, down, down + steps * 50L + 50L, toX);
        ShadowLooper.idleMainLooper();
    }

    private void send(int action, long down, long time, float x) {
        send(action, down, time, x, WIDTH / 2f);
    }

    private void send(int action, long down, long time, float x, float y) {
        MotionEvent ev = MotionEvent.obtain(down, time, action, x, y, 0);
        pager.dispatchTouchEvent(ev);
        ev.recycle();
    }

    /** a flick as a phone reports it: down, one move, up, within 40 ms */
    private void quickSwipe(float fromX, float toX, float fromY, float toY) {
        long down = SystemClock.uptimeMillis();
        send(MotionEvent.ACTION_DOWN, down, down, fromX, fromY);
        send(MotionEvent.ACTION_MOVE, down, down + 20L, (fromX + toX) / 2, (fromY + toY) / 2);
        send(MotionEvent.ACTION_UP, down, down + 40L, toX, toY);
        ShadowLooper.idleMainLooper();
    }

    /** bug: about half of the fast swipes were ignored, as the photo view held the gesture */
    @Test
    public void quickSwipeOverAPageThatHoldsTheGesture_turnsThePage() {
        mPageHoldsGesture = true;
        quickSwipe(700f, 400f, 500f, 500f);
        assertEquals(2, pager.getCurrentItem());
    }

    @Test
    public void quickShortSwipe_turnsThePage() {
        mPageHoldsGesture = true;
        quickSwipe(500f, 440f, 500f, 510f);
        assertEquals(2, pager.getCurrentItem());
    }

    @Test
    public void verticalSwipe_staysOnThePhoto() {
        mPageHoldsGesture = true;
        quickSwipe(700f, 500f, 100f, 600f);
        assertEquals(1, pager.getCurrentItem());
    }

    @Test
    public void tap_staysOnThePhoto() {
        mPageHoldsGesture = true;
        quickSwipe(500f, 492f, 500f, 500f);
        assertEquals(1, pager.getCurrentItem());
    }

    @Test
    public void shortSlowSwipe_showsTheNextPhoto() {
        slowSwipe(700f, 500f);
        assertEquals(2, pager.getCurrentItem());
    }

    @Test
    public void shortSlowSwipe_showsThePreviousPhoto() {
        slowSwipe(300f, 500f);
        assertEquals(0, pager.getCurrentItem());
    }

    @Test
    public void tinyMove_staysOnThePhoto() {
        slowSwipe(500f, 450f);
        assertEquals(1, pager.getCurrentItem());
    }

    @Test
    public void lockedPager_staysOnThePhoto() {
        pager.setLocked(true);
        slowSwipe(700f, 400f);
        assertEquals(1, pager.getCurrentItem());
    }
}
