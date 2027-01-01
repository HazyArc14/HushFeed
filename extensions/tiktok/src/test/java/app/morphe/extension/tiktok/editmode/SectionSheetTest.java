/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Fragment;
import android.app.Instrumentation;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Build;
import android.preference.Preference;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.shared.settings.preference.AbstractPreferenceFragment;
import app.morphe.extension.tiktok.DocumentExportProvider;
import app.morphe.extension.tiktok.PreferenceCommitFailure;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.blockauthor.BlockAuthorOverlay;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.SettingsReturn;
import app.morphe.extension.tiktok.settings.preference.DocumentOperation;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.NumberInputPreference;
import app.morphe.extension.tiktok.settings.preference.RestartPendingPreference;
import app.morphe.extension.tiktok.settings.preference.ScreenColors;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import com.ss.android.ugc.aweme.feed.TagTap;
import com.ss.android.ugc.aweme.inbox.v2.InboxFragmentV2;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nMyProfileFragment;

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
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The sheet of a section: its elements with their pictures, the settings of one, and what a change does. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class SectionSheetTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private FrameLayout cell, tag;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        FakeLabels labels = new FakeLabels();
        labels.files.put(FakeLabels.ENGLISH, FakeLabels.pack("LIVE event", "Playlist"));
        TikTokLabels.source = labels;
        ShadowToast.reset();
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
        RestartPendingPreference.setRestarterForTests(null);
        Settings.HIDE_FEED_SAVE_BUTTON.resetToDefault();
        Settings.HIDE_FEED_CAPTION.resetToDefault();
        Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
        AbstractPreferenceFragment.restartPending.clear();
    }

    private void open(Section section) {
        View screen = tikTok.activity.getWindow().getDecorView();
        cell = tikTok.feed(screen.getWidth(), screen.getHeight());
        openOver(section);
    }

    private void openOver(Section section) {
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        EditModeTestScreen.idle(300);
        outline(section).performClick();
        EditModeTestScreen.idle(300);
    }

    /** Lets a tap reach its button, a save in the background land, and what follows it show. */
    static void settle() throws Exception {
        EditModeTestScreen.idle(50);
        Utils.awaitBackgroundTasksForTests();
        EditModeTestScreen.idle(300);
    }

    static ViewGroup window() {
        return (ViewGroup) EditModeWindow.shown().getView();
    }

    static <V extends View> List<V> all(View view, Class<V> type) {
        List<V> found = new ArrayList<>();
        if (type.isInstance(view)) found.add(type.cast(view));
        if (!(view instanceof ViewGroup)) return found;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) found.addAll(all(((ViewGroup) view).getChildAt(i), type));
        return found;
    }

    static SectionSheet sheet() {
        List<SectionSheet> sheets = all(window(), SectionSheet.class);
        return sheets.isEmpty() ? null : sheets.get(0);
    }

    static View outline(Section section) {
        return all(window(), SectionOutlines.class).get(0).views.get(section);
    }

    static ElementMarks marks() {
        return all(window(), ElementMarks.class).get(0);
    }

    /** The elements with settings. */
    static List<String> tiles() {
        List<ElementTile> tiles = all(sheet(), ElementTile.class);
        tiles.removeAll(sheet().loose.tiles.values());
        return names(tiles);
    }

    private static List<String> loose() {
        return names(new ArrayList<>(sheet().loose.tiles.values()));
    }

    private static List<String> names(List<ElementTile> tiles) {
        List<String> names = new ArrayList<>();
        for (ElementTile tile : tiles) names.add(String.valueOf(tile.getContentDescription()));
        return names;
    }

    static ElementTile tile(String name) {
        for (ElementTile tile : all(sheet(), ElementTile.class)) {
            if (String.valueOf(tile.getContentDescription()).startsWith(name)) return tile;
        }
        throw new AssertionError(name + " in " + tiles());
    }

    static void pick(String name) {
        tile(name).performClick();
        EditModeTestScreen.idle(50);
    }

    static Rect at(View view) {
        Rect rect = new Rect();
        assertTrue(view.getGlobalVisibleRect(rect));
        return rect;
    }

    static EditModeRows rows() {
        return (EditModeRows) EditModeWindow.shown().getChildFragmentManager().findFragmentByTag("rows");
    }

    static List<String> titles() {
        List<String> titles = new ArrayList<>();
        ListView list = (ListView) rows().getView();
        for (int i = 0; i < list.getCount(); i++) {
            Object row = list.getItemAtPosition(i);
            if (row instanceof Preference && ((Preference) row).isSelectable()) titles.add(String.valueOf(((Preference) row).getTitle()));
        }
        return titles;
    }

    static void tap(Setting<?> setting) {
        tap(rows().findPreference(setting.key).getTitle().toString());
    }

    static void tap(String title) {
        ListView list = (ListView) rows().getView();
        for (int i = 0; i < list.getCount(); i++) {
            Object row = list.getItemAtPosition(i);
            if (!(row instanceof Preference) || !title.contentEquals(((Preference) row).getTitle())) continue;
            rows().getPreferenceScreen().onItemClick(list, null, i, 0);
            EditModeTestScreen.idle(50);
            return;
        }
        throw new AssertionError(title + " in " + titles());
    }

    static void size(int points) {
        Preference row = rows().findPreference(Settings.FEED_AUTHOR_TEXT_SIZE.key);
        assertTrue(row.getOnPreferenceChangeListener().onPreferenceChange(row, String.valueOf(points)));
        ((NumberInputPreference) row).setValue(String.valueOf(points));
        EditModeTestScreen.idle(50);
    }

    static TextView button(String label) {
        return EditModeWindowTest.withText(sheet(), label);
    }

    static AlertDialog question() {
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        return dialog != null && dialog.isShowing() && EditModeWindowTest.withText(
                dialog.getWindow().getDecorView(), "Save your changes?") != null ? dialog : null;
    }

    static void answer(int button, String label) throws Exception {
        TextView answer = question().getButton(button);
        assertEquals(label, answer.getText().toString());
        answer.performClick();
        settle();
    }

    private View view(String constant) {
        return cell.findViewById(tikTok.feedId(constant));
    }

    @Test public void anOutlineOpensItsElementsWithTheFirstOnePicked() {
        open(Section.VIDEO_ACTIONS);
        assertEquals(List.of("Avatar and follow button", "Like", "Comments", "Favorites", "Share", "Music disc",
                "Counts under the buttons", "Tako", "Everything in this section"), tiles());
        assertTrue(tile("Avatar").isSelected());
        assertTrue(titles().toString(), titles().contains("Hide the follow button on the feed"));
        assertFalse(titles().toString(), titles().contains("Spin the music disc"));

        assertFalse("nothing to save yet", button("Save").isEnabled());
        assertFalse(all(window(), EditModeBar.class).get(0).isShown());
        for (Section section : new Section[] {Section.VIDEO, Section.VIDEO_INFO, Section.TOP_BAR, Section.BOTTOM_BAR}) {
            assertFalse(section.name(), outline(section).isShown());
        }
        assertTrue(outline(Section.VIDEO_ACTIONS).isShown());
        assertFalse("it only marks the section now", outline(Section.VIDEO_ACTIONS).isEnabled());
    }

    @Test public void theVideoOpensOnAllOfItsSettingsWithItsPartsBesideThem() {
        cell = tikTok.feed(360, 780);
        View captions = tikTok.captions(cell, "Hello", 440), bar = tikTok.progressBar(714);
        openOver(Section.VIDEO);
        assertEquals(List.of("Everything in this section", "Captions", "Progress bar", "Full screen", "Buttons on videos"), tiles());
        assertTrue(tile("Everything").isSelected());
        assertTrue("the headings of all of them", titles().size() > 10 && titles().contains("Speed"));

        pick("Captions");
        assertTrue(titles().toString(), titles().contains("Caption height") && !titles().contains("Full-width progress bar"));
        assertTrue(marks().picked.get(0).contains(at(captions)));
        pick("Progress bar");
        assertTrue(titles().toString(), titles().contains("Full-width progress bar") && !titles().contains("Caption height"));
        assertFalse("partly outside of the outline", at(outline(Section.VIDEO)).contains(at(bar)));
        assertTrue("and still all marked", marks().picked.get(0).contains(at(bar)));
        pick("Buttons on videos");
        assertTrue(titles().toString(), titles().contains("Show the block button on videos"));
        assertTrue("none is on", marks().picked.isEmpty());
    }

    @Test public void soDoTheCommentsWhoseSettingsAreMostlyAboutOtherThings() {
        cell = tikTok.feed(360, 780);
        tikTok.comments(0, 230, 360, 550, 4);
        openOver(Section.COMMENT_LIST);
        assertTrue(tiles().toString(), tiles().size() > 3 && tiles().get(0).equals("Everything in this section"));
        assertTrue(tile("Everything").isSelected());
    }

    @Test public void aButtonOfHushfeedsOwnShowsOnTheVideoOnceItsOn() {
        cell = tikTok.feed(360, 780);
        tikTok.blockButton(Settings.BLOCK_AUTHOR_BUTTON);
        Settings.BLOCK_AUTHOR_BUTTON.save(false);
        BlockAuthorOverlay.refresh();
        openOver(Section.VIDEO);
        pick("Buttons on videos");
        assertTrue(marks().picked.isEmpty());
        tap(Settings.NOT_INTERESTED_BUTTON);
        EditModeTestScreen.idle(600);
        assertEquals(1, marks().picked.size());
        assertTrue(marks().picked.get(0).contains(at(BlockAuthorOverlay.controls()[3])));
        assertNotNull(((BitmapDrawable) all(tile("Buttons on videos"), ImageView.class).get(0).getDrawable()).getBitmap());
    }

    @Test public void aPickedElementShowsItsPictureItsSettingsAndWhereItIs() {
        open(Section.VIDEO_ACTIONS);
        pick("Music disc");
        assertTrue(tile("Music disc").isSelected());
        assertFalse(tile("Avatar").isSelected());
        assertTrue(titles().toString(), titles().contains("Spin the music disc"));
        assertFalse(titles().toString(), titles().contains("Hide the follow button on the feed"));

        assertEquals(1, marks().picked.size());
        Rect disc = at(((ViewGroup) view("MUSIC_BUTTON_IDS")).getChildAt(1)), marked = marks().picked.get(0);
        assertTrue(marked + " around " + disc, marked.contains(disc));
        assertTrue("inside the section", at(outline(Section.VIDEO_ACTIONS)).contains(marked));
        Bitmap bitmap = ((BitmapDrawable) all(tile("Music disc"), ImageView.class).get(0).getDrawable()).getBitmap();
        assertEquals(disc.width(), bitmap.getWidth());
        // The drawing isn't real below API 26 here.
        if (Build.VERSION.SDK_INT >= 26) assertEquals("the disc and nothing else", Color.RED, bitmap.getPixel(24, 24));

        pick("Everything");
        assertTrue(marks().picked.isEmpty());
        assertTrue(titles().size() > 5);
    }

    @Test public void aSheetStartsAtTheTopOfItsSettingsWhereverTheLastOneWas() throws Exception {
        for (boolean touched : new boolean[] {true, false}) {
            new Instrumentation().setInTouchMode(touched);
            tikTok.close();
            tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
            open(Section.VIDEO_INFO);
            assertTrue(scrollDown().getFirstVisiblePosition() > 0);
            button("Close").performClick();
            settle();
            outline(Section.VIDEO_ACTIONS).performClick();
            EditModeTestScreen.idle(300);
            ListView list = (ListView) rows().getView();
            assertEquals(0, list.getFirstVisiblePosition());
            assertEquals(0, list.getChildAt(0).getTop());
            assertTrue(tiles().size() > 3);
            EditMode.close();
        }
    }

    private static ElementTile cutOff() {
        for (ElementTile tile : all(sheet(), ElementTile.class)) {
            Rect seen = new Rect();
            if (tile.getGlobalVisibleRect(seen) && seen.width() < tile.getWidth()) return tile;
        }
        throw new AssertionError("all of them fit");
    }

    @Test @Config(sdk = 35) public void withAnimationsOffItDoesntSlideThere() {
        SheetHandleTest.setAnimations(0);
        try {
            new Instrumentation().setInTouchMode(true);
            open(Section.VIDEO_ACTIONS);
            ElementTile cut = cutOff();
            cut.performClick();
            assertEquals(cut.getWidth(), at(cut).width());
        } finally {
            SheetHandleTest.setAnimations(1);
        }
    }

    @Test public void aTileCutOffAtTheEdgeComesIntoSightWhenItsPicked() {
        new Instrumentation().setInTouchMode(true);
        open(Section.VIDEO_ACTIONS);
        ElementTile cut = cutOff();
        cut.performClick();
        Canvas frame = new Canvas(Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888));
        for (int i = 0; i < 20; i++) {
            EditModeTestScreen.idle(20);
            window().draw(frame);
        }
        assertEquals(cut.getWidth(), at(cut).width());
    }

    @Test public void aHiddenElementIsGrayUntilSaveTakesItAway() throws Exception {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        assertFalse(Settings.HIDE_FEED_CAPTION.savedValue());
        assertEquals(List.of(at(view("CAPTION_IDS"))), marks().hidden);
        assertEquals("Caption. Hidden when you save", tile("Caption").getContentDescription());
        assertNull("its picture says so", wordOn(tile("Caption")));
        assertTrue("still in its place", view("CAPTION_IDS").isShown());

        tap(Settings.HIDE_FEED_CAPTION);
        assertTrue(marks().hidden.isEmpty());
        assertEquals("Caption", tile("Caption").getContentDescription());
        assertFalse(button("Save").isEnabled());

        tap(Settings.HIDE_FEED_CAPTION);
        button("Save").performClick();
        settle();
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());
        assertNull(sheet());
        assertTrue("back to the outlines", EditMode.isOpen());
        assertTrue(outline(Section.VIDEO).isShown() && outline(Section.VIDEO_INFO).isEnabled());
        assertTrue(marks().hidden.isEmpty() && marks().picked.isEmpty());
    }

    @Test public void hidingTheWholeSectionGraysAllOfIt() {
        open(Section.VIDEO_ACTIONS);
        SettingsPageRows.Row whole = null;
        for (SettingsPageRows.Row row : rows().all()) if (row.title.equals("Hide the right column")) whole = row;
        assertNotNull(whole);
        pick("Everything");
        tap("Right column");
        tap(whole.setting());
        for (String name : tiles()) assertTrue(name, name.endsWith(". Hidden when you save"));
        assertTrue(marks().hidden.size() >= 7);
        assertTrue("it has no picture that says so", wordOn(tile("Everything")).isShown());
        tap(whole.setting());
        for (String name : tiles()) assertFalse(name, name.contains("Hidden"));
        assertNull(wordOn(tile("Everything")));
    }

    /** Null while it isn't there to be read. */
    private static TextView wordOn(ElementTile tile) {
        TextView word = EditModeWindowTest.withText(tile, L10n.t(tile.getContext(), "Hidden"));
        return word == null || word.getVisibility() != View.VISIBLE ? null : word;
    }

    @Test @Config(sdk = 35) public void aHiddenElementWithNoPictureHasTheWordUnderItsName() {
        for (float scale : new float[] {1, 2}) {
            RuntimeEnvironment.setFontScale(scale);
            for (String language : L10n.PICK_VALUES) {
                Settings.HUSHFEED_LANGUAGE.save(language);
                open(Section.BOTTOM_BAR);
                ElementTile bar = tile(SettingMatch.title(tikTok.activity, SettingMatch.Element.COMMENT_BAR));
                assertFalse("it isn't on the feed", all(bar, ImageView.class).get(0).isShown());
                assertNull(language, wordOn(bar));
                bar.setGray(true);
                EditModeTestScreen.idle(50);
                TextView word = wordOn(bar);
                assertEquals(language, 1, word.getLineCount());
                assertTrue(language, word.getLayout().getLineMax(0) <= word.getWidth() && word.getTop() > 0
                        && word.getBottom() <= bar.getHeight() - bar.getPaddingBottom());
                bar.show(Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888));
                assertNull("its picture says so", wordOn(bar));
                EditMode.close();
                EditModeTestScreen.idle(300);
            }
        }
    }

    /** Its line is only another color and a little thicker. */
    @Test @Config(sdk = 35) public void aPickedTileHasACheckMark() {
        checkMarksAreAt(true);
    }

    @Test @Config(sdk = 35, qualifiers = "ar-w360dp-h780dp-mdpi") public void soItHasFromRightToLeft() {
        checkMarksAreAt(false);
    }

    private void checkMarksAreAt(boolean right) {
        open(Section.VIDEO_ACTIONS);
        EditModeTestScreen.idle(700);
        List<ElementTile> tiles = all(sheet(), ElementTile.class);
        tiles.removeAll(sheet().loose.tiles.values());
        for (ElementTile picked : tiles) {
            picked.performClick();
            EditModeTestScreen.idle(300);
            for (ElementTile tile : tiles) {
                Bitmap drawn = Bitmap.createBitmap(tile.getWidth(), tile.getHeight(), Bitmap.Config.ARGB_8888);
                tile.draw(new Canvas(drawn));
                int left = right ? tile.getWidth() - 22 : 4, box = 0, check = 0;
                for (int x = left; x < left + 18; x++) for (int y = 4; y < 22; y++) {
                    if (drawn.getPixel(x, y) == SettingsUi.accent()) box++;
                    if (drawn.getPixel(x, y) == ScreenColors.current().onAccent) check++;
                }
                String where = tile.getContentDescription() + " " + box + " " + check;
                if (tile == picked) assertTrue(where, box > 200 && check > 4);
                else assertEquals(where, 0, box);
            }
        }
        ElementTile alone = new ElementTile(tikTok.activity, "A long name without a picture over it", () -> { });
        alone.measure(View.MeasureSpec.makeMeasureSpec(96, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        alone.layout(0, 0, alone.getMeasuredWidth(), alone.getMeasuredHeight());
        TextView name = all(alone, TextView.class).get(0);
        assertTrue("the name is under the mark", name.getTop() + name.getPaddingTop() >= 22);
    }

    @Test public void leavingWithChangesAsksWhatToDoWithThem() throws Exception {
        int before = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        open(Section.VIDEO_INFO);
        size(before + 20);
        tap(Settings.HIDE_FEED_AUTHOR);
        button("Close").performClick();
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");
        assertNull(question());
        assertNotNull(sheet());
        assertEquals("still tried out", before + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertTrue(button("Save").isEnabled());

        EditModeWindow.shown().getDialog().onBackPressed();
        question().onBackPressed();
        settle();
        assertNotNull("Back takes the question back", sheet());

        EditModeWindow.shown().getDialog().onBackPressed();
        answer(AlertDialog.BUTTON_NEGATIVE, "Discard");
        assertNull(sheet());
        assertEquals(before, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse(Settings.HIDE_FEED_AUTHOR.savedValue());
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));

        outline(Section.VIDEO_INFO).performClick();
        EditModeTestScreen.idle(300);
        assertFalse("a new start", button("Save").isEnabled());
        size(before + 10);
        button("Close").performClick();
        answer(AlertDialog.BUTTON_POSITIVE, "Save");
        assertNull(sheet());
        assertEquals(before + 10, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));
    }

    private static String asked() {
        return ((TextView) question().findViewById(android.R.id.message)).getText().toString();
    }

    /** What's under the sheet's title about a restart, or null. */
    static String restartFor() {
        for (TextView text : all(sheet(), TextView.class)) {
            if (text.isShown() && text.getText().toString().startsWith("Restart needed for: ")) return text.getText().toString();
        }
        return null;
    }

    @Test public void theQuestionNamesWhatChanged() throws Exception {
        open(Section.VIDEO_INFO);
        pick("Everything");
        List<String> hides = new ArrayList<>();
        for (SettingsPageRows.Row row : rows().all()) {
            if (EditScreens.place(row) != Section.VIDEO_INFO || !"Video info".equals(row.heading) || !row.hides || row.box != null) continue;
            if (!row.setting().rebootApp && rows().findPreference(row.key).isEnabled()) hides.add(row.title);
        }
        assertTrue(hides.toString(), hides.size() >= 6);
        tap("Video info");
        for (int i = 0; i < 5; i++) tap(hides.get(i));
        button("Close").performClick();
        Set<String> named = new HashSet<>(List.of(asked().split("\n")));
        assertEquals("each on a line of its own", new HashSet<>(hides.subList(0, 5)), named);
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");

        tap(hides.get(5));
        button("Close").performClick();
        String[] six = asked().split("\n");
        assertEquals(6, six.length);
        assertEquals("and 1 more", six[5]);
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");
        size(Settings.FEED_AUTHOR_TEXT_SIZE.savedValue() + 20);
        button("Close").performClick();
        assertTrue(asked(), asked().endsWith("\nand 2 more"));
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");

        tap("Undo: " + rows().findPreference(Settings.FEED_AUTHOR_TEXT_SIZE.key).getTitle());
        for (int i = 1; i < 6; i++) tap("Undo: " + hides.get(i));
        button("Close").performClick();
        assertEquals("only what's still changed", hides.get(0), asked());
    }

    @Test public void aRestartSaysWhatItsFor() throws Exception {
        open(Section.VIDEO_ACTIONS);
        pick("Favorites");
        assertNull(restartFor());
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        String favorites = rows().findPreference(Settings.HIDE_FEED_SAVE_BUTTON.key).getTitle().toString();
        assertEquals("Restart needed for: " + favorites, restartFor());
        pick("Everything");
        tap("Around the video");
        tap(Settings.HIDE_FEED_REPORT_BUTTON);
        assertEquals("not for the others", "Restart needed for: " + favorites, restartFor());
        button("Close").performClick();
        assertTrue(asked(), asked().endsWith("\n\nRestart needed for: " + favorites));
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");
        pick("Favorites");
        tap("Undo: " + favorites);
        assertNull(restartFor());
        assertTrue(button("Save").isEnabled());
        button("Close").performClick();
        assertFalse(asked(), asked().contains("Restart"));
    }

    @Test public void aSaveIsConfirmed() throws Exception {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        ShadowToast.reset();
        button("Save").performClick();
        assertNull("not before it's done", ShadowToast.getTextOfLatestToast());
        settle();
        assertEquals("Saved", ShadowToast.getTextOfLatestToast());

        ShadowToast.reset();
        outline(Section.VIDEO_INFO).performClick();
        EditModeTestScreen.idle(300);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        button("Close").performClick();
        answer(AlertDialog.BUTTON_NEGATIVE, "Discard");
        assertNull("nothing was", ShadowToast.getTextOfLatestToast());
    }

    @Test public void leavingWithoutChangesAsksNothing() throws Exception {
        int before = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        open(Section.VIDEO_INFO);
        size(before + 20);
        size(before);
        assertFalse(button("Save").isEnabled());
        button("Close").performClick();
        assertNull(question());
        settle();
        assertNull(sheet());
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));

        outline(Section.VIDEO_INFO).performClick();
        EditModeTestScreen.idle(300);
        EditModeWindow.shown().getDialog().onBackPressed();
        assertNull(question());
        settle();
        assertNull(sheet());
        assertTrue("Back leaves the sheet first", EditMode.isOpen());
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        assertFalse(EditMode.isOpen());
    }

    @Test public void editModeGoingAwayPutsEverythingBackToo() throws Exception {
        int before = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        open(Section.VIDEO_INFO);
        size(before + 20);
        button("Close").performClick();
        assertNotNull(question());
        EditMode.close();
        settle();
        assertFalse(EditMode.isOpen());
        assertNull("the question goes with it", question());
        assertEquals(before, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));
    }

    @Test public void savingAChangeThatNeedsARestartRestartsTikTokAfterwards() throws Exception {
        List<Boolean> restarts = new ArrayList<>();
        RestartPendingPreference.setRestarterForTests(context -> restarts.add(Settings.HIDE_FEED_SAVE_BUTTON.savedValue()
                && !Setting.preferences.preferences.contains(EditRecovery.KEY)));
        open(Section.VIDEO_ACTIONS);
        pick("Favorites");
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        assertTrue(button("Save and restart").isEnabled());
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        assertFalse("changed back, so there's nothing to restart for", button("Save").isEnabled());

        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        try (PreferenceCommitFailure failure = new PreferenceCommitFailure(
                keys -> keys.contains(Settings.HIDE_FEED_SAVE_BUTTON.key), false)) {
            button("Save and restart").performClick();
            settle();
        }
        assertTrue("not when it wasn't saved", restarts.isEmpty());
        assertNotNull(sheet());

        button("Close").performClick();
        answer(AlertDialog.BUTTON_POSITIVE, "Save and restart");
        assertEquals("once, with everything saved", List.of(true), restarts);
        assertNotEquals("the restart shows it", "Saved", ShadowToast.getTextOfLatestToast());
        assertEquals(Set.of(Settings.HIDE_FEED_SAVE_BUTTON.key), AbstractPreferenceFragment.restartPending);
        assertFalse("TikTok comes back, not the settings", Setting.preferences.preferences.contains(SettingsReturn.PAGE_KEY));
    }

    @Test public void aRestartThatDoesntHappenSaysWhatToDo() throws Exception {
        RestartPendingPreference.setRestarterForTests(context -> {
            throw new IllegalStateException("no launcher");
        });
        open(Section.VIDEO_ACTIONS);
        pick("Favorites");
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        button("Save and restart").performClick();
        settle();
        assertEquals("Couldn't restart TikTok. Close it and open it again.", ShadowToast.getTextOfLatestToast());
        assertTrue(Settings.HIDE_FEED_SAVE_BUTTON.savedValue());
        assertNull(sheet());
    }

    @Test public void aSaveThatFailsKeepsTheSheetAndSaysSo() throws Exception {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        for (boolean breaks : new boolean[] {false, true}) {
            ShadowToast.reset();
            try (PreferenceCommitFailure failure = new PreferenceCommitFailure(keys -> {
                boolean fails = keys.contains(Settings.HIDE_FEED_CAPTION.key);
                if (fails && breaks) throw new OutOfMemoryError("injected");
                return fails;
            }, false)) {
                button("Save").performClick();
                settle();
            }
            assertFalse(Setting.preferences.preferences.contains(Settings.HIDE_FEED_CAPTION.key));
            assertNotNull(sheet());
            assertEquals("Couldn't save the change. Try again.", ShadowToast.getTextOfLatestToast());
            assertEquals("Caption. Hidden when you save", tile("Caption").getContentDescription());
            assertFalse("other settings save again", AbstractPreferenceFragment.settingImportInProgress);
        }
        button("Save").performClick();
        settle();
        assertTrue(Settings.HIDE_FEED_CAPTION.savedValue());
        assertNull(sheet());
    }

    @Test public void aLockWhileItSavesDoesntStopTheSaveOrTheRestart() throws Exception {
        List<Boolean> restarts = new ArrayList<>();
        RestartPendingPreference.setRestarterForTests(context -> restarts.add(Settings.HIDE_FEED_SAVE_BUTTON.savedValue()));
        open(Section.VIDEO_ACTIONS);
        pick("Favorites");
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        button("Save and restart").performClick();
        EditMode.close();
        settle();
        assertFalse(EditMode.isOpen());
        assertEquals(List.of(true), restarts);
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));
    }

    private static String note(Setting<?> setting) {
        ListView list = (ListView) rows().getView();
        for (int i = 0; i < list.getCount(); i++) {
            Object row = list.getItemAtPosition(i);
            if (!(row instanceof Preference) || !setting.key.equals(((Preference) row).getKey())) continue;
            TextView summary = list.getAdapter().getView(i, null, list).findViewById(android.R.id.summary);
            String text = String.valueOf(summary.getText());
            return text.substring(text.lastIndexOf('\n') + 1);
        }
        throw new AssertionError(setting.key);
    }

    @Test @Config(sdk = 35) public void aChangeThatDoesntShowSaysItWillOnTheNextVideo() {
        open(Section.VIDEO_INFO);
        String later = "Shows on the next video";
        size(30);
        assertFalse("not before TikTok had a moment", note(Settings.FEED_AUTHOR_TEXT_SIZE).equals(later));
        EditModeTestScreen.idle(600);
        assertEquals(later, note(Settings.FEED_AUTHOR_TEXT_SIZE));

        size(31);
        ((TextView) view("CAPTION_TITLE_ID")).setTextSize(31);
        EditModeTestScreen.idle(600);
        assertFalse(note(Settings.FEED_AUTHOR_TEXT_SIZE).equals(later));

        size(32);
        EditModeTestScreen.idle(600);
        assertEquals(later, note(Settings.FEED_AUTHOR_TEXT_SIZE));
        tap("Undo: " + rows().findPreference(Settings.FEED_AUTHOR_TEXT_SIZE.key).getTitle());
        EditModeTestScreen.idle(600);
        assertFalse("there's nothing left to show", note(Settings.FEED_AUTHOR_TEXT_SIZE).equals(later));

        size(32);
        EditModeTestScreen.idle(600);
        assertEquals(later, note(Settings.FEED_AUTHOR_TEXT_SIZE));
        ViewGroup info = (ViewGroup) view("ANCHOR_IDS");
        cell.removeView(info);
        tikTok.fill(cell, tikTok.window.getWidth(), tikTok.window.getHeight() - FakeTikTok.BAR);
        EditModeTestScreen.idle(200);
        assertFalse("another video", note(Settings.FEED_AUTHOR_TEXT_SIZE).equals(later));
    }

    private String later(TikTokPreferenceFragment.Section page, String heading, String title) {
        return SettingMatch.showsLater(tikTok.activity,
                new SettingsPageRows.Row(page, heading, title, "", "made_up", null, null, false));
    }

    @Test public void theNextVideoIsOnlyNamedWhereOneBringsTheChange() {
        String next = "Shows on the next video", playing = "Shows when the video plays";
        assertEquals(next, later(PLAYBACK, "Speed", "Default playback speed"));
        assertEquals(next, later(PLAYBACK, "Speed", "Remember the last speed"));
        assertEquals(next, later(INTERFACE, "Video info", "Username text size"));
        assertEquals("this one is only standing still", playing, later(INTERFACE, "Captions", "Caption boldness"));
        assertEquals(playing, later(PLAYBACK, "Player", "Bigger progress bar handle"));
        assertEquals(playing, later(PLAYBACK, "Player", "Where the time goes"));
        assertEquals("the time it was posted", next, later(INTERFACE, "Video info", "Show the time zone"));
        assertEquals(next, later(PLAYBACK, "Landscape", "Full screen button on vertical videos"));
        assertNull("this isn't about the button", later(PLAYBACK, "Landscape", "Keep the next videos in full screen"));
        assertNull("only a hold shows it", later(PLAYBACK, "Speed", "Speed while you hold the video"));
        assertNull("a gesture never shows", later(INTERFACE, "Gestures", "Confirm before liking"));
        assertNull(later(DOWNLOADS, "Video", "Video download quality"));
        assertNull("no video brings it", later(INTERFACE, "Clear display", "Pill corners"));
        assertNull(later(INTERFACE, "Captions", "Caption height in Clear display"));
        assertNull(later(COMMENTS, "", "Comment text size"));
        assertNull(later(FEED_NAVIGATION, "", "For You tab name"));
    }

    @Test @Config(sdk = 35) public void whatOnlyMovesWithTheVideoIsSavedWhileItStands() {
        open(Section.VIDEO);
        assertFalse(Settings.SEEKBAR_TIME.savedValue());
        tap("Player");
        tap("Show the time beside the progress bar");
        assertFalse(note(Settings.SEEKBAR_TIME).equals("Shows when the video plays"));
        EditModeTestScreen.idle(600);
        assertTrue(Settings.SEEKBAR_TIME.savedValue());
        assertEquals("Shows when the video plays", note(Settings.SEEKBAR_TIME));
        Settings.SEEKBAR_TIME.resetToDefault();
    }

    @Test public void theSheetStaysWhenTheVideoTakesItsSectionAway() {
        open(Section.VIDEO_INFO);
        pick("Caption");
        view("ANCHOR_IDS").setVisibility(View.GONE);
        cell.requestLayout();
        EditModeTestScreen.idle(300);
        assertNotNull(sheet());
        assertFalse(outline(Section.VIDEO_INFO).isShown());
        assertTrue(marks().picked.isEmpty());
        assertTrue("with its last picture", all(tile("Caption"), ImageView.class).get(0).isShown());
    }

    @Test public void aSectionWithNothingInSightOpensFromMoreSettings() {
        cell = tikTok.feed(360, 780);
        for (String button : new String[] {"AVATAR", "LIKE", "COMMENT", "FAVORITE", "SHARE", "MUSIC"}) {
            view(button + "_BUTTON_IDS").setVisibility(View.GONE);
        }
        EditModeTestScreen.idle(50);
        EditModeTestScreen.open(tikTok.activity);
        EditModeTestScreen.idle(300);
        assertNull(outline(Section.VIDEO_ACTIONS));
        EditModeWindowTest.withText(window(), "More settings").performClick();
        EditModeTestScreen.idle(0);
        AlertDialog more = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Video actions", more.getListView().getItemAtPosition(0));
        Shadows.shadowOf(more).clickOnItem(0);
        EditModeTestScreen.idle(300);
        assertTrue(tiles().toString(), tiles().contains("Like"));
        assertTrue("nothing to show a picture of", tile("Everything").isSelected());
        for (ElementTile tile : all(sheet(), ElementTile.class)) assertTrue(tile.getHeight() + "dp to tap", tile.getHeight() >= 48);
    }

    @Test public void theButtonsOfAnotherScreenHaveTheirSettingsToo() {
        tikTok.inbox(new InboxFragmentV2(tikTok.activity), 360, 780);
        tikTok.tabs(360, 780, "INBOX");
        openOver(Section.INBOX_TOP);
        assertEquals(List.of("Add people", "Search", "Activity status", "Everything in this section"), tiles());
        assertEquals(List.of("Hide the add people icon"), titles());
        pick("Search");
        assertEquals(List.of("Hide the Inbox search button"), titles());
        assertEquals(1, marks().picked.size());
    }

    @Test public void aProfileOpensOnAllOfItsSettingsWithItsPartsBesideThem() {
        tikTok.bindProfile(tikTok.profile(new I18nMyProfileFragment(tikTok.activity), 360, 780, 380, true));
        openOver(Section.PROFILE_HEADER);
        assertEquals(List.of("Everything in this section", "Profile photo", "Profile counts", "Bio", "Profile views",
                "Add friends", "Profile tabs"), tiles());
        assertTrue(tile("Everything").isSelected());
        pick("Profile photo");
        assertEquals("with the two the first one needs", List.of("Remove story rings", "Remove the LIVE ring",
                "Remove rings on profiles", "Save a profile picture on a long press", "Show the picture before saving",
                "Hide my profile photo on this phone", "Hide the + on my profile photo", "Default photo in Change photo"), titles());
        pick("Profile counts");
        assertEquals(List.of("Hide profile counts or tabs", "Yellow counts for private lists", "Local profile counts",
                "Own profile counts"), titles());
        assertEquals("One line around each", 3, marks().picked.size());
        pick("Bio");
        assertEquals(List.of("Copy bio and IDs", "Tap @names in bios", "Links to other apps in bios"), titles());
        pick("Profile tabs");
        assertEquals(List.of("Keep the Favorites tab", "Hide or reorder profile tabs"), titles());
        assertTrue(marks().picked.isEmpty());
    }

    @Test public void onlyOnesOwnPhotoIsMarkedAsHidden() {
        for (boolean own : new boolean[] {false, true}) {
            FrameLayout page = tikTok.profile(new I18nMyProfileFragment(tikTok.activity), 360, 780, 380, true);
            tikTok.bindProfile(page);
            // Nobody else's profile has the profile views button.
            if (!own) ((ViewGroup) page.getChildAt(1)).removeViewAt(0);
            openOver(Section.PROFILE_HEADER);
            pick("Profile photo");
            tap(Settings.HIDE_MY_PROFILE_PHOTO);
            assertEquals(own ? 1 : 0, marks().hidden.size());
            assertEquals(own ? "Profile photo. Hidden when you save" : "Profile photo",
                    tile("Profile photo").getContentDescription());
            EditMode.close();
            tikTok.window.removeView(page);
            EditModeTestScreen.idle(300);
        }
    }

    @Test public void theInboxsOwnRowsHaveTheirSettings() {
        tikTok.bindInbox(tikTok.inbox(new InboxFragmentV2(tikTok.activity), 360, 780), "Activity", "Archive");
        tikTok.tabs(360, 780, "INBOX");
        openOver(Section.INBOX_MESSAGES);
        assertEquals(List.of("Everything in this section", "Activity", "Archive", "Message requests", "Streak"), tiles());
        pick("Archive");
        assertEquals(List.of("Hide archive"), titles());
        assertEquals(1, marks().picked.size());
        tap("Hide archive");
        assertEquals(1, marks().hidden.size());
        pick("Message requests");
        assertEquals("There are none now", List.of(), marks().picked);
        assertEquals(List.of("Hide message requests"), titles());
        pick("Streak");
        assertTrue(titles().toString(), titles().containsAll(List.of("Hide message streaks", "Hide Streak Pet", "Who to message")));
    }

    /** The video info with a tag beside it, in TikTok's own words or in someone's. */
    private void openWithTag(String words) throws Exception {
        View screen = tikTok.activity.getWindow().getDecorView();
        cell = tikTok.feed(screen.getWidth(), screen.getHeight());
        tag = tikTok.tag(cell, words, 140, 600);
        openOver(Section.VIDEO_INFO);
        settle();
    }

    static ListView scrollDown() {
        ListView list = (ListView) rows().getView();
        while (list.canScrollVertically(1)) list.scrollListBy(list.getHeight() / 2);
        EditModeTestScreen.idle(50);
        return list;
    }

    /** The text of the report that's open, whether its details are or not. */
    static TextView report() {
        for (ReportPage page : all(sheet(), ReportPage.class)) {
            for (TextView text : all(page, TextView.class)) {
                if (text.getText().toString().startsWith("### Requested behavior")) return text;
            }
        }
        return null;
    }

    private static FoldRow details() {
        return all(sheet(), FoldRow.class).get(0);
    }

    @Test public void whatHasNoSettingIsBesideTheOtherTilesAndSaysSo() throws Exception {
        openWithTag("LIVE event");
        assertEquals(List.of("LIVE event. No setting"), loose());
        ViewGroup strip = (ViewGroup) tile("Caption").getParent();
        assertSame("the last one", tile("LIVE event"), strip.getChildAt(strip.getChildCount() - 1));
        assertTrue(EditModeWindowTest.withText(tile("LIVE event"), "No setting").isShown());
        assertNull(EditModeWindowTest.withText(tile("Caption"), "No setting"));
        Bitmap picture = ((BitmapDrawable) all(tile("LIVE event"), ImageView.class).get(0).getDrawable()).getBitmap();
        assertEquals("120 x 28", picture.getWidth() + " x " + picture.getHeight());

        tag.setVisibility(View.GONE);
        cell.requestLayout();
        EditModeTestScreen.idle(700);
        settle();
        assertEquals("gone with its video", List.of(), loose());
        assertEquals("Everything in this section", strip.getChildAt(strip.getChildCount() - 1).getContentDescription());
    }

    @Test public void aTapOnOneShowsExactlyWhatItsFileWillHold() throws Exception {
        openWithTag("LIVE event");
        pick("LIVE event");

        String text = report().getText().toString();
        assertTrue(text, text.contains("A Hushfeed setting for \"LIVE event\"") && text.contains(TagTap.class.getName()));
        assertEquals("marked on the screen", 1, marks().picked.size());
        assertTrue(marks().picked.get(0).contains(at(tag)));
        assertFalse("instead of the settings", rows().getView().isShown());
        assertFalse(button("Close").isShown());

        button("Copy details").performClick();
        EditModeTestScreen.idle(50);
        ClipboardManager clipboard = (ClipboardManager) tikTok.activity.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals(text, clipboard.getPrimaryClip().getItemAt(0).getText().toString());

        button("Save report").performClick();
        EditModeTestScreen.idle(50);
        Intent asked = Shadows.shadowOf(tikTok.activity).getNextStartedActivity();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, asked.getAction());
        assertEquals("hushfeed-element-live-event.txt", asked.getStringExtra(Intent.EXTRA_TITLE));
        assertNull("nothing else is opened", Shadows.shadowOf(tikTok.activity).getNextStartedActivity());
    }

    @Test public void aReportsDetailsAreClosedUntilTheyreAskedFor() throws Exception {
        openWithTag("LIVE event");
        pick("LIVE event");
        assertFalse(report().isShown());
        assertTrue("said before it's opened", EditModeWindowTest.withText(details(),
                "This is exactly what the file will hold. Nothing is sent.").isShown());
        assertTrue(details().getHeight() + "dp to tap", details().getHeight() >= 48);
        String text = report().getText().toString();
        button("Copy details").performClick();
        EditModeTestScreen.idle(50);
        ClipboardManager clipboard = (ClipboardManager) tikTok.activity.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals("all of it", text, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        assertEquals("all of it", text, savedReport());

        details().performClick();
        EditModeTestScreen.idle(50);
        assertTrue(report().isShown());
        assertTrue(button("Save report").isShown() && button("Copy details").isShown());
        savedReport();
        assertTrue("still open after the file picker", report().isShown());
        details().performClick();
        EditModeTestScreen.idle(50);
        assertFalse(report().isShown());

        details().performClick();
        button("Back").performClick();
        EditModeTestScreen.idle(50);
        pick("LIVE event");
        assertFalse("each report starts closed", report().isShown());
    }

    /** What the phone's file picker gets of the report that's open. */
    private String savedReport() throws Exception {
        DocumentExportProvider files = DocumentExportProvider.register(tikTok.activity);
        button("Save report").performClick();
        EditModeTestScreen.idle(50);
        Fragment request = tikTok.activity.getFragmentManager().findFragmentByTag("hushfeed_element_report");
        request.onActivityResult(Shadows.shadowOf(tikTok.activity).getNextStartedActivityForResult().requestCode,
                Activity.RESULT_OK, new Intent().setData(files.uri));
        EditModeTestScreen.idle(50);
        for (int i = 0; i < 2000 && DocumentOperation.busy(DocumentOperation.Kind.ELEMENT_REPORT); i++) Thread.sleep(5);
        settle();
        return new String(Files.readAllBytes(files.file.toPath()), StandardCharsets.UTF_8);
    }

    @Test public void aScreenReaderHearsWhetherTheDetailsAreOpen() throws Exception {
        openWithTag("LIVE event");
        pick("LIVE event");
        for (boolean open : new boolean[] {false, true}) {
            AccessibilityNodeInfo row = details().createAccessibilityNodeInfo();
            String state = open ? "Expanded" : "Collapsed";
            boolean apart = Build.VERSION.SDK_INT >= 30;
            assertEquals("Report details. " + (apart ? "" : state + ". ")
                    + "This is exactly what the file will hold. Nothing is sent.", row.getContentDescription().toString());
            if (apart) assertEquals(state, row.getStateDescription().toString());
            assertEquals("android.widget.Button", row.getClassName().toString());
            assertEquals(open, report().isShown());
            assertEquals(!open, details().performAccessibilityAction(AccessibilityNodeInfo.ACTION_EXPAND, null));
            EditModeTestScreen.idle(50);
            assertTrue(report().isShown());
        }
        assertTrue(details().performAccessibilityAction(AccessibilityNodeInfo.ACTION_COLLAPSE, null));
        EditModeTestScreen.idle(50);
        assertFalse(report().isShown());
    }

    @Test public void aReportKeepsTheChangesThatArentSavedYet() throws Exception {
        openWithTag("LIVE event");
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        pick("LIVE event");
        button("Save report").performClick();
        EditModeTestScreen.idle(50);
        Fragment request = tikTok.activity.getFragmentManager().findFragmentByTag("hushfeed_element_report");
        request.onActivityResult(Shadows.shadowOf(tikTok.activity).getNextStartedActivityForResult().requestCode,
                Activity.RESULT_CANCELED, null);
        settle();
        assertNotNull("back to the report", report());

        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        assertNull(question());
        assertNull(report());
        assertTrue(rows().getView().isShown());
        assertTrue(button("Save").isEnabled());
        assertEquals(List.of(at(view("CAPTION_IDS"))), marks().hidden);
        assertEquals("the caption is marked again", 1, marks().picked.size());
        assertTrue(marks().picked.get(0).contains(at(view("CAPTION_IDS"))));

        pick("LIVE event");
        button("Back").performClick();
        EditModeTestScreen.idle(50);
        assertNull(report());
        assertNotNull(sheet());
    }

    /** What has the keyboard's focus, by the words on it. */
    private static String focused() {
        View on = window().findFocus();
        if (on instanceof EditText) return ((EditText) on).getHint().toString();
        if (!(on instanceof ListView)) return String.valueOf(on instanceof TextView ? ((TextView) on).getText() : on.getContentDescription());
        Preference row = (Preference) ((ListView) on).getSelectedItem();
        return row == null ? "scrolled" : row.getTitle().toString();
    }

    /** Presses {@code key} until the focus stays put, and gives each stop once. */
    private static List<String> stops(int key) {
        List<String> stops = new ArrayList<>(List.of(focused()));
        for (int same = 0; same < 3; same++) {
            EditModeTestScreen.press(key);
            if (stops.contains(focused()) || focused().equals("scrolled")) continue;
            stops.add(focused());
            same = -1;
        }
        return stops;
    }

    private static void goDownToTheTiles() {
        for (int i = 0; i < 5 && !focused().equals("Username"); i++) EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("Username", focused());
    }

    @Test public void escapeDoesWhatBackDoes() throws Exception {
        openWithTag("LIVE event");
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        pick("LIVE event");
        EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE);
        assertNull(report());
        assertNull(question());
        EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE);
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");
        assertTrue(button("Save").isEnabled());
    }

    private void startScreenReader() {
        AccessibilityManager reader = (AccessibilityManager) tikTok.activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        Shadows.shadowOf(reader).setEnabled(true);
        Shadows.shadowOf(reader).setTouchExplorationEnabled(true);
    }

    /** A window isn't visible to a reader below API 26 here. */
    @Test @Config(sdk = 35) public void aScreenReaderFollowsWhatOpensAndCloses() throws Exception {
        startScreenReader();
        openWithTag("LIVE event");
        EditModeTestScreen.idle(500);
        assertTrue(sheet().title().isAccessibilityFocused());
        assertFalse("only what's in it", sheet().isClickable() || sheet().isFocusable());

        tile("Caption").performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        pick("Caption");
        settle();
        assertTrue("its settings came in under it", tile("Caption").isAccessibilityFocused());

        pick("LIVE event");
        EditModeTestScreen.idle(500);
        assertTrue(all(sheet(), ReportPage.class).get(0).title().isAccessibilityFocused());
        button("Back").performClick();
        EditModeTestScreen.idle(500);
        assertTrue(tile("LIVE event").isAccessibilityFocused());

        button("Close").performClick();
        settle();
        EditModeTestScreen.idle(500);
        assertTrue(outline(Section.VIDEO_INFO).isAccessibilityFocused());
    }

    @Test public void aKeyboardGoesThroughAllOfItAndBack() throws Exception {
        new Instrumentation().setInTouchMode(false);
        openWithTag("LIVE event");
        List<String> down = new ArrayList<>(List.of("Username"));
        for (String title : titles()) down.add(title);
        assertEquals(down, stops(KeyEvent.KEYCODE_DPAD_DOWN));

        List<String> up = stops(KeyEvent.KEYCODE_DPAD_UP);
        Collections.reverse(down);
        assertEquals(down, up.subList(0, down.size()));
        assertEquals("Search this section", up.get(down.size()));
        assertTrue(up.toString(), List.of("Save", "Close").contains(up.get(down.size() + 1)));
        assertTrue(up.toString(), up.get(down.size() + 2).startsWith("Settings"));
        goDownToTheTiles();
        List<String> across = stops(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(List.of("Username", "Date", "Caption", "Music", "Country", "Everything in this section", "LIVE event. No setting"),
                across.subList(0, 7));
    }

    @Test public void pickingATileKeepsTheKeyboardOnItAndClosingGoesBackToTheOutline() throws Exception {
        new Instrumentation().setInTouchMode(false);
        openWithTag("LIVE event");
        // Only a list that was scrolled asks the strip again which tile gets the focus.
        stops(KeyEvent.KEYCODE_DPAD_DOWN);
        stops(KeyEvent.KEYCODE_DPAD_UP);
        goDownToTheTiles();
        for (int i = 0; i < 4 && !focused().equals("Country"); i++) EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("Country", focused());
        assertFalse(tile("Country").isSelected());
        EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
        settle();
        assertTrue(tile("Country").isSelected());
        assertTrue(titles().toString(), titles().contains("Show where a video was posted"));
        assertEquals("Country", focused());

        EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE);
        settle();
        assertNull(sheet());
        assertSame(outline(Section.VIDEO_INFO), window().findFocus());
    }

    /** The list scrolls first where the next row isn't in sight yet. */
    private static void goDownTo(String title) {
        for (int i = 0; i < 9 && !focused().equals(title); i++) EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(title, focused());
    }

    @Test public void aKeyboardAndAScreenReaderGoBackToTheRowThatWasUndone() throws Exception {
        new Instrumentation().setInTouchMode(false);
        startScreenReader();
        open(Section.VIDEO_INFO);
        pick("Caption");
        goDownTo("Hide the caption");
        EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
        goDownTo("Undo: Hide the caption");
        EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
        EditModeTestScreen.idle(600);
        assertFalse(button("Save").isEnabled());
        assertEquals("Hide the caption", focused());
        View row = ((ListView) rows().getView()).getSelectedView();
        assertEquals("Hide the caption", ((TextView) row.findViewById(android.R.id.title)).getText().toString());
        if (Build.VERSION.SDK_INT >= 26) assertTrue(row.isAccessibilityFocused());
    }

    private void focusShows() throws Exception {
        new Instrumentation().setInTouchMode(false);
        openWithTag("Playlist");
        assertTrue(tile("Username").isSelected());
        for (View each : List.of(button("Close"), tile("Username"), tile("Date"))) EditModeTestScreen.assertShowsFocus(each);
        pick("Playlist");
        List<String> buttons = new ArrayList<>();
        for (View each : sheet().getFocusables(View.FOCUS_DOWN)) {
            if (!each.hasOnClickListeners()) continue;
            EditModeTestScreen.assertShowsFocus(each);
            buttons.add(String.valueOf(each instanceof TextView ? ((TextView) each).getText() : each.getContentDescription()));
        }
        assertEquals(buttons.toString(), List.of("Back", "Save report", "Copy details"), buttons.subList(0, 3));
        assertTrue("no setting to open", buttons.size() > 4);
        assertTrue(buttons.toString(), buttons.get(buttons.size() - 1).startsWith("Report details"));
    }

    @Test @Config(sdk = 35) public void theButtonWithTheFocusStandsOut() throws Exception {
        focusShows();
    }

    @Test @Config(sdk = 35, qualifiers = "w360dp-h780dp-night-mdpi") public void theButtonWithTheFocusStandsOutInTheDark()
            throws Exception {
        focusShows();
    }

    @Test public void aSettingThatMayAlreadyDoItOpensItsRow() throws Exception {
        openWithTag("Playlist");
        pick("Playlist");
        assertNotNull(EditModeWindowTest.withText(sheet(), "Hushfeed may already have this"));
        TextView match = null;
        for (TextView text : all(sheet(), TextView.class)) {
            if (match == null && text.isShown() && text.isClickable() && text.getText().toString().contains("playlist")) match = text;
        }
        assertNotNull(match);
        match.performClick();
        Intent opened = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(opened);
        assertNull(opened.getData());
        assertTrue(EditMode.isOpen());
    }

    @Test public void whatSomeoneWroteIsNeverSearchedFor() throws Exception {
        TikTokLabels.source = new FakeLabels();
        openWithTag("Playlist");
        assertEquals(List.of("Button, at the bottom. No setting"), loose());
        pick("Button, at the bottom");
        assertNull(EditModeWindowTest.withText(sheet(), "Hushfeed may already have this"));
        assertFalse(report().getText().toString().contains("Playlist"));
    }

    @Test public void aPhoneKeepsTheTopOfItsScreen() {
        open(Section.VIDEO_ACTIONS);
        Rect sheet = at(sheet());
        assertEquals(new Rect(0, 780 - 468, 360, 780), sheet);
        for (String name : tiles()) {
            pick(name);
            assertEquals(name, sheet, at(sheet()));
        }
    }

    @Test @Config(sdk = 35, qualifiers = "w900dp-h700dp-mdpi") public void aWideScreenKeepsTheSectionInSight() {
        open(Section.VIDEO_ACTIONS);
        assertEquals("the buttons are on the right", new Rect(0, 0, 400, 700), at(sheet()));
        button("Close").performClick();
        EditModeTestScreen.idle(300);
        outline(Section.VIDEO).performClick();
        EditModeTestScreen.idle(300);
        assertEquals("the video is everywhere", 900, at(sheet()).right);
    }

    @Test @Config(sdk = 35, qualifiers = "w900dp-h700dp-mdpi") public void besideTheCommentsTheSheetLiesOverTheOtherSide() {
        for (boolean right : new boolean[] {true, false}) {
            cell = tikTok.feed(500, 700);
            for (int i = 0; i < tikTok.window.getChildCount(); i++) {
                tikTok.window.getChildAt(i).setTranslationX(right ? 0 : 400);
            }
            tikTok.comments(right ? 500 : 0, 0, 400, 700, 12);
            openOver(Section.VIDEO_ACTIONS);
            assertEquals("editing the video", right ? 500 : 0, at(sheet()).left);
            assertTrue(tile("Like").getContentDescription().toString(), marks().picked.get(0).left >= (right ? 0 : 400));
            button("Close").performClick();
            EditModeTestScreen.idle(300);
            outline(Section.COMMENT_LIST).performClick();
            EditModeTestScreen.idle(300);
            assertEquals("editing the comments", right ? 0 : 500, at(sheet()).left);
            assertTrue(tiles().toString(), tiles().contains("Profile photo"));
            EditMode.close();
            EditModeTestScreen.idle(300);
            tikTok.window.removeAllViews();
        }
    }

    @Test @Config(sdk = 35) public void unfoldingMovesTheSheetToTheSideAndFoldingBack() {
        open(Section.VIDEO_ACTIONS);
        View window = new View(tikTok.activity);
        window.layout(0, 0, 900, 700);
        sheet().fit(window, new Rect(780, 300, 900, 600), 0);
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) sheet().getLayoutParams();
        assertEquals(400, place.width);
        assertEquals(Gravity.LEFT, place.gravity & Gravity.HORIZONTAL_GRAVITY_MASK);
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, place.height);
        window.layout(0, 0, 360, 780);
        sheet().fit(window, new Rect(240, 300, 360, 600), 0);
        place = (FrameLayout.LayoutParams) sheet().getLayoutParams();
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, place.width);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, place.height);
        assertEquals(Gravity.BOTTOM, place.gravity & Gravity.VERTICAL_GRAVITY_MASK);
    }
}
