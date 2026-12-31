/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import static org.junit.Assert.*;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.preference.Preference;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BooleanSetting;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.shared.settings.preference.AbstractPreferenceFragment;
import app.morphe.extension.tiktok.PreferenceCommitFailure;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.SettingsRegistryRule;
import app.morphe.extension.tiktok.editmode.EditModeTestScreen;
import app.morphe.extension.tiktok.editmode.EditSession;
import app.morphe.extension.tiktok.inbox.AutoStreak;
import app.morphe.extension.tiktok.settings.Settings;

import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** The settings rows inside edit mode: what they save, what they hold back, and what they say about it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 28, 35}, qualifiers = "w360dp-h780dp-mdpi")
@SuppressWarnings("deprecation")
public class EditModeRowsTest implements EditModeRows.Host {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    @Rule public final SettingsRegistryRule settingsRegistry = new SettingsRegistryRule();
    private final List<Setting<?>> told = new ArrayList<>(), later = new ArrayList<>();
    private ActivityController<MainActivity> owner;
    private EditModeRows rows;
    private EditSession session;
    private boolean breaks;

    @Before public void openTheRows() throws Exception {
        EditModeTestScreen.withEveryPatch();
        owner = EditModeTestScreen.show(MainActivity.class);
        Utils.setContext(owner.get());
        rows = new EditModeRows();
        owner.get().getFragmentManager().beginTransaction().add(rows, "rows").commit();
        owner.get().getFragmentManager().executePendingTransactions();
        startOver();
    }

    @After public void close() {
        owner.close();
        for (Setting<?> setting : new ArrayList<>(told)) setting.resetToDefault();
        Settings.AUTO_STREAK_STATE.resetToDefault();
        EditModeTestScreen.reset();
        Utils.setActivity(null);
        AbstractPreferenceFragment.restartPending.clear();
    }

    @Override public void changing() {
        if (breaks) throw new IllegalStateException("broken");
    }

    @Override public void changed(Setting<?> setting) {
        told.add(setting);
    }

    @Override public String showsLater(Setting<?> setting) {
        return later.contains(setting) ? "Shows on the next video" : null;
    }

    private void startOver() {
        session = new EditSession();
        rows.open(session, this);
    }

    private void show(Setting<?>... settings) {
        List<SettingsPageRows.Row> wanted = new ArrayList<>();
        for (SettingsPageRows.Row row : rows.all()) if (Arrays.asList(settings).contains(row.setting())) wanted.add(row);
        assertFalse("the settings have a row", wanted.isEmpty());
        rows.show(wanted);
        idle();
    }

    private static void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    /** Lets a save in the background land. */
    private static void settle() throws Exception {
        Utils.awaitBackgroundTasksForTests();
        idle();
    }

    private Preference row(Setting<?> setting) {
        Preference row = rows.findPreference(setting.key);
        assertNotNull(setting.key + " is on the screen", row);
        return row;
    }

    private int place(Preference row) {
        ListView list = (ListView) rows.getView();
        for (int i = 0; i < list.getAdapter().getCount(); i++) if (list.getAdapter().getItem(i) == row) return i;
        throw new AssertionError(row + " isn't in the list");
    }

    private void tap(Preference row) {
        ListView list = (ListView) rows.getView();
        rows.getPreferenceScreen().onItemClick(list, null, place(row), 0);
        idle();
    }

    /** The row's lines as the list draws them. */
    private String drawn(Preference row) {
        ListView list = (ListView) rows.getView();
        View view = list.getAdapter().getView(place(row), null, list);
        TextView title = view.findViewById(android.R.id.title), summary = view.findViewById(android.R.id.summary);
        return title.getText() + "\n" + (summary.getVisibility() == View.VISIBLE ? summary.getText() : "");
    }

    private static boolean isSaved(Setting<?> setting) {
        return Setting.preferences.preferences.contains(setting.key);
    }

    @Test public void aSizeIsSavedAtOnce() {
        show(Settings.FEED_AUTHOR_TEXT_SIZE);
        NumberInputPreference row = (NumberInputPreference) row(Settings.FEED_AUTHOR_TEXT_SIZE);
        int before = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue(), after = before + 20;
        assertTrue(row.getOnPreferenceChangeListener().onPreferenceChange(row, String.valueOf(after)));
        row.setValue(String.valueOf(after));
        idle();
        assertEquals(after, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertTrue(told.contains(Settings.FEED_AUTHOR_TEXT_SIZE));
        assertTrue(session.isChanged());
        assertFalse(session.waits(Settings.FEED_AUTHOR_TEXT_SIZE));
    }

    @Test public void aHideWaitsForSaveAndTurningItOffDoesNot() {
        show(Settings.HIDE_FEED_CAPTION);
        tap(row(Settings.HIDE_FEED_CAPTION));
        assertTrue("the row shows it", ((TogglePreference) row(Settings.HIDE_FEED_CAPTION)).isChecked());
        assertFalse("the file doesn't have it", isSaved(Settings.HIDE_FEED_CAPTION));
        assertFalse("nor the setting", Settings.HIDE_FEED_CAPTION.savedValue());
        assertTrue(session.hides(Settings.HIDE_FEED_CAPTION));
        assertTrue(drawn(row(Settings.HIDE_FEED_CAPTION)).endsWith("\nHidden when you save"));
        assertTrue(told.contains(Settings.HIDE_FEED_CAPTION));

        tap(row(Settings.HIDE_FEED_CAPTION));
        assertFalse(session.isChanged());
        assertFalse(drawn(row(Settings.HIDE_FEED_CAPTION)).contains("Hidden when you save"));

        Settings.HIDE_FEED_CAPTION.save(true);
        startOver();
        show(Settings.HIDE_FEED_CAPTION);
        tap(row(Settings.HIDE_FEED_CAPTION));
        assertFalse("showing it again is saved at once", Settings.HIDE_FEED_CAPTION.savedValue());
        assertTrue(session.isChanged());
    }

    @Test public void aRestartSettingWaitsAndNothingAsksForTheRestartYet() {
        show(Settings.ENABLE_LONG_PRESS_SPEED_LOCK);
        assertTrue(Settings.ENABLE_LONG_PRESS_SPEED_LOCK.rebootApp);
        tap(row(Settings.ENABLE_LONG_PRESS_SPEED_LOCK));
        assertFalse(isSaved(Settings.ENABLE_LONG_PRESS_SPEED_LOCK));
        assertTrue(session.needsRestart());
        assertTrue(drawn(row(Settings.ENABLE_LONG_PRESS_SPEED_LOCK)).endsWith("\nShows after a restart"));
        assertTrue(AbstractPreferenceFragment.restartPending.isEmpty());
    }

    @Test public void theBoxesOfAChecklistWaitOneByOne() {
        List<SettingsPageRows.Row> boxes = new ArrayList<>();
        for (SettingsPageRows.Row row : rows.all()) if (row.hides && row.box != null) boxes.add(row);
        SettingsPageRows.Row first = boxes.get(0), second = boxes.get(1);
        assertEquals(first.key, second.key);
        BooleanSetting shown = (BooleanSetting) first.setting(), hidden = (BooleanSetting) second.setting();
        hidden.save(true);
        rows.show(boxes.subList(0, 1));
        idle();
        SwitchListPreference list = (SwitchListPreference) rows.findPreference(first.key);
        tap(list);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(dialog).clickOnItem(0);
        Shadows.shadowOf(dialog).clickOnItem(1);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertFalse(dialog.isShowing());
        assertFalse("shown again at once", hidden.savedValue());
        assertFalse("still there until Save", shown.savedValue());
        assertTrue(session.hides(shown));
        assertTrue(drawn(list).contains("Hidden: " + first.title));
        assertTrue(drawn(list).endsWith("\nHidden when you save"));

        tap(list);
        dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue("the box shows what was picked", dialog.getListView().isItemChecked(0));
        dialog.dismiss();
    }

    @Test public void aSwitchComesWithTheRowsUnderItAndOpensThemWhileItWaits() {
        BooleanSetting parent = Settings.HIDE_CLEAR_DISPLAY_CONTROLS, child = Settings.KEEP_CLEAR_DISPLAY_SEEK_BAR;
        assertEquals(List.of(parent), child.getParentSettings());
        show(child);
        assertFalse(row(child).isEnabled());
        assertTrue(row(parent).getOrder() < row(child).getOrder());
        assertTrue(drawn(row(child)).contains(row(parent).getTitle()));

        tap(row(parent));
        assertFalse(parent.savedValue());
        assertTrue("open before the switch over it is saved", row(child).isEnabled());
        assertFalse(drawn(row(child)).contains(row(parent).getTitle()));
        tap(row(child));
        assertTrue(session.waits(child));
        assertFalse(isSaved(child));

        show(child);
        assertTrue("picking another element and coming back keeps both",
                ((TogglePreference) row(parent)).isChecked() && ((TogglePreference) row(child)).isChecked());
        assertTrue(row(child).isEnabled());
        tap(row(parent));
        assertFalse(row(child).isEnabled());
    }

    @Test public void whatARowChangesBesidesItselfIsRememberedToo() {
        Settings.FILL_VIDEO_TO_SCREEN.save(true);
        show(Settings.FIT_VIDEO_TO_SCREEN, Settings.FILL_VIDEO_TO_SCREEN);
        tap(row(Settings.FIT_VIDEO_TO_SCREEN));
        assertTrue(Settings.FIT_VIDEO_TO_SCREEN.savedValue());
        assertFalse("only one of them sizes the video", Settings.FILL_VIDEO_TO_SCREEN.savedValue());
        assertTrue(told.contains(Settings.FILL_VIDEO_TO_SCREEN));
        Settings.FIT_VIDEO_TO_SCREEN.save(false);
        assertTrue("the other one is still off", session.isChanged());
        Settings.FILL_VIDEO_TO_SCREEN.save(true);
        assertFalse(session.isChanged());
    }

    @Test @Config(sdk = 35) public void aSwitchAnotherRowTurnsOffStopsWaiting() {
        show(Settings.FIT_VIDEO_TO_SCREEN, Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN);
        tap(row(Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN));
        assertTrue(session.waits(Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN));
        tap(row(Settings.FIT_VIDEO_TO_SCREEN));
        assertFalse(((TogglePreference) row(Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN)).isChecked());
        assertFalse(session.waits(Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN));
        assertFalse(session.needsRestart());
    }

    @Test public void aRowThatSavesWithoutAskingIsRememberedAllTheSame() {
        show(Settings.HIDE_FEED_CAPTION);
        ((TogglePreference) row(Settings.HIDE_FEED_CAPTION)).setChecked(true);
        idle();
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());
        assertTrue(session.isChanged());
        Settings.HIDE_FEED_CAPTION.save(false);
        assertFalse(session.isChanged());
    }

    private SettingsPageRows.Row editor() {
        for (SettingsPageRows.Row row : rows.all()) if (row.setting() == null && row.box == null) return row;
        throw new AssertionError("no row needs its own page");
    }

    @Test public void aRowThatNeedsItsOwnPageLeadsThere() {
        SettingsPageRows.Row editor = editor();
        rows.show(List.of(editor));
        idle();
        Preference link = rows.getPreferenceScreen().getPreference(1);
        assertSame(Preference.class, link.getClass());
        assertTrue(link.isEnabled());
        tap(link);
        Intent opened = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(opened);
        assertTrue(opened.getExtras().toString(), opened.getExtras().toString().contains(editor.key));
        assertTrue(opened.getExtras().toString().contains(editor.page.name()));

        owner.pause().stop().restart().start().resume();
        idle();
        assertNotSame("built again, since that page may have changed it", link, rows.getPreferenceScreen().getPreference(1));
        assertEquals(2, rows.getPreferenceScreen().getPreferenceCount());
    }

    @Test public void whatThatPageChangesIsntForThisSessionToUndo() {
        List<SettingsPageRows.Row> both = new ArrayList<>(List.of(editor()));
        for (SettingsPageRows.Row row : rows.all()) if (row.setting() == Settings.FEED_AUTHOR_TEXT_SIZE) both.add(row);
        rows.show(both);
        idle();
        for (Preference row : SettingsPageIndex.allRows(rows.getPreferenceScreen())) {
            if (row.getClass() == Preference.class) tap(row);
        }
        owner.pause().stop();
        int size = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue() + 20;
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size);
        idle();
        assertFalse(session.isChanged());
        assertTrue(told.isEmpty());

        owner.restart().start().resume();
        idle();
        NumberInputPreference row = (NumberInputPreference) row(Settings.FEED_AUTHOR_TEXT_SIZE);
        assertTrue(drawn(row), drawn(row).contains(String.valueOf(size)));
        assertTrue(row.getOnPreferenceChangeListener().onPreferenceChange(row, String.valueOf(size + 10)));
        row.setValue(String.valueOf(size + 10));
        idle();
        assertEquals("Discard goes back to what that page set", size, session.replaced().get(Settings.FEED_AUTHOR_TEXT_SIZE));
    }

    @Test public void aLongListIsFoldedUnderItsHeadings() {
        List<SettingsPageRows.Row> many = new ArrayList<>();
        for (SettingsPageRows.Row row : rows.all()) {
            if (row.page == TikTokPreferenceFragment.Section.PLAYBACK) many.add(row);
        }
        assertTrue(many.size() > EditModeRows.LONG_LIST);
        rows.show(many);
        idle();
        ListView list = (ListView) rows.getView();
        int folded = list.getAdapter().getCount();
        assertEquals(rows.getPreferenceScreen().getPreferenceCount(), folded);
        SettingsMenuPreference first = (SettingsMenuPreference) rows.getPreferenceScreen().getPreference(0);
        assertFalse(first.isExpanded());
        int inside = first.getPreferenceCount();
        assertTrue(inside > 0);
        tap(first);
        assertEquals(folded + inside, list.getAdapter().getCount());

        rows.show(many);
        idle();
        assertEquals("still open", folded + inside, list.getAdapter().getCount());
        for (int i = 0; i < list.getAdapter().getCount(); i++) list.getAdapter().getView(i, null, list);
        rows.show(many.subList(0, 1));
        idle();
        assertTrue(rows.getPreferenceScreen().getPreference(0) instanceof SectionHeadingPreference);
    }

    @Test public void savingWritesWhatWaitedAndTheSettingsKnowOfTheRestart() throws Exception {
        show(Settings.HIDE_FEED_CAPTION, Settings.ENABLE_LONG_PRESS_SPEED_LOCK);
        tap(row(Settings.HIDE_FEED_CAPTION));
        tap(row(Settings.ENABLE_LONG_PRESS_SPEED_LOCK));
        List<Boolean> answers = new ArrayList<>();
        rows.save(answers::add);
        assertTrue("not before it's on the disk", answers.isEmpty());
        settle();
        assertEquals(List.of(true), answers);
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());
        assertTrue(Settings.ENABLE_LONG_PRESS_SPEED_LOCK.savedValue());
        assertEquals(Set.of(Settings.ENABLE_LONG_PRESS_SPEED_LOCK.key), AbstractPreferenceFragment.restartPending);
        assertFalse(AbstractPreferenceFragment.settingImportInProgress);
    }

    @Test public void undoingPutsBackWhatWasSavedAtOnce() throws Exception {
        int before = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        show(Settings.FEED_AUTHOR_TEXT_SIZE, Settings.HIDE_FEED_CAPTION);
        Preference size = row(Settings.FEED_AUTHOR_TEXT_SIZE);
        assertTrue(size.getOnPreferenceChangeListener().onPreferenceChange(size, String.valueOf(before + 20)));
        ((NumberInputPreference) size).setValue(String.valueOf(before + 20));
        idle();
        tap(row(Settings.HIDE_FEED_CAPTION));
        assertEquals(before + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        List<Boolean> answers = new ArrayList<>();
        rows.undo(session, answers::add);
        settle();
        assertEquals(List.of(true), answers);
        assertEquals(before, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse(isSaved(Settings.HIDE_FEED_CAPTION));
    }

    @Test @Config(sdk = 35) public void undoingHasTheRowActOnTheOldValueToo() throws Exception {
        ShadowAlarmManager alarms = Shadows.shadowOf((AlarmManager) owner.get().getSystemService(Context.ALARM_SERVICE));
        Settings.AUTO_STREAK.save(true);
        AutoStreak.settingsChanged(owner.get(), true);
        settle();
        assertNotNull(alarms.peekNextScheduledAlarm());
        show(Settings.AUTO_STREAK);
        tap(row(Settings.AUTO_STREAK));
        settle();
        assertNull("turned off at once", alarms.peekNextScheduledAlarm());

        rows.undo(session, all -> { });
        settle();
        settle();
        assertTrue(Settings.AUTO_STREAK.savedValue());
        assertNotNull(alarms.peekNextScheduledAlarm());
    }

    private SettingsPageRows.Row likeBox() {
        for (SettingsPageRows.Row row : rows.all()) {
            if ("Like".equals(row.title) && "feed_right_column_hides".equals(row.key)) return row;
        }
        throw new AssertionError("no box for the Like button");
    }

    @Test public void aChangeThatBreaksOffIsntMade() {
        SettingsPageRows.Row like = likeBox();
        show(Settings.HIDE_FEED_CAPTION, like.setting());
        breaks = true;
        tap(row(Settings.HIDE_FEED_CAPTION));
        assertFalse(((TogglePreference) row(Settings.HIDE_FEED_CAPTION)).isChecked());

        tap(rows.findPreference(like.key));
        AlertDialog checklist = ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(checklist).clickOnItem(0);
        checklist.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Couldn't save these choices. Try again.", ShadowToast.getTextOfLatestToast());
        assertFalse(session.isChanged());
        assertTrue(told.isEmpty());
    }

    @Test public void aDialogThatOutlastsEditModeChangesNothing() {
        SettingsPageRows.Row like = likeBox();
        show(Settings.FEED_AUTHOR_TEXT_SIZE, like.setting());
        Preference size = row(Settings.FEED_AUTHOR_TEXT_SIZE), boxes = rows.findPreference(like.key);
        rows.getPreferenceScreen().onItemClick((ListView) rows.getView(), null, place(boxes), 0);
        idle();
        AlertDialog checklist = ShadowAlertDialog.getLatestAlertDialog();
        owner.get().getFragmentManager().beginTransaction().remove(rows).commit();
        owner.get().getFragmentManager().executePendingTransactions();
        idle();

        assertFalse(size.getOnPreferenceChangeListener().onPreferenceChange(size, "30"));
        Shadows.shadowOf(checklist).clickOnItem(checklist.getListView().getCount() - 1);
        checklist.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertFalse(checklist.isShowing());
        assertEquals("Couldn't save these choices. Try again.", ShadowToast.getTextOfLatestToast());
        assertFalse(session.isChanged());
        assertTrue(told.isEmpty());
    }

    @Test public void aSaveThatFailsWritesNothingAndEverythingStillWaits() throws Exception {
        show(Settings.HIDE_FEED_CAPTION, Settings.ENABLE_LONG_PRESS_SPEED_LOCK);
        tap(row(Settings.HIDE_FEED_CAPTION));
        tap(row(Settings.ENABLE_LONG_PRESS_SPEED_LOCK));
        List<Boolean> answers = new ArrayList<>();
        for (boolean throwsException : new boolean[] {false, true}) {
            try (PreferenceCommitFailure failure = new PreferenceCommitFailure(
                    keys -> keys.contains(Settings.HIDE_FEED_CAPTION.key), throwsException)) {
                rows.save(answers::add);
                settle();
            }
            assertFalse(Settings.HIDE_FEED_CAPTION.savedValue());
            assertFalse(Settings.ENABLE_LONG_PRESS_SPEED_LOCK.savedValue());
            assertTrue(session.waits(Settings.HIDE_FEED_CAPTION) && session.waits(Settings.ENABLE_LONG_PRESS_SPEED_LOCK));
            assertTrue(AbstractPreferenceFragment.restartPending.isEmpty());
            assertFalse(AbstractPreferenceFragment.settingImportInProgress);
        }
        assertEquals(List.of(false, false), answers);
    }

    @Test public void aChangeThatDidntShowSaysWhenItWill() {
        show(Settings.FEED_AUTHOR_TEXT_SIZE);
        assertFalse(drawn(row(Settings.FEED_AUTHOR_TEXT_SIZE)).contains("Shows on the next video"));
        later.add(Settings.FEED_AUTHOR_TEXT_SIZE);
        rows.refreshNotes();
        assertTrue(drawn(row(Settings.FEED_AUTHOR_TEXT_SIZE)).endsWith("\nShows on the next video"));
    }
}
