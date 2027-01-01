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
import android.preference.DialogPreference;
import android.preference.Preference;
import android.view.View;
import android.view.ViewGroup;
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
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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
    private View picture;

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

    @Override public String hiddenBy(Setting<?> setting) {
        return null;
    }

    @Override public View picture(Context context) {
        return picture;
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

    /** Android 6 saves a text when it's shown, if it never was. */
    @Test public void showingARowChangesNothing() {
        show(Settings.CUSTOM_SPEEDS, Settings.HOLD_SPEED_CUSTOM, Settings.FEED_AUTHOR_TEXT_SIZE);
        assertFalse(session.isTouched());
        assertEquals(List.of(), told);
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

    private List<SettingsPageRows.Row> of(TikTokPreferenceFragment.Section page) {
        List<SettingsPageRows.Row> its = new ArrayList<>();
        for (SettingsPageRows.Row row : rows.all()) if (row.page == page) its.add(row);
        return its;
    }

    private int search(List<SettingsPageRows.Row> in, String query) {
        int found = rows.search(in, query);
        idle();
        return found;
    }

    /** The titles in the list, with a dash before each heading. */
    private List<String> listed() {
        List<String> titles = new ArrayList<>();
        ListView list = (ListView) rows.getView();
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            Preference row = (Preference) list.getAdapter().getItem(i);
            titles.add((row.isSelectable() ? "" : "- ") + row.getTitle());
        }
        return titles;
    }

    @Test public void aSearchFindsWhatTheSettingsDoBestFirst() {
        List<SettingsPageRows.Row> playback = of(TikTokPreferenceFragment.Section.PLAYBACK);
        assertEquals(1, search(playback, "full-width"));
        assertEquals(List.of("- Player", "Full-width progress bar"), listed());
        assertEquals("accents and case don't matter", 1, search(playback, "FULL-W\u00cdDTH"));
        assertEquals(0, search(playback, "streak pet"));
        assertTrue(listed().isEmpty());
        assertEquals(0, search(playback, "?!"));

        int all = search(playback, "speed");
        List<String> titles = listed();
        assertTrue(all > 3);
        assertTrue("a hit in the title comes first: " + titles, titles.get(1).toLowerCase(Locale.ROOT).contains("speed"));
        assertEquals("nothing twice", titles.size(), new HashSet<>(titles).size());

        search(playback, "viewers");
        assertTrue("the hit in a title is further down on the page: " + listed(),
                listed().indexOf("LIVE time and viewers in the small window") < listed().indexOf("Show exact LIVE battle scores"));
        search(playback, "landscape");
        assertTrue("by its heading: " + listed(), listed().contains("Keep the next videos in full screen"));
        assertTrue(search(playback, "video") > EditModeRows.LONG_LIST);
        assertEquals("what's found is never folded", 0, foldedHeadings());
    }

    private int foldedHeadings() {
        int folded = 0;
        for (int i = 0; i < rows.getPreferenceScreen().getPreferenceCount(); i++) {
            if (rows.getPreferenceScreen().getPreference(i) instanceof SettingsMenuPreference) folded++;
        }
        return folded;
    }

    @Test public void aChecklistIsOneRowOfALongSection() {
        List<SettingsPageRows.Row> boxes = new ArrayList<>();
        Set<String> lists = new HashSet<>();
        for (SettingsPageRows.Row row : rows.all()) {
            if (row.box == null || lists.size() == 4 && !lists.contains(row.key)) continue;
            lists.add(row.key);
            boxes.add(row);
        }
        assertTrue(boxes.size() > EditModeRows.LONG_LIST);
        assertFalse(EditModeRows.isLong(boxes));
        assertTrue(EditModeRows.isLong(of(TikTokPreferenceFragment.Section.PLAYBACK)));
    }

    @Test public void aFoundRowBringsTheSwitchItDependsOn() {
        List<SettingsPageRows.Row> playback = of(TikTokPreferenceFragment.Section.PLAYBACK);
        assertEquals(1, search(playback, "where the time goes"));
        assertEquals(List.of("- Player", row(Settings.SEEKBAR_TIME).getTitle().toString(), "Where the time goes"), listed());
    }

    @Test public void aMatchThatOnlyARowsDialogShowsIsNamedUnderIt() {
        List<SettingsPageRows.Row> playback = of(TikTokPreferenceFragment.Section.PLAYBACK);
        search(playback, "above the bar");
        assertTrue(drawn(row(Settings.SEEKBAR_TIME_PLACEMENT)).endsWith("\nIncludes: Above the bar"));
        search(playback, "where the time goes");
        assertFalse(drawn(row(Settings.SEEKBAR_TIME_PLACEMENT)).contains("Includes"));

        SettingsPageRows.Row like = likeBox();
        List<SettingsPageRows.Row> actions = new ArrayList<>(List.of(like));
        for (SettingsPageRows.Row row : rows.all()) if (like.key.equals(row.key) && row.title.startsWith("Music")) actions.add(row);
        assertEquals(2, actions.size());
        assertEquals("one row for its two boxes", 1, search(actions, "i"));
        Preference list = rows.findPreference(like.key);
        search(actions, "music");
        assertTrue(drawn(list), drawn(list).endsWith("\nIncludes: Music disc"));
        assertEquals("a box that belongs to another section", 0, search(actions, "avatar and follow"));
        search(actions, list.getTitle().toString());
        assertFalse(drawn(list), drawn(list).contains("Includes"));
    }

    @Test public void aFoundRowWorksAsItDoesInTheList() {
        List<SettingsPageRows.Row> interfaces = of(TikTokPreferenceFragment.Section.INTERFACE);
        search(interfaces, titleOf(Settings.HIDE_FEED_CAPTION));
        tap(row(Settings.HIDE_FEED_CAPTION));
        assertFalse(isSaved(Settings.HIDE_FEED_CAPTION));
        assertTrue(drawn(row(Settings.HIDE_FEED_CAPTION)).endsWith("\nHidden when you save"));
        rows.show(interfaces);
        idle();
        assertTrue("and all of them come back", foldedHeadings() > 1);
        show(Settings.HIDE_FEED_CAPTION);
        assertTrue(((TogglePreference) row(Settings.HIDE_FEED_CAPTION)).isChecked());
    }

    private String titleOf(Setting<?> setting) {
        for (SettingsPageRows.Row row : rows.all()) if (row.setting() == setting) return row.title;
        throw new AssertionError(setting.key);
    }

    @Test public void aRowThatNeedsItsOwnPageIsFoundByWhatThatPageHas() {
        List<SettingsPageRows.Row> bar = new ArrayList<>();
        for (SettingsPageRows.Row row : rows.all()) if (BottomBarEditorPreference.KEY.equals(row.key)) bar.add(row);
        for (String words : new String[] {bar.get(0).title, "translucent", "Inbox", "Rename", "Block new bottom tabs"}) {
            assertEquals(words, 1, search(bar, words));
            Preference link = rows.getPreferenceScreen().getPreference(1);
            assertSame(Preference.class, link.getClass());
            assertEquals(bar.get(0).title, link.getTitle().toString());
            assertEquals(words, words.startsWith("Block"), drawn(link).endsWith("\nIncludes: Block new bottom tabs"));
            assertFalse(words, drawn(link).endsWith("Includes: "));
        }
    }

    @Test public void theSettingsOpenWithTheSameSearchAndTheListIsReadAgainAfterIt() {
        List<SettingsPageRows.Row> playback = of(TikTokPreferenceFragment.Section.PLAYBACK);
        assertEquals(0, search(playback, "current: 2.7"));
        search(playback, "smooth progress");
        Preference before = row(Settings.SEEKBAR_SMOOTH);
        rows.searchAll("smooth progress");
        assertEquals("search=smooth progress", Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity()
                .getStringExtra("hushfeed_settings_page"));
        owner.pause().stop();
        Settings.SEEKBAR_SMOOTH.save(!Settings.SEEKBAR_SMOOTH.defaultValue);
        Settings.HOLD_SPEED_CUSTOM.save("2.7");
        owner.restart().start().resume();
        idle();
        assertNotSame(before, row(Settings.SEEKBAR_SMOOTH));
        assertEquals("still that search", List.of("- Player", "Smooth progress bar"), listed());
        assertEquals("what it's set to now", 1, search(playback, "current: 2.7"));
        Settings.SEEKBAR_SMOOTH.resetToDefault();
        Settings.HOLD_SPEED_CUSTOM.resetToDefault();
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

        // The sheet closes with the answer.
        rows.undo(session, all -> rows.close());
        settle();
        settle();
        assertTrue(Settings.AUTO_STREAK.savedValue());
        assertNotNull(alarms.peekNextScheduledAlarm());
    }

    /** What the list says under {@code row}, or null when that's another row. */
    private String undo(Preference row) {
        ListView list = (ListView) rows.getView();
        int at = place(row) + 1;
        if (at == list.getAdapter().getCount() || !(list.getAdapter().getItem(at) instanceof UndoPreference)) return null;
        View line = list.getAdapter().getView(at, null, list);
        TextView undo = line.findViewById(android.R.id.button1);
        assertEquals("Undo", undo.getText().toString());
        assertNull("no line between the two", line.getForeground());
        return ((TextView) ((ViewGroup) line).getChildAt(0)).getText() + ", " + undo.getContentDescription();
    }

    private void tapUndo(Preference row) {
        assertNotNull(row.getTitle() + " has an undo", undo(row));
        tap((Preference) ((ListView) rows.getView()).getAdapter().getItem(place(row) + 1));
    }

    private void setSize(int size) {
        NumberInputPreference row = (NumberInputPreference) row(Settings.FEED_AUTHOR_TEXT_SIZE);
        assertTrue(row.getOnPreferenceChangeListener().onPreferenceChange(row, String.valueOf(size)));
        row.setValue(String.valueOf(size));
        idle();
    }

    @Test public void aChangedRowSaysSoAndCanBeUndoneAlone() {
        int size = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        show(Settings.HIDE_FEED_CAPTION, Settings.HIDE_FEED_AUTHOR, Settings.FEED_AUTHOR_TEXT_SIZE);
        Preference caption = row(Settings.HIDE_FEED_CAPTION), author = row(Settings.HIDE_FEED_AUTHOR);
        int rowsBefore = listed().size();
        assertNull(undo(caption));
        tap(caption);
        assertEquals("Changed, Undo: Hide the caption", undo(caption));
        assertNull(undo(author));
        tap(author);
        setSize(size + 20);
        assertEquals("Changed, Undo: " + row(Settings.FEED_AUTHOR_TEXT_SIZE).getTitle(), undo(row(Settings.FEED_AUTHOR_TEXT_SIZE)));
        assertEquals(rowsBefore + 3, listed().size());

        told.clear();
        tapUndo(caption);
        assertFalse(((TogglePreference) caption).isChecked());
        assertFalse(session.waits(Settings.HIDE_FEED_CAPTION));
        assertFalse(session.hides(Settings.HIDE_FEED_CAPTION));
        assertNull(undo(caption));
        assertFalse(drawn(caption).contains("Hidden when you save"));
        assertEquals(List.of(Settings.HIDE_FEED_CAPTION), told);
        assertTrue("the others stay", session.hides(Settings.HIDE_FEED_AUTHOR));
        assertEquals(size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());

        tapUndo(row(Settings.FEED_AUTHOR_TEXT_SIZE));
        assertEquals("saved at once, as the change was", size, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertEquals(String.valueOf(size), ((NumberInputPreference) row(Settings.FEED_AUTHOR_TEXT_SIZE)).getValue());
        assertNull(undo(row(Settings.FEED_AUTHOR_TEXT_SIZE)));
        assertTrue(told.contains(Settings.FEED_AUTHOR_TEXT_SIZE));
        assertTrue(session.isChanged());

        tap(author);
        assertNull("changing it back does the same", undo(author));
        assertFalse(session.isChanged());
        assertEquals(rowsBefore, listed().size());
        tap(caption);
        assertTrue("and it can be changed again", session.hides(Settings.HIDE_FEED_CAPTION));
        assertNotNull(undo(caption));
        assertFalse(isSaved(Settings.HIDE_FEED_CAPTION));
    }

    @Test public void undoingWhatShowedSomethingAgainHidesItAtOnce() {
        Settings.HIDE_FEED_CAPTION.save(true);
        show(Settings.HIDE_FEED_CAPTION);
        Preference caption = row(Settings.HIDE_FEED_CAPTION);
        tap(caption);
        assertFalse(Settings.HIDE_FEED_CAPTION.savedValue());
        tapUndo(caption);
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());
        assertTrue(((TogglePreference) caption).isChecked());
        assertFalse(session.isChanged());
        assertNull(undo(caption));
    }

    @Test public void undoingAChecklistPutsAllOfItsBoxesBack() {
        SettingsPageRows.Row like = likeBox();
        List<SettingsPageRows.Row> boxes = new ArrayList<>();
        for (SettingsPageRows.Row row : rows.all()) if (like.key.equals(row.key)) boxes.add(row);
        BooleanSetting first = (BooleanSetting) boxes.get(0).setting(), second = (BooleanSetting) boxes.get(1).setting();
        second.save(true);
        rows.show(boxes);
        idle();
        SwitchListPreference list = (SwitchListPreference) rows.findPreference(like.key);
        String before = drawn(list);
        tap(list);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(dialog).clickOnItem(0);
        Shadows.shadowOf(dialog).clickOnItem(1);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertFalse(second.savedValue());
        assertTrue(session.waits(first));
        assertEquals("Changed, Undo: " + list.getTitle(), undo(list));
        assertEquals(List.of(list.getTitle() + ": " + boxes.get(0).title + ", " + boxes.get(1).title), rows.changes(false));

        tapUndo(list);
        assertFalse(session.isChanged());
        assertFalse(session.waits(first));
        assertTrue(second.savedValue());
        assertNull(undo(list));
        assertEquals(before, drawn(list));
        assertTrue(rows.changes(false).isEmpty());
    }

    @Test public void undoingOneOfTwoThatExcludeEachOtherNeverLeavesBothOn() {
        Settings.FILL_VIDEO_TO_SCREEN.save(true);
        show(Settings.FIT_VIDEO_TO_SCREEN, Settings.FILL_VIDEO_TO_SCREEN);
        Preference fit = row(Settings.FIT_VIDEO_TO_SCREEN), fill = row(Settings.FILL_VIDEO_TO_SCREEN);
        tap(fit);
        assertNotNull(undo(fit));
        assertNotNull("the other one was turned off by it", undo(fill));

        tapUndo(fill);
        assertTrue(Settings.FILL_VIDEO_TO_SCREEN.savedValue());
        assertFalse(Settings.FIT_VIDEO_TO_SCREEN.savedValue());
        assertFalse(((TogglePreference) fit).isChecked());
        assertNull(undo(fit));
        assertFalse(session.isChanged());

        tap(fit);
        tapUndo(fit);
        assertFalse(Settings.FIT_VIDEO_TO_SCREEN.savedValue());
        assertFalse("only that one is put back", Settings.FILL_VIDEO_TO_SCREEN.savedValue());
        assertNotNull(undo(fill));
    }

    @Test @Config(sdk = 35) public void undoingOneRowHasItActOnTheOldValueToo() throws Exception {
        ShadowAlarmManager alarms = Shadows.shadowOf((AlarmManager) owner.get().getSystemService(Context.ALARM_SERVICE));
        Settings.AUTO_STREAK.save(true);
        AutoStreak.settingsChanged(owner.get(), true);
        settle();
        show(Settings.AUTO_STREAK);
        tap(row(Settings.AUTO_STREAK));
        settle();
        assertNull(alarms.peekNextScheduledAlarm());
        tapUndo(row(Settings.AUTO_STREAK));
        settle();
        assertTrue(Settings.AUTO_STREAK.savedValue());
        assertNotNull(alarms.peekNextScheduledAlarm());
    }

    @Test public void aChangedRowSaysSoWhereverItsListed() {
        List<SettingsPageRows.Row> playback = of(TikTokPreferenceFragment.Section.PLAYBACK);
        show(Settings.SEEKBAR_FULL_WIDTH);
        tap(row(Settings.SEEKBAR_FULL_WIDTH));
        rows.show(playback);
        idle();
        Preference row = row(Settings.SEEKBAR_FULL_WIDTH);
        for (int i = 0; i < rows.getPreferenceScreen().getPreferenceCount(); i++) {
            SettingsMenuPreference group = (SettingsMenuPreference) rows.getPreferenceScreen().getPreference(i);
            if (group.findPreference(Settings.SEEKBAR_FULL_WIDTH.key) != null) tap(group);
        }
        assertNotNull("in its fold", undo(row));
        search(playback, "full-width");
        assertNotNull("and found", undo(row(Settings.SEEKBAR_FULL_WIDTH)));
        assertEquals(1, Collections.frequency(listed(), "- Player"));
        tapUndo(row(Settings.SEEKBAR_FULL_WIDTH));
        assertFalse(session.isChanged());
        assertEquals(List.of("- Player", "Full-width progress bar"), listed());
    }

    @Test public void theChangesAreNamedAsTheirRowsAre() {
        show(Settings.HIDE_FEED_CAPTION, Settings.ENABLE_LONG_PRESS_SPEED_LOCK);
        assertTrue(rows.changes(false).isEmpty());
        tap(row(Settings.HIDE_FEED_CAPTION));
        tap(row(Settings.ENABLE_LONG_PRESS_SPEED_LOCK));
        String lock = row(Settings.ENABLE_LONG_PRESS_SPEED_LOCK).getTitle().toString();
        assertEquals(Set.of("Hide the caption", lock), new HashSet<>(rows.changes(false)));
        assertEquals("only what TikTok restarts for", List.of(lock), rows.changes(true));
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

    @Test public void onlyEditModesOwnDialogsGetThePicture() {
        show(Settings.FEED_AUTHOR_TEXT_SIZE);
        for (boolean has : new boolean[] {true, false}) {
            picture = has ? new View(owner.get()) : null;
            tap(row(Settings.FEED_AUTHOR_TEXT_SIZE));
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing());
            if (has) assertSame(dialog.getWindow().getDecorView(), picture.getRootView());
            dialog.dismiss();
            idle();
        }

        picture = new View(owner.get());
        for (DialogPreference row : new DialogPreference[] {
                new NumberInputPreference(owner.get(), "Size", "", Settings.FEED_AUTHOR_TEXT_SIZE, ""),
                new InputTextPreference(owner.get(), "Name", "", Settings.HIGHLIGHTED_COMMENTERS)}) {
            assertNotNull(ReflectionHelpers.callInstanceMethod(row, "onCreateDialogView"));
            assertNull("the settings pages have none", picture.getParent());
        }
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
