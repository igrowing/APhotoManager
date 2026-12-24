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
package com.simplytools.simplyphotos.gallery.cursor;

import android.app.Application;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.Looper;

import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.queries.FotoSql;
import com.simplytools.simplyphotos.queries.IMediaRepositoryApi;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Bug: the gallery froze when it opened while a big sync was writing, because the labels of all
 * photos were read on the ui thread.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
public class FastScrollLabelCacheTest {
    private static final long TIMEOUT_MILLIS = 5000;

    private IMediaRepositoryApi mOldApi;
    private int mReadyCount = 0;
    private final FastScrollLabelCache mCache = new FastScrollLabelCache(new Runnable() {
        @Override
        public void run() {
            mReadyCount++;
        }
    });

    /** the database: the query is the path of the photos, separated by a blank */
    private volatile Thread mReader = null;
    private volatile Cursor mCursor = null;
    /** the database answers when this is open */
    private volatile CountDownLatch mAnswer = new CountDownLatch(0);

    @Before
    public void setUp() {
        mOldApi = FotoSql.getMediaDBApi();
        FotoSql.setMediaDBApi((IMediaRepositoryApi) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMediaRepositoryApi.class}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                        assertEquals("createCursorForQuery", method.getName());
                        mReader = Thread.currentThread();
                        assertTrue(mAnswer.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
                        String paths = ((QueryParameter) args[2]).toFrom();
                        if (paths.contains("broken")) throw new IllegalStateException("broken database");
                        MatrixCursor c = new MatrixCursor(new String[]{FotoSql.SQL_COL_PATH});
                        for (String path : paths.trim().split(" ")) c.addRow(new Object[]{path});
                        mCursor = c;
                        return c;
                    }
                }));
    }

    @After
    public void tearDown() {
        mCache.clear();
        FotoSql.setMediaDBApi(mOldApi);
    }

    private void load(String paths) {
        mCache.load(RuntimeEnvironment.getApplication(), new QueryParameter().addFrom(paths), FotoSql.SORT_BY_NAME);
    }

    private void waitForReady(int count) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while ((mReadyCount < count) && (System.currentTimeMillis() < end)) {
            Thread.sleep(5);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals(count, mReadyCount);
    }

    @Test
    public void labelsAreReadInTheBackground() throws InterruptedException {
        mAnswer = new CountDownLatch(1);
        load("/p/a.jpg /p/b.jpg");
        assertNull("the ui does not wait for them", mCache.get(0, 2));

        mAnswer.countDown();
        waitForReady(1);
        assertEquals("p/a.jpg", mCache.get(0, 2));
        assertEquals("p/b.jpg", mCache.get(1, 2));
        assertNull(mCache.get(2, 2));
        assertNotEquals(Looper.getMainLooper().getThread(), mReader);
        assertTrue(mCursor.isClosed());
    }

    /** Bug: after a change of the sort order, the labels of the old order were shown. */
    @Test
    public void labelsFollowTheLatestOrder() throws InterruptedException {
        load("/p/a.jpg /p/b.jpg");
        waitForReady(1);

        mAnswer = new CountDownLatch(1);
        load("/p/x.jpg /p/y.jpg");
        assertNull("not the label of the old order", mCache.get(0, 2));
        load("/p/b.jpg /p/a.jpg");
        mAnswer.countDown();
        waitForReady(2);
        assertEquals("p/b.jpg", mCache.get(0, 2));
    }

    /** photos were added or deleted between the query of the gallery and the one of the labels */
    @Test
    public void labelsOfAnotherNumberOfPhotos_areNotUsed() throws InterruptedException {
        load("/p/a.jpg /p/b.jpg");
        waitForReady(1);
        assertNull(mCache.get(0, 3));
    }

    @Test
    public void failedQuery_givesNoLabels_andTheNextOneWorks() throws InterruptedException {
        load("broken");
        load("/p/a.jpg");
        waitForReady(1);
        assertEquals("p/a.jpg", mCache.get(0, 1));
    }
}
