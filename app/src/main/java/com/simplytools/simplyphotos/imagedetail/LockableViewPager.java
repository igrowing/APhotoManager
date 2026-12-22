/*
 * Copyright (c) 2015 by k3b.
 *
 * This file is part of AndroFotoFinder.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>
 */
 
package com.simplytools.simplyphotos.imagedetail;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.gallery.PageSwipe;

/**
 * Found at http://stackoverflow.com/questions/7814017/is-it-possible-to-disable-scrolling-on-a-viewpager.
 * Convenient way to temporarily disable ViewPager navigation while interacting with ImageView.
 * 
 * Julia Zudikova
 */

/**
 * Hacky fix for Issue #4 and
 * http://code.google.com/p/android/issues/detail?id=18990
 * <p/>
 * ScaleGestureDetector seems to mess up the touch events, which means that
 * ViewGroups which make use of onInterceptTouchEvent throw a lot of
 * IllegalArgumentException: pointerIndex out of range.
 * <p/>
 * There's not much I can do in my code for now, but we can mask the result by
 * just catching the problem and ignoring it.
 *
 * @author Chris Banes
 */
public class LockableViewPager extends ViewPager {

    private boolean isLocked;
    /** where the current gesture started */
    private float mDownX = 0f;

    public LockableViewPager(Context context) {
        super(context);
        isLocked = false;
    }

    public LockableViewPager(Context context, AttributeSet attrs) {
        super(context, attrs);
        isLocked = false;
    }

    private View.OnClickListener onInterceptTouchListener = null;
    public void setOnInterceptTouchEvent(View.OnClickListener onInterceptTouchListener) {
        this.onInterceptTouchListener = onInterceptTouchListener;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (onInterceptTouchListener != null) onInterceptTouchListener.onClick(this);
        if (!isLocked) {
            try {
                return super.onInterceptTouchEvent(ev);
            } catch (IllegalArgumentException e) {
                Log.w(Global.LOG_CONTEXT, "LockableViewPager: touch event out of range", e);
                return false;
            }
        }
        return false;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) mDownX = ev.getX();
        return super.dispatchTouchEvent(ev);
    }

    /**
     * Called only while the pager owns the gesture, not while a zoomed photo pans. On release a
     * pager goes back to the photo unless the swipe was fast or crossed most of it: a short slow
     * swipe turns the page too.
     */
    @Override
    // a pager turns pages and never clicks: there is no performClick to call
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent event) {
        if (isLocked) return false;
        final int before = getCurrentItem();
        final boolean handled = super.onTouchEvent(event);
        if ((event.getActionMasked() == MotionEvent.ACTION_UP) && (getCurrentItem() == before)) {
            final int target = before + PageSwipe.step(mDownX, event.getX(), getWidth());
            final PagerAdapter adapter = getAdapter();
            if ((target != before) && (adapter != null) && (target >= 0) && (target < adapter.getCount())) {
                setCurrentItem(target, true);
            }
        }
        return handled;
    }

    public void toggleLock() {
        isLocked = !isLocked;
    }

    public void setLocked(boolean isLocked) {
        this.isLocked = isLocked;
    }

    public boolean isLocked() {
        return isLocked;
    }

}
