package com.simplytools.simplyphotos.android.util;

import android.app.Activity;
import android.os.Looper;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import com.simplytools.simplyphotos.AndroFotoFinderApp;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.lib.io.IDirectory;
import com.simplytools.simplyphotos.lib.io.collections.SelectedFiles;
import com.simplytools.simplyphotos.queries.DatabaseHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Bug: moving or copying many files ran on the ui thread, so the app froze, and android could stop
 * it when the screen was off.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class BackgroundFileCommandsTest {
    private static final long TIMEOUT_MILLIS = 10000;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private boolean oldMustCheckScanner;
    private final AtomicReference<Thread> guiThread = new AtomicReference<>();

    private final AndroidFileCommands commands = new AndroidFileCommands() {
        @Override
        protected void onFilesProcessed(String what, int opCode, String[] oldPathNames, String[] newPathNames) {
            guiThread.set(Thread.currentThread());
        }
    };

    @Before
    public void setUp() {
        oldMustCheckScanner = Global.mustCheckMediaScannerRunning;
        Global.mustCheckMediaScannerRunning = false;
        // a fresh database: the one of the previous test is closed
        Global.useAo10MediaImageDbReplacement = false;
        AndroFotoFinderApp.setMediaImageDbReplacement(RuntimeEnvironment.getApplication(), true);
        commands.setContext(Robolectric.buildActivity(Activity.class).setup().get());
    }

    @After
    public void tearDown() {
        Global.mustCheckMediaScannerRunning = oldMustCheckScanner;
        DatabaseHelper.resetForTests();
    }

    private File createPhoto() throws IOException {
        File photo = folder.newFile("a.jpg");
        try (FileOutputStream out = new FileOutputStream(photo)) {
            out.write(1);
        }
        return photo;
    }

    private void move(File photo, File destination) {
        IDirectory directory = Mockito.mock(IDirectory.class);
        Mockito.when(directory.getAbsolute()).thenReturn(destination.getAbsolutePath());
        commands.onMoveOrCopyDirectoryPick(true,
                new SelectedFiles(new String[]{photo.getAbsolutePath()}, new Long[]{1L}, null), directory);
    }

    private static void waitForFile(File file) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (!file.exists() && (System.currentTimeMillis() < end)) Thread.sleep(20);
        assertTrue("the file must be moved", file.exists());
    }

    @Test
    public void move_doesNotUseTheUiThread_andUpdatesTheGuiAfterwards() throws Exception {
        File photo = createPhoto();
        File destination = folder.newFolder("dest");
        move(photo, destination);

        assertNotNull("a service must keep the app alive",
                Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService());
        // the ui thread does nothing here, and still the file arrives
        waitForFile(new File(destination, "a.jpg"));
        assertFalse(photo.exists());

        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while ((guiThread.get() == null) && (System.currentTimeMillis() < end)) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(20);
        }
        assertEquals("gui updates belong to the ui thread", Looper.getMainLooper().getThread(), guiThread.get());
    }

    @Test
    public void closedScreen_moveStillCompletes() throws Exception {
        File photo = createPhoto();
        File destination = folder.newFolder("dest");
        move(photo, destination);
        commands.setContext(null);

        waitForFile(new File(destination, "a.jpg"));
        Thread.sleep(200);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertNull("a closed screen must not be updated", guiThread.get());
    }
}
