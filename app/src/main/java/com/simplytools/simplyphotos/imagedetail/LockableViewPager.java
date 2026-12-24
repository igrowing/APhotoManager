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
    /** a flick shorter than this is a tap */
    private static final int MIN_FLICK_DP = 24;

    /** Tells which touches belong to the page itself, for example on a zoomed photo. */
    public interface PageDrag {
        /** @return true if a horizontal drag starting here must not turn the page */
        boolean keepsDrag(float rawX, float rawY);
    }

    private PageDrag mPageDrag = null;
    /** where the current gesture started */
    private float mDownX = 0f;
    private float mDownY = 0f;
    private boolean mPageKeepsDrag;
    private boolean mPagerGotTouch;
    private boolean mMultiTouch;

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

    public void setPageDrag(PageDrag pageDrag) {
        mPageDrag = pageDrag;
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

    /**
     * Sees every swipe, also one the photo view kept to itself: it does so until it has seen the
     * finger move, which a quick swipe is too short for. A pager that does get the swipe goes
     * back to the photo unless it was fast or crossed most of the page. Both cases turn the page
     * here.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            mDownX = ev.getX();
            mDownY = ev.getY();
            mPagerGotTouch = false;
            mMultiTouch = false;
            mPageKeepsDrag = (mPageDrag != null) && mPageDrag.keepsDrag(ev.getRawX(), ev.getRawY());
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            mMultiTouch = true;
        }
        final int before = getCurrentItem();
        final boolean handled = super.dispatchTouchEvent(ev);
        // a zoomed photo that reached its edge hands the drag over to the pager
        if ((action == MotionEvent.ACTION_UP) && !isLocked && !mMultiTouch
                && (mPagerGotTouch || !mPageKeepsDrag) && (getCurrentItem() == before)) {
            turnPage(before, ev);
        }
        return handled;
    }

    private void turnPage(int from, MotionEvent up) {
        final int minFlick = Math.round(MIN_FLICK_DP * getResources().getDisplayMetrics().density);
        final int target = from + PageSwipe.step(up.getX() - mDownX, up.getY() - mDownY,
                up.getEventTime() - up.getDownTime(), getWidth(), minFlick);
        final PagerAdapter adapter = getAdapter();
        if ((target != from) && (adapter != null) && (target >= 0) && (target < adapter.getCount())) {
            setCurrentItem(target, true);
        }
    }

    @Override
    // a pager turns pages and never clicks: there is no performClick to call
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent event) {
        if (isLocked) return false;
        mPagerGotTouch = true;
        return super.onTouchEvent(event);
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
