/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Fragment;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.DocumentExportProvider;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.settings.preference.DocumentOperation;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowToast;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;

/** Saving a report through the phone's file picker, and every way that can go wrong. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35})
@SuppressWarnings("deprecation")
public class ReportFileTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private static final String TEXT = "### Requested behavior and trigger\n\n\"Für dich\"\n";
    private static final String FILE_APP_IS_BUSY =
            "The file app still has the last file. Try again once it lets go, or restart TikTok.";

    /** A phone whose file picker is missing. */
    public static class NoPicker extends Activity {
        @Override public void startActivityForResult(Intent intent, int request, Bundle options) {
            throw new ActivityNotFoundException();
        }

        @Override public void startActivityFromFragment(Fragment fragment, Intent intent, int request, Bundle options) {
            throw new ActivityNotFoundException();
        }
    }

    private ActivityController<Activity> controller;
    private Activity activity;
    private DocumentExportProvider files;

    @Before public void setUp() {
        controller = Robolectric.buildActivity(Activity.class).setup().visible();
        activity = controller.get();
        files = DocumentExportProvider.register(activity);
        ShadowToast.reset();
    }

    private static Fragment request(Activity activity) {
        activity.getFragmentManager().executePendingTransactions();
        return activity.getFragmentManager().findFragmentByTag("hushfeed_element_report");
    }

    private void save() {
        ReportFile.save(activity, "hushfeed-element-live-event.txt", TEXT);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void answer(int result, Intent data) {
        request(activity).onActivityResult(shadowOf(activity).getNextStartedActivityForResult().requestCode, result, data);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void pickFile() {
        answer(Activity.RESULT_OK, new Intent().setData(files.uri));
    }

    private static void awaitFile() throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (DocumentOperation.busy(DocumentOperation.Kind.ELEMENT_REPORT) && System.nanoTime() < deadline) Thread.sleep(5);
        assertFalse("the file worker never returned", DocumentOperation.busy(DocumentOperation.Kind.ELEMENT_REPORT));
        Utils.awaitBackgroundTasksForTests();
        shadowOf(Looper.getMainLooper()).idle();
    }

    private String written() throws Exception {
        return new String(Files.readAllBytes(files.file.toPath()), StandardCharsets.UTF_8);
    }

    @Test public void theReportGoesWhereThePickerSays() throws Exception {
        save();
        ShadowActivity.IntentForResult asked = shadowOf(activity).peekNextStartedActivityForResult();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, asked.intent.getAction());
        assertTrue(asked.intent.hasCategory(Intent.CATEGORY_OPENABLE));
        assertEquals("text/plain", asked.intent.getType());
        assertEquals("hushfeed-element-live-event.txt", asked.intent.getStringExtra(Intent.EXTRA_TITLE));
        assertNull("not before it's written", ShadowToast.getTextOfLatestToast());

        pickFile();
        awaitFile();
        assertEquals(TEXT, written());
        assertEquals("Report saved", ShadowToast.getTextOfLatestToast());
        assertNull(request(activity));
    }

    @Test public void aSecondTapWaitsForTheFirstPicker() {
        save();
        save();

        assertNotNull(shadowOf(activity).getNextStartedActivityForResult());
        assertNull(shadowOf(activity).getNextStartedActivityForResult());
    }

    @Test public void cancellingWritesNothingAndSaysNothing() throws Exception {
        save();
        answer(Activity.RESULT_CANCELED, null);
        awaitFile();

        assertEquals(0, files.openCalls.get());
        assertNull(ShadowToast.getTextOfLatestToast());
        assertNull(request(activity));
        save();
        assertNotNull("ready for another try", shadowOf(activity).getNextStartedActivityForResult());
    }

    @Test public void aWriteThatFailsTakesItsEmptyFileAwayAgain() throws Exception {
        files.failOpen = true;
        save();
        pickFile();
        awaitFile();

        assertFalse(files.exists);
        assertEquals("The report couldn't be saved. Try again.", ShadowToast.getTextOfLatestToast());
    }

    @Test public void aFileThatCantBeRemovedIsSaid() throws Exception {
        files.readOnlyWrites = true;
        files.refuseDeletion = true;
        save();
        pickFile();
        awaitFile();

        assertEquals(1, files.deleteCalls);
        assertEquals("The report couldn't be saved. Try again. The partial file couldn't be removed. "
                + "Delete it from the folder you chose.", ShadowToast.getTextOfLatestToast());
    }

    @Test public void aFileToReplaceKeepsWhatItHeldWhenItCantBeOpened() throws Exception {
        files.contents("an older report".getBytes(StandardCharsets.UTF_8));
        files.failOpen = true;
        save();
        pickFile();
        awaitFile();

        assertEquals("an older report", written());
        assertEquals(0, files.deleteCalls);
    }

    @Test public void aPhoneWithoutAFilePickerSaysSo() {
        Activity none = Robolectric.buildActivity(NoPicker.class).setup().visible().get();
        ReportFile.save(none, "hushfeed-element.txt", TEXT);
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals("Couldn't open the file picker to export. Try again.", ShadowToast.getTextOfLatestToast());
        assertNull(request(none));
    }

    @Test public void aFileAppThatHangsIsSaidAndTheNextReportWaitsForIt() throws Exception {
        CountDownLatch release = files.holdOpens();
        try {
            save();
            pickFile();
            assertTrue(files.awaitOpening());
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(DocumentOperation.stallMillisForTests()));
            assertEquals(FILE_APP_IS_BUSY, ShadowToast.getTextOfLatestToast());

            ShadowToast.reset();
            save();
            pickFile();
            assertEquals(FILE_APP_IS_BUSY, ShadowToast.getTextOfLatestToast());
            assertEquals("only the first one", 1, files.openCalls.get());
        } finally {
            release.countDown();
        }
        awaitFile();
    }

    @Test public void aReportOutlivesTikTokEndingUnderThePicker() throws Exception {
        save();
        int code = shadowOf(activity).getNextStartedActivityForResult().requestCode;
        Bundle state = new Bundle();
        controller.pause().stop().saveInstanceState(state).destroy();

        Activity again = Robolectric.buildActivity(Activity.class).setup(state).get();
        assertNull("it already asked", shadowOf(again).getNextStartedActivityForResult());
        request(again).onActivityResult(code, Activity.RESULT_OK, new Intent().setData(files.uri));
        awaitFile();
        assertEquals(TEXT, written());
        assertEquals("Report saved", ShadowToast.getTextOfLatestToast());
    }
}
