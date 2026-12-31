/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.*;

import android.app.Activity;

import app.morphe.extension.shared.settings.PausedProcess;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.PreferenceCommitFailure;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.settings.Settings;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Map;

/** What a start does about the changes edit mode was still trying out when TikTok ended. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35})
public class EditRecoveryTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private int size;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        size = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
    }

    @After public void tearDown() throws Exception {
        PausedProcess.set(false);
        EditRecovery.forget();
        Settings.EDIT_MODE.resetToDefault();
        Settings.HIDE_FEED_CAPTION.resetToDefault();
        Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
        Settings.VIDEO_BUTTONS_PLACE.resetToDefault();
        EditModeTestScreen.reset();
    }

    private static boolean isNoted() {
        return Setting.preferences.preferences.contains(EditRecovery.KEY);
    }

    private static void note(String text) {
        assertTrue(Setting.preferences.preferences.edit().putString(EditRecovery.KEY, text).commit());
    }

    /** Changes a size and leaves it unsaved, the way TikTok ending would. */
    private void changeSize() {
        assertFalse("the row saves it", new EditSession().hold(Settings.FEED_AUTHOR_TEXT_SIZE, size + 20, false));
        assertTrue("noted before the row saves it", isNoted());
        assertTrue(Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 20));
    }

    @Test public void theNextStartPutsItBackOnce() {
        changeSize();
        EditRecovery.restore();
        assertEquals(size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse(isNoted());

        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 10);
        EditRecovery.restore();
        assertEquals("a change made since", size + 10, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
    }

    @Test public void everySettingGoesBackToItsFirstValue() {
        Settings.HIDE_FEED_CAPTION.save(true);
        EditSession session = new EditSession();
        session.hold(Settings.HIDE_FEED_CAPTION, false, false);
        Settings.HIDE_FEED_CAPTION.save(false);
        session.hold(Settings.VIDEO_BUTTONS_PLACE, "left", false);
        Settings.VIDEO_BUTTONS_PLACE.save("left");
        session.remember(Settings.FEED_AUTHOR_TEXT_SIZE, size);
        for (int next : new int[] {size + 10, size + 20}) {
            session.hold(Settings.FEED_AUTHOR_TEXT_SIZE, next, false);
            Settings.FEED_AUTHOR_TEXT_SIZE.save(next);
        }
        EditRecovery.restore();
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());
        assertEquals(Settings.VIDEO_BUTTONS_PLACE.defaultValue, Settings.VIDEO_BUTTONS_PLACE.savedValue());
        assertEquals(size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
    }

    @Test public void aSessionThatEndedLeavesNothingToPutBack() {
        EditSession session = new EditSession();
        session.hold(Settings.FEED_AUTHOR_TEXT_SIZE, size + 20, false);
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 20);
        assertTrue(session.end());
        assertFalse(isNoted());
        EditRecovery.restore();
        assertEquals(size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertTrue("nothing is noted, so nothing is in the way", new EditSession().end());
    }

    @Test public void aNoteThatCantBeRemovedPutsNothingBack() throws Exception {
        changeSize();
        try (PreferenceCommitFailure failure = new PreferenceCommitFailure(keys -> keys.contains(EditRecovery.KEY), false)) {
            assertFalse(new EditSession().end());
            EditRecovery.restore();
        }
        assertEquals(size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
    }

    @Test public void aChangeStillGoesThroughWhenItCantBeNoted() throws Exception {
        for (boolean throwsException : new boolean[] {false, true}) {
            try (PreferenceCommitFailure failure = new PreferenceCommitFailure(
                    keys -> keys.contains(EditRecovery.KEY), throwsException)) {
                EditSession session = new EditSession();
                assertFalse(session.hold(Settings.FEED_AUTHOR_TEXT_SIZE, size + 20, false));
                Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 20);
                assertEquals(Map.of(Settings.FEED_AUTHOR_TEXT_SIZE, size), session.replaced());
            }
            Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
        }
    }

    @Test public void whatCantBeReadIsLeftAlone() {
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 20);
        Settings.HIDE_FEED_CAPTION.save(true);
        for (String broken : new String[] {"", "not a note", "[]", "{\"feed\""}) {
            note(broken);
            EditRecovery.restore();
            assertFalse(broken, isNoted());
            assertEquals(broken, size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        }
        note("{\"a_setting_that_is_gone\":true,\"" + Settings.FEED_AUTHOR_TEXT_SIZE.key + "\":\"wide\",\""
                + Settings.HIDE_FEED_CAPTION.key + "\":false}");
        EditRecovery.restore();
        assertEquals("not a number", size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse("the rest still goes back", Settings.HIDE_FEED_CAPTION.savedValue());
    }

    @Test public void theFirstMainActivityOfARunDoesItWhateverEditModeIsSetTo() {
        Settings.EDIT_MODE.save(false);
        PausedProcess.set(true);
        changeSize();
        EditMode.onMainActivityCreate(Robolectric.setupActivity(Activity.class));
        assertEquals(size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());

        changeSize();
        EditMode.onMainActivityCreate(Robolectric.setupActivity(Activity.class));
        assertEquals("the section is still open", size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
    }
}
