/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.*;

import app.morphe.extension.shared.settings.BooleanSetting;
import app.morphe.extension.shared.settings.IntegerSetting;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.SettingsRegistryRule;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Which changes wait for Save, and what's left of them when they're taken back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class EditSessionTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    @Rule public final SettingsRegistryRule settingsRegistry = new SettingsRegistryRule();
    private final EditSession session = new EditSession();
    private BooleanSetting hide, restart, child;
    private IntegerSetting size;

    @Before public void makeSettings() {
        hide = new BooleanSetting("edit_session_hide", false);
        restart = new BooleanSetting("edit_session_restart", false, true);
        child = new BooleanSetting("edit_session_child", false, Setting.parent(restart));
        size = new IntegerSetting("edit_session_size", 10);
    }

    private static boolean isSaved(Setting<?> setting) {
        return Setting.preferences.preferences.contains(setting.key);
    }

    @Test public void aHideWaitsAndTurningItOffDoesNot() {
        assertTrue(session.hold(hide, true, true));
        assertTrue(session.waits(hide));
        assertTrue(session.hides(hide));
        assertEquals(true, session.valueOf(hide));
        assertFalse("neither the file", isSaved(hide));
        assertFalse("nor the setting", hide.savedValue());
        assertTrue(session.isChanged());
        assertFalse(session.needsRestart());

        hide.save(true);
        assertFalse("turning it off is for the row to save", session.hold(hide, false, false));
        assertFalse(session.waits(hide));
    }

    @Test public void aChangeTakenBackLeavesNothingToSave() {
        session.hold(hide, true, true);
        assertTrue("there's nothing to save", session.hold(hide, false, false));
        assertFalse(session.waits(hide));
        assertFalse(session.hides(hide));
        assertFalse(session.isChanged());

        assertFalse(session.hold(size, 14, false));
        size.save(14);
        assertTrue(session.isChanged());
        assertFalse(session.hold(size, 10, false));
        size.save(10);
        assertFalse(session.isChanged());
    }

    @Test public void onlyARestartSettingThatReallyDiffersNeedsARestart() {
        assertFalse(session.hold(size, 14, false));
        size.save(14);
        assertFalse(session.needsRestart());
        assertTrue(session.hold(restart, true, false));
        assertFalse(restart.savedValue());
        assertFalse(session.hides(restart));
        assertTrue(session.needsRestart());
        session.hold(restart, false, false);
        assertFalse(session.needsRestart());
        assertTrue(session.isChanged());
    }

    @Test public void undoingOneChangeLeavesTheOthers() {
        assertFalse(session.isTouched());
        session.hold(hide, true, true);
        session.hold(restart, true, false);
        session.hold(size, 14, false);
        size.save(14);
        assertTrue(session.isChanged(hide) && session.isChanged(restart) && session.isChanged(size));

        assertEquals("what it goes back to", false, session.undo(hide));
        assertFalse(session.isChanged(hide) || session.waits(hide) || session.hides(hide));
        assertTrue(session.isChanged(restart) && session.waits(restart));
        assertEquals(10, session.undo(size));
        assertTrue("a saved one is for the row to save again", session.isChanged(size));
        size.save(10);
        session.undo(restart);
        assertFalse(session.isChanged() || session.needsRestart());
        assertTrue("it was", session.isTouched());
        assertFalse("nothing happened to this one", session.isChanged(child));
    }

    @Test public void aRowOnlyAWaitingSwitchOpensWaitsWithIt() {
        session.hold(restart, true, false);
        assertTrue(session.hold(child, true, false));
        assertTrue(session.waits(child));
        assertFalse(isSaved(child));
    }

    @Test public void aSettingAnotherRowChangedKeepsTheValueItHad() {
        size.save(14);
        session.remember(size, 10);
        session.remember(size, 14);
        assertTrue(session.isChanged());
        size.save(10);
        assertFalse(session.isChanged());
    }
}
