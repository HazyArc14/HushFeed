/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.button;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.pick;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tap;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tile;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.titles;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.preference.Preference;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.SettingsSearchHistory;
import app.morphe.extension.tiktok.settings.preference.SettingsMenuPreference;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;

import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The search over a section with many settings: what it lists, and the ways back and on from there. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class SectionSearchTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        tikTok.feed(360, 780);
        TikTokLabels.source = new FakeLabels();
        new Instrumentation().setInTouchMode(true);
        SettingsSearchHistory.clear();
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
        Settings.SEEKBAR_FULL_WIDTH.resetToDefault();
        SettingsSearchHistory.clear();
    }

    private void open(Section section) {
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        EditModeTestScreen.idle(300);
        outline(section).performClick();
        EditModeTestScreen.idle(300);
    }

    private static EditText box() {
        return sheet().findViewWithTag("settings_search_input");
    }

    private static void type(String text) {
        box().setText(text);
        EditModeTestScreen.idle(50);
    }

    private static ListView list() {
        return (ListView) rows().getView();
    }

    private static int folded() {
        int folded = 0;
        for (int i = 0; i < list().getCount(); i++) if (list().getItemAtPosition(i) instanceof SettingsMenuPreference) folded++;
        return folded;
    }

    private static boolean isSaid(String text) {
        TextView view = button(text);
        return view != null && view.isShown();
    }

    @Test public void onlyALongSectionHasOne() {
        for (Section section : new Section[] {Section.VIDEO, Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.TOP_BAR, Section.BOTTOM_BAR}) {
            open(section);
            Set<String> its = new HashSet<>();
            for (SettingsPageRows.Row row : rows().all()) if (EditScreens.place(row) == section) its.add(row.page + row.key);
            assertEquals(section + " has " + its.size(), its.size() > 20, box() != null);
            EditModeWindow.shown().close();
            EditModeTestScreen.idle(50);
        }
    }

    @Test public void typingListsWhatMatchesAndClearingFoldsEverythingAgain() {
        open(Section.VIDEO);
        List<String> before = titles();
        assertTrue(folded() > 5);
        assertFalse(isSaid("1 result"));

        type("Full-width progress");
        assertEquals("the switch and nothing else", List.of("Full-width progress bar"), titles());
        assertEquals(0, folded());
        assertTrue(isSaid("1 result"));
        assertFalse("its tiles would only be in the way", tile("Everything").isShown());
        tap(Settings.SEEKBAR_FULL_WIDTH);
        assertNotEquals(Settings.SEEKBAR_FULL_WIDTH.defaultValue, Settings.SEEKBAR_FULL_WIDTH.savedValue());

        sheet().findViewWithTag("settings_search_clear").performClick();
        EditModeTestScreen.idle(50);
        assertEquals(before, titles());
        assertTrue(tile("Everything").isSelected());
        assertEquals("", box().getText().toString());
        assertFalse(isSaid("1 result"));
        list().setSelection(0);
        EditModeTestScreen.idle(50);
        assertTrue(tile("Everything").isShown());
    }

    @Test public void itSearchesAllOfTheSectionWhateverIsPicked() {
        open(Section.VIDEO);
        pick("Captions");
        List<String> captions = titles();
        type("full-width progress");
        assertEquals(List.of("Full-width progress bar"), titles());
        type("  ");
        assertEquals(captions, titles());
    }

    @Test public void withNoMatchTheSettingsDoTheSameSearch() {
        open(Section.VIDEO);
        assertFalse(isSaid("No matching settings"));
        type("ghost mode");
        assertTrue(titles().isEmpty());
        assertTrue(isSaid("0 results") && isSaid("No matching settings"));

        assertTrue(button("Search all settings").performClick());
        EditModeTestScreen.idle(50);
        Intent settings = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertEquals("search=ghost mode", settings.getStringExtra("hushfeed_settings_page"));
        assertTrue("the settings open over it", EditMode.isOpen());

        type("?!");
        assertTrue("there's nothing to look for", isSaid("No matching settings"));
        type("progress bar");
        assertFalse(isSaid("No matching settings"));
    }

    @Test public void backEndsTheSearchAndThenClosesTheSheet() {
        open(Section.VIDEO);
        List<String> before = titles();
        type("progress bar");
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        assertEquals(before, titles());
        assertEquals("", box().getText().toString());
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        assertNull(sheet());
        assertTrue(EditMode.isOpen());
    }

    @Test public void theBoxStaysWhereItIsWhileYouType() {
        open(Section.VIDEO);
        int first = at(box()).top;
        assertTrue("above the tiles", at(box()).bottom <= at(tile("Everything")).top);
        assertTrue(box().requestFocus());
        for (String text : new String[] {"p", "progress bar", "ghost mode", "the", ""}) {
            type(text);
            assertEquals("after \"" + text + "\"", first, at(box()).top);
            assertTrue(box().isFocused());
        }
    }

    @Test public void eachLetterStartsAtTheBestMatch() {
        open(Section.VIDEO);
        int first = at(box()).top;
        assertTrue(box().requestFocus());
        type("the");
        list().setSelection(9);
        EditModeTestScreen.idle(50);
        assertEquals(9, list().getFirstVisiblePosition());
        type("the s");
        assertEquals(0, list().getFirstVisiblePosition());
        assertEquals(first, at(box()).top);
    }

    @Test public void aKeyboardStartsAtTheTilesAndTypesWithoutLosingTheBox() {
        new Instrumentation().setInTouchMode(false);
        open(Section.VIDEO);
        assertTrue(tile("Everything").isFocused());
        assertTrue("and still sees the box", at(box()).top >= at(list()).top);
        EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue(box().isFocused());
        for (String text : new String[] {"p", "progress bar", "ghost mode", ""}) {
            type(text);
            assertTrue("after \"" + text + "\"", box().isFocused());
        }
        EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue(tile("Everything").isFocused());
    }

    @Test public void aKeyboardStartsThereInTheNextSectionToo() throws Exception {
        new Instrumentation().setInTouchMode(false);
        open(Section.VIDEO_ACTIONS);
        for (int i = 0; i < 12; i++) EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue(list().getFirstVisiblePosition() > 0);
        EditModeTestScreen.press(KeyEvent.KEYCODE_BACK);
        settle();
        outline(Section.VIDEO).performClick();
        EditModeTestScreen.idle(300);
        assertTrue(tile("Everything").isFocused());
        assertTrue("and sees the box", at(box()).top >= at(list()).top);
    }

    @Test public void aKeyboardThatLeavesLittleRoomLeavesItToTheBox() {
        open(Section.VIDEO);
        assertTrue(box().requestFocus());
        for (int keyboard : new int[] {280, 420, 540, 0}) {
            window().dispatchApplyWindowInsets(insets(24, 16, keyboard));
            EditModeTestScreen.idle(50);
            Rect box = at(box());
            assertEquals("all of it at " + keyboard, box().getHeight(), box.height());
            assertTrue(box + " above " + keyboard, box.bottom <= 780 - keyboard);
        }
    }

    @Test public void itWaitsForATapAndKeepsNoHistory() {
        new Instrumentation().setInTouchMode(true);
        open(Section.VIDEO);
        assertFalse(box().isFocused());
        sheet().requestFocus();
        assertFalse("not when a report closes over it either", box().isFocused());
        type("progress bar");
        box().onEditorAction(EditorInfo.IME_ACTION_SEARCH);
        EditModeTestScreen.idle(50);
        assertTrue(SettingsSearchHistory.recent().toString(), SettingsSearchHistory.recent().isEmpty());
    }

    /** Its hint is one line that nothing else says. */
    @Test @Config(sdk = 35) public void itSaysWhatItIsInEveryLanguageAtTwiceTheTextSize() {
        RuntimeEnvironment.setFontScale(2);
        for (String language : L10n.PICK_VALUES) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            SectionSearch search = new SectionSearch(tikTok.activity, null);
            search.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), 0);
            EditText field = (EditText) all(search, EditText.class).get(0);
            float room = field.getMeasuredWidth() - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight();
            String hint = field.getHint().toString();
            assertTrue(language + ": " + hint, field.getPaint().measureText(hint) <= room);
        }
    }

    @Test public void itSearchesTheWordsTheUserSees() {
        Settings.HUSHFEED_LANGUAGE.save("de");
        open(Section.VIDEO);
        assertEquals("Hier suchen", box().getHint().toString());
        String wide = title(Settings.SEEKBAR_FULL_WIDTH.key);
        type(wide);
        assertEquals(List.of(wide), titles());
    }

    /** A row's German title, from the fold it's in. */
    private static String title(String key) {
        for (int i = 0; i < list().getCount(); i++) {
            Object group = list().getItemAtPosition(i);
            if (!(group instanceof SettingsMenuPreference)) continue;
            for (int j = 0; j < ((SettingsMenuPreference) group).getPreferenceCount(); j++) {
                Preference row = ((SettingsMenuPreference) group).getPreference(j);
                if (key.equals(row.getKey())) return row.getTitle().toString();
            }
        }
        throw new AssertionError(key);
    }

    /** What Android hands a window that's resized for its keyboard. */
    static WindowInsets insets(int top, int bottom, int keyboard) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return new WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, top, 0, 0))
                    .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
                    .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, keyboard)).build();
        }
        return ReflectionHelpers.callConstructor(WindowInsets.class,
                ClassParameter.from(Rect.class, new Rect(0, top, 0, Math.max(bottom, keyboard))),
                ClassParameter.from(Rect.class, null),
                ClassParameter.from(Rect.class, new Rect(0, top, 0, bottom)), ClassParameter.from(boolean.class, false));
    }

    @Test public void aKeyboardLiftsTheSheetAndTakesNothingFromIt() {
        open(Section.VIDEO);
        window().dispatchApplyWindowInsets(insets(24, 16, 0));
        EditModeTestScreen.idle(50);
        assertEquals("down to the edge", 780, at(sheet()).bottom);
        int height = sheet().getHeight(), under = list().getPaddingBottom();
        assertTrue("room for the bar under the last row", under >= 16);

        window().dispatchApplyWindowInsets(insets(24, 16, 280));
        EditModeTestScreen.idle(50);
        assertEquals("on top of the keyboard", 500, at(sheet()).bottom);
        assertEquals(height, sheet().getHeight());
        assertEquals("nothing is under it now", under - 16, list().getPaddingBottom());

        window().dispatchApplyWindowInsets(insets(24, 16, 420));
        EditModeTestScreen.idle(50);
        assertEquals("up to the status bar at most", new Rect(0, sheet().getTop(), 360, 360), at(sheet()));
        assertTrue(sheet().getTop() >= 0);
        View first = list().getChildAt(0);
        assertTrue(first.getHeight() > 0);

        window().dispatchApplyWindowInsets(insets(24, 16, 0));
        EditModeTestScreen.idle(50);
        assertEquals(780, at(sheet()).bottom);
        assertEquals(height, sheet().getHeight());
        assertTrue(all(sheet(), EditText.class).contains(box()));
    }
}
