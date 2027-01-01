/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.PausedProcess;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.PreferenceCommitFailure;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.privacy.AppLock;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.SettingsActionBanner;
import app.morphe.extension.tiktok.wellbeing.SessionLockOverlay;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** What the user hears about unsaved changes that are gone, and when they can hear it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class UnsavedNoticeTest {
    private static final String DROPPED = "Edit mode closed. Your changes weren't saved.",
            RECOVERED = "TikTok closed in edit mode. Unsaved changes were undone.",
            KEPT = "Couldn't undo your changes. Check Hushfeed settings.";

    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private final List<String> notices = new ArrayList<>();
    private ActivityController<MainActivity> controller;
    private FakeTikTok tikTok;
    private int size;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        size = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        show(start());
        // It starts listening when it's loaded, which a settings page does, and only one can listen.
        Class.forName("app.morphe.extension.tiktok.download.MediaJobScheduler");
        Utils.setToastObserver(notices::add);
    }

    @After public void tearDown() throws Exception {
        lock(false);
        PausedProcess.set(false);
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        UnsavedNotice.resetForTests();
        Utils.setToastObserver(null);
        EditRecovery.forget();
        Settings.EDIT_MODE.resetToDefault();
        Settings.HIDE_FEED_CAPTION.resetToDefault();
        Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
    }

    /** TikTok in a new process, before its first screen shows. */
    private ActivityController<MainActivity> start() {
        ReflectionHelpers.setStaticField(EditMode.class, "followed", new WeakReference<>(null));
        UnsavedNotice.resetForTests();
        ActivityController<MainActivity> starting = Robolectric.buildActivity(MainActivity.class).create();
        EditMode.onMainActivityCreate(starting.get());
        return starting;
    }

    private void show(ActivityController<MainActivity> starting) {
        controller = starting.start().postCreate(null).resume().visible().windowFocusChanged(true);
        tikTok = new FakeTikTok(controller.get());
        EditModeTestScreen.idle(50);
    }

    /** A section open over the feed, and with {@code changed} an unsaved change in it. */
    private void edit(boolean changed) {
        View screen = tikTok.activity.getWindow().getDecorView();
        tikTok.feed(screen.getWidth(), screen.getHeight());
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        EditModeTestScreen.idle(300);
        outline(Section.VIDEO_INFO).performClick();
        EditModeTestScreen.idle(300);
        if (changed) size(size + 20);
    }

    /** Puts back what was changed, and says so if anything was. */
    private void assertCloses(boolean changed) throws Exception {
        settle();
        assertFalse(EditMode.isOpen());
        assertEquals(size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertEquals(changed ? List.of(DROPPED) : List.of(), notices);
        notices.clear();
    }

    private void assertQuiet() throws Exception {
        settle();
        assertFalse(EditMode.isOpen());
        assertEquals(List.of(), notices);
    }

    private static void lock(boolean locked) {
        ReflectionHelpers.setStaticField(AppLock.class, "locked", locked);
    }

    @Test public void anotherTikTokScreenOnTopSaysIt() throws Exception {
        for (boolean changed : new boolean[] {true, false}) {
            edit(changed);
            controller.pause();
            assertEquals(List.of(), notices);
            ActivityController<DetailActivity> video = EditModeTestScreen.show(DetailActivity.class);
            assertCloses(changed);
            video.pause().stop().destroy();
            controller.resume();
            EditModeTestScreen.idle(300);
            assertEquals("once", List.of(), notices);
        }
    }

    @Test public void behindTheAppLockItWaitsUntilTheLockIsGone() throws Exception {
        for (boolean changed : new boolean[] {true, false}) {
            edit(changed);
            lock(true);
            EditMode.close();
            assertQuiet();
            controller.pause().resume();
            assertQuiet();
            lock(false);
            EditMode.uncovered();
            assertCloses(changed);
        }
    }

    @Test public void behindTheDailyPanelItWaitsUntilThePanelIsGone() throws Exception {
        for (boolean changed : new boolean[] {true, false}) {
            edit(changed);
            View panel = new View(tikTok.activity);
            tikTok.activity.addContentView(panel, new ViewGroup.LayoutParams(300, 300));
            ReflectionHelpers.setStaticField(SessionLockOverlay.class, "overlayReference", new WeakReference<>(panel));
            EditMode.close();
            assertQuiet();
            ReflectionHelpers.setStaticField(SessionLockOverlay.class, "overlayReference", new WeakReference<>(null));
            EditMode.uncovered();
            assertCloses(changed);
        }
    }

    @Test @Config(sdk = 35) public void afterPictureInPictureItWaitsForTheWholeScreen() throws Exception {
        for (boolean changed : new boolean[] {true, false}) {
            edit(changed);
            controller.pause();
            ReflectionHelpers.setField(Shadows.shadowOf(tikTok.activity), "isInPictureInPictureMode", true);
            EditModeWindow.shown().onPictureInPictureModeChanged(true, new Configuration());
            assertQuiet();
            controller.resume();
            assertQuiet();
            controller.pause();
            ReflectionHelpers.setField(Shadows.shadowOf(tikTok.activity), "isInPictureInPictureMode", false);
            controller.resume();
            assertCloses(changed);
        }
    }

    @Test public void aScreenTikTokRebuildsSaysItOnTheNewOne() throws Exception {
        for (boolean changed : new boolean[] {true, false}) {
            edit(changed);
            controller.recreate();
            assertCloses(changed);
            tikTok = new FakeTikTok(controller.get());
        }
    }

    @Test public void aScreenThatGoesAwayLeavesItToTheNextOne() throws Exception {
        for (boolean changed : new boolean[] {true, false}) {
            edit(changed);
            controller.pause().stop().destroy();
            assertQuiet();
            show(Robolectric.buildActivity(MainActivity.class).create());
            assertCloses(changed);
        }
    }

    @Test public void whatTheUserSavesOrDiscardsNeedsNoNotice() throws Exception {
        edit(true);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        button("Save").performClick();
        EditMode.close();
        assertQuiet();
        assertEquals("it still goes through", size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());

        Settings.HIDE_FEED_CAPTION.resetToDefault();
        Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
        edit(true);
        button("Close").performClick();
        answer(AlertDialog.BUTTON_NEGATIVE, "Discard");
        EditMode.close();
        assertQuiet();
        assertEquals(size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
    }

    @Test public void aSaveThatFailsWhileEditModeClosesIsUndoneAndToldOnce() throws Exception {
        for (boolean failsFirst : new boolean[] {false, true}) {
            edit(true);
            pick("Caption");
            tap(Settings.HIDE_FEED_CAPTION);
            try (PreferenceCommitFailure failure = new PreferenceCommitFailure(
                    keys -> keys.contains(Settings.HIDE_FEED_CAPTION.key), false)) {
                button("Save").performClick();
                if (failsFirst) Utils.awaitBackgroundTasksForTests();
                EditMode.close();
                // The save that fails, then the undo.
                settle();
                assertCloses(true);
            }
            assertFalse(Settings.HIDE_FEED_CAPTION.savedValue());
            assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));
        }
    }

    @Test public void valuesThatStayAreNeverCalledUndone() throws Exception {
        edit(true);
        try (PreferenceCommitFailure failure = new PreferenceCommitFailure(
                keys -> keys.contains(Settings.FEED_AUTHOR_TEXT_SIZE.key), false)) {
            EditMode.close();
            settle();
        }
        assertEquals(List.of(KEPT), notices);
        assertEquals(size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 6);
        show(start());
        assertEquals("what the user made of it stays", size + 6, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertEquals(List.of(KEPT), notices);
    }

    @Test public void overHushfeedsSettingsItsTheirOwnBanner() throws Exception {
        edit(true);
        controller.pause();
        ActivityController<DetailActivity> settings = Robolectric.buildActivity(DetailActivity.class).create();
        settings.get().findViewById(android.R.id.content).setTag(SettingsActionBanner.CONTENT_ROOT_TAG);
        settings.start().resume().visible();
        settle();
        assertEquals(List.of(), notices);
        assertNotNull(EditModeWindowTest.withText(settings.get().getWindow().getDecorView(), DROPPED));
    }

    /** Changes a size and leaves it unsaved, the way TikTok ending does. */
    private void die() {
        new EditSession().hold(Settings.FEED_AUTHOR_TEXT_SIZE, size + 20, false);
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 20);
    }

    @Test public void theStartAfterTikTokDiedSaysItOnceOnItsFirstScreen() throws Exception {
        die();
        ActivityController<MainActivity> starting = start();
        EditModeTestScreen.idle(300);
        assertEquals("there's no screen yet", List.of(), notices);
        show(starting);
        assertEquals(List.of(RECOVERED), notices);
        assertEquals(size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        controller.pause().resume();
        show(start());
        assertEquals("once", List.of(RECOVERED), notices);
    }

    @Test public void behindALockAtTheStartItWaitsToo() throws Exception {
        die();
        ActivityController<MainActivity> starting = start();
        lock(true);
        show(starting);
        assertEquals(List.of(), notices);
        lock(false);
        EditMode.uncovered();
        assertEquals(List.of(RECOVERED), notices);
    }

    /** Follows TikTok's screens the way the app lock does, which can hear of one after edit mode has. */
    private static final class LocksOnce implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityResumed(Activity resumed) {
            resumed.getApplication().unregisterActivityLifecycleCallbacks(this);
            lock(true);
        }

        @Override public void onActivityCreated(Activity created, Bundle state) { }
        @Override public void onActivityStarted(Activity started) { }
        @Override public void onActivityPaused(Activity paused) { }
        @Override public void onActivityStopped(Activity stopped) { }
        @Override public void onActivitySaveInstanceState(Activity saved, Bundle state) { }
        @Override public void onActivityDestroyed(Activity destroyed) { }
    }

    @Test public void aLockThatGoesUpWithTheScreenHoldsItBack() throws Exception {
        die();
        ActivityController<MainActivity> starting = start();
        starting.get().getApplication().registerActivityLifecycleCallbacks(new LocksOnce());
        show(starting);
        assertEquals(List.of(), notices);
        lock(false);
        EditMode.uncovered();
        assertEquals(List.of(RECOVERED), notices);
    }

    @Test public void aPauseOrTheSwitchDoesntHoldItBack() throws Exception {
        Settings.EDIT_MODE.save(false);
        PausedProcess.set(true);
        die();
        show(start());
        assertEquals(List.of(RECOVERED), notices);
    }

    @Test public void aNoteWithNothingDifferentInItIsNoNews() throws Exception {
        new EditSession().remember(Settings.FEED_AUTHOR_TEXT_SIZE, size);
        show(start());
        assertEquals(List.of(), notices);
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));

        new EditSession().remember(Settings.FEED_AUTHOR_TEXT_SIZE, size);
        try (PreferenceCommitFailure failure = new PreferenceCommitFailure(keys -> keys.contains(EditRecovery.KEY), false)) {
            show(start());
        }
        assertEquals("not even one that can't be removed", List.of(), notices);
    }

    @Test public void valuesTheStartCantPutBackAreNotCalledUndoneEither() throws Exception {
        for (String unwritable : new String[] {EditRecovery.KEY, Settings.FEED_AUTHOR_TEXT_SIZE.key}) {
            die();
            try (PreferenceCommitFailure failure = new PreferenceCommitFailure(keys -> keys.contains(unwritable), false)) {
                show(start());
            }
            assertEquals(size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
            assertEquals(unwritable, List.of(KEPT), notices);
            notices.clear();
        }
    }
}
