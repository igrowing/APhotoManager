package com.simplytools.simplyphotos.autotag;

import android.Manifest;
import android.app.Application;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.BatteryManager;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.android.util.LongTaskService;
import com.simplytools.simplyphotos.autotag.AutoTagger.Condition;
import com.simplytools.simplyphotos.autotag.AutoTagger.State;
import com.simplytools.simplyphotos.lib.geo.PlaceIndex;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class AutoTaggerTest {
    @After
    public void tearDown() {
        Global.autoTagOnlyCharging = false;
        DatabaseHelper.resetForTests();
    }

    @Test
    public void needsAndroid7AndTheMediaCopy() {
        assertTrue(AutoTagger.isSupported(29, true));
        assertFalse(AutoTagger.isSupported(29, false));
        assertFalse(AutoTagger.isSupported(23, true));
    }

    private static State state(int pending, Condition... conditions) {
        Set<Condition> set = EnumSet.noneOf(Condition.class);
        Collections.addAll(set, conditions);
        return AutoTagger.getState(pending, set);
    }

    @Test
    public void statusTellsWhatTheScanWaitsFor() {
        int many = AutoTagger.MAX_AT_ONCE + 1;
        assertEquals("the open app does not wait for the charger", State.CONTINUES_SOON, state(many));
        assertEquals(State.WAITS_FOR_CHARGER, state(many, Condition.NEEDS_CHARGER));
        assertEquals(State.WAITS_FOR_COOLING, state(many, Condition.TOO_HOT, Condition.CHARGING));
        assertEquals(State.FAILED, state(many, Condition.FAILED, Condition.CHARGING));
        assertEquals(State.SCANNING, state(many, Condition.SCANNING, Condition.FAILED, Condition.CHARGING));
        assertEquals(State.BLOCKED, state(many, Condition.BLOCKED, Condition.CHARGING));
        assertEquals(State.COMPLETE, state(0));
    }

    private static Application prepareApp() {
        Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE);
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(app, true);
        return app;
    }

    /** Bug: without the charger the scan of many photos never started, "0 of 23004 photos scanned" */
    @Test
    public void manyPhotos_areScannedWhenTheAppIsOpened_withoutCharger() throws InterruptedException {
        Application app = prepareApp();
        SQLiteDatabase db = DatabaseHelper.getWritableDatabase(app);
        for (int i = 1; i <= AutoTagger.MAX_AT_ONCE + 1; i++) {
            db.execSQL("INSERT INTO files (_id, _data, media_type) VALUES (" + i + ", '/p/" + i + ".jpg', 1)");
        }
        BatteryManager battery = (BatteryManager) app.getSystemService(Context.BATTERY_SERVICE);
        Shadows.shadowOf(battery).setIsCharging(false);
        Shadows.shadowOf(battery).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 80);

        AutoTagger.scanWhileOpen(app);

        Intent service = null;
        for (int i = 0; (i < 100) && (service == null); i++) {
            Thread.sleep(50);
            service = Shadows.shadowOf(app).getNextStartedService();
        }
        assertNotNull("the scan keeps the app alive", service);
        assertEquals(LongTaskService.class.getName(), service.getComponent().getClassName());
    }

    private static boolean needsCharger(int photos, int percent, Condition... conditions) {
        Set<Condition> set = EnumSet.noneOf(Condition.class);
        Collections.addAll(set, conditions);
        return AutoTagger.needsCharger(photos, percent, set);
    }

    @Test
    public void chargerIsOnlyNeeded_whenTheBatteryIsLowOrTheUserWantsIt() {
        int many = AutoTagger.MAX_AT_ONCE + 1;
        int low = AutoTagger.MIN_BATTERY_PERCENT - 1;
        assertFalse(needsCharger(many, 80));
        assertTrue(needsCharger(many, low));
        assertFalse("a few new photos", needsCharger(1, low));
        assertTrue(needsCharger(many, 80, Condition.CANCELLED));
        assertTrue("setting: also a few photos", needsCharger(1, 80, Condition.ONLY_WHEN_CHARGING));
        assertFalse(needsCharger(many, low, Condition.ONLY_WHEN_CHARGING, Condition.CANCELLED, Condition.CHARGING));
    }

    @Test
    public void settingOnlyWhenCharging_changesTheWaitingJob() {
        Application app = prepareApp();
        JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        AutoTagJobService.scheduleScan(app, 0);
        for (boolean onlyCharging : new boolean[]{true, false}) {
            Global.autoTagOnlyCharging = onlyCharging;
            AutoTagJobService.update(app);
            for (JobInfo job : scheduler.getAllPendingJobs()) {
                assertEquals("job " + job.getId(), onlyCharging, job.isRequireCharging());
            }
            assertEquals(2, scheduler.getAllPendingJobs().size());
        }
    }

    /** jobs are kept by android when the app is updated */
    @Test
    public void jobOfOlderVersions_thatWaitsForTheCharger_isReplaced() {
        Application app = RuntimeEnvironment.getApplication();
        JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        scheduler.schedule(new JobInfo.Builder(AutoTagJobService.JOB_SCAN,
                new ComponentName(app, AutoTagJobService.class)).setRequiresCharging(true).build());

        AutoTagJobService.scheduleScan(app, 0);

        assertEquals(1, scheduler.getAllPendingJobs().size());
        JobInfo job = scheduler.getAllPendingJobs().get(0);
        assertFalse(job.isRequireCharging());
        assertTrue(job.isRequireBatteryNotLow());
    }

    @Test
    public void listOfTowns_isValid() throws IOException {
        Context context = RuntimeEnvironment.getApplication();
        try (InputStream in = context.getAssets().open("places.tsv")) {
            PlaceIndex places = PlaceIndex.load(in);
            assertTrue(places.findNearest(48.8566, 2.3522, 5).name.startsWith("Paris"));
            assertEquals("AU", places.findNearest(-33.87, 151.21, 25).countryCode);
        }
    }

    @Test
    public void upgradeFromVersion3_keepsPhotosAndAddsTheTables() {
        try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
            DatabaseHelper.version2Upgrade_RecreateMediDbCopy(db);
            db.execSQL("INSERT INTO files (_id, _data, media_type) VALUES (1, '/p/a.jpg', 1)");
            new DatabaseHelper(RuntimeEnvironment.getApplication(), "unused").onUpgrade(db, 3, 4);
            assertEquals(1, AutoTagDb.countPending(db));
        }
    }
}
