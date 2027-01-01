/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.PickerTest.picker;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tap;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.preference.Preference;
import android.text.Layout;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BooleanSetting;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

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
import org.robolectric.shadows.ShadowDialog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Everything edit mode shows, from the outlines to the report: that anyone can find it, read it and use it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class EditModeAccessTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private final Set<String> wrong = new LinkedHashSet<>();
    private FakeTikTok tikTok;
    private FrameLayout cell;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        FakeLabels labels = new FakeLabels();
        labels.files.put(FakeLabels.ENGLISH, FakeLabels.pack("LIVE event"));
        TikTokLabels.source = labels;
        new Instrumentation().setInTouchMode(true);
    }

    @After public void tearDown() throws Exception {
        if (tikTok != null) tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
        Utils.setIsDarkModeEnabled(true);
    }

    private interface Check {
        void of(String where, View window);
    }

    private static void back() throws Exception {
        EditModeWindow.shown().getDialog().onBackPressed();
        settle();
    }

    private static void press(View button) throws Exception {
        assertTrue(button.performClick());
        settle();
    }

    private static View dialog() {
        View view = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(view != window());
        return view;
    }

    private static void pick(Element element) throws Exception {
        for (ElementTile tile : all(sheet(), ElementTile.class)) {
            if (SettingMatch.title(tile.getContext(), element).contentEquals(all(tile, TextView.class).get(0).getText())) {
                press(tile);
                return;
            }
        }
        throw new AssertionError(element.name());
    }

    /** Goes through all of edit mode the way a person would. */
    private void everywhere(Check check) throws Exception {
        View screen;
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        screen = tikTok.activity.getWindow().getDecorView();
        int width = screen.getWidth(), height = screen.getHeight();
        cell = tikTok.feed(width, height);
        tikTok.tako(cell, width - 55, height - 492);
        tikTok.autoScroll(width - 44, 86);
        tikTok.tag(cell, "LIVE event", 6, 150);
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.openAsItIs(tikTok.activity));
        settle();
        check.of("the outlines the first time", window());

        press(all(window(), EditModeBar.class).get(0).finger);
        check.of("the picker", window());
        press(picker().control.finger);
        check.of("everything on the screen", window());
        back();
        picker().tap(width - 38, height - 360);
        settle();
        check.of("what's under the finger", window());
        back();
        back();
        check.of("the outlines", window());

        press(outline(Section.VIDEO_ACTIONS));
        pick(Element.FAVORITES);
        check.of("a section", window());
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        settle();
        check.of("a change that needs a restart", window());
        showUndo();
        check.of("its undo", window());
        press(all(sheet(), SheetHandle.class).get(0));
        check.of("the strip", window());
        press(all(sheet(), SheetHandle.class).get(0));
        back();
        check.of("the question", dialog());
        ((android.app.AlertDialog) ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
        settle();

        press(outline(Section.VIDEO));
        check.of("a long section", window());
        EditText box = all(sheet(), EditText.class).get(0);
        box.setText("e");
        settle();
        check.of("a search", window());
        box.setText("qqqqq");
        settle();
        check.of("a search with no match", window());
        back();
        back();

        press(outline(Section.VIDEO_INFO));
        pick(Element.CREATOR);
        openEditor(Settings.FEED_AUTHOR_TEXT_SIZE.key);
        check.of("a number", dialog());
        ShadowDialog.getLatestDialog().dismiss();
        settle();
        back();

        for (Section section : Section.values()) {
            if (outline(section) == null || !outline(section).isShown()) continue;
            press(outline(section));
            if (!sheet().loose.tiles.isEmpty()) break;
            back();
        }
        press(sheet().loose.tiles.values().iterator().next());
        check.of("a report", window());
        press(all(sheet(), FoldRow.class).get(0));
        check.of("a report's details", window());
        EditMode.close();
        tikTok.close();
        settle();
    }

    private static View showUndo() {
        ListView list = (ListView) rows().getView();
        for (int i = 0; i < list.getCount(); i++) {
            if (!(list.getItemAtPosition(i) instanceof Preference)
                    || !String.valueOf(((Preference) list.getItemAtPosition(i)).getTitle()).endsWith(titleOf(list.getItemAtPosition(i - 1)))) continue;
            list.setSelection(i);
            EditModeTestScreen.idle(50);
            return list.getChildAt(0);
        }
        throw new AssertionError("nothing to undo");
    }

    private static String titleOf(Object row) {
        return row instanceof Preference ? String.valueOf(((Preference) row).getTitle()) : "?";
    }

    private static void openEditor(String key) {
        ListView list = (ListView) rows().getView();
        for (int i = 0; i < list.getCount(); i++) {
            if (list.getItemAtPosition(i) != rows().findPreference(key)) continue;
            rows().getPreferenceScreen().onItemClick(list, null, i, 0);
            EditModeTestScreen.idle(50);
            return;
        }
        throw new AssertionError(key);
    }

    private static String named(View view) {
        CharSequence name = view.getContentDescription();
        if (name == null && view instanceof TextView) name = ((TextView) view).getText();
        if (TextUtils.isEmpty(name) && view instanceof EditText) name = ((EditText) view).getHint();
        return view.getClass().getSimpleName() + " \"" + name + "\"";
    }

    private static boolean isInSight(View view) {
        return view.isShown() && view.getGlobalVisibleRect(new Rect());
    }

    private static final Set<String> ROLES = Set.of("android.widget.Button", "android.widget.EditText", "android.widget.CheckBox",
            "android.widget.Switch", "android.widget.ImageButton", "android.widget.ToggleButton");

    /** A name, a role, a way for the keyboard and a switch to get there, and 48dp for a finger. */
    private void canBeUsed(String where, View window) {
        for (View view : all(window, View.class)) {
            boolean isRow = view.getParent() instanceof ListView && ((ListView) view.getParent()).getAdapter()
                    .isEnabled(((ListView) view.getParent()).getPositionForView(view));
            if (!isInSight(view) || !isRow && !view.isClickable() || view instanceof ListView) continue;
            String what = where + ": " + named(view) + " ";
            if (!isRow && !view.isImportantForAccessibility()) {
                if (!hasAnotherWay(view)) wrong.add(what + "is for fingers only");
                continue;
            }
            if (view.getHeight() < 48 || view.getWidth() < 48) wrong.add(what + view.getWidth() + "x" + view.getHeight());
            if (isRow) continue;
            if (!view.isFocusable()) wrong.add(what + "takes no focus");
            if (what.contains("\"null\"") || what.contains("\"\"")) wrong.add(what + "has no name");
            String role = String.valueOf(view.createAccessibilityNodeInfo().getClassName());
            if (!ROLES.contains(role)) wrong.add(what + "is a " + role);
        }
    }

    /** The picker lists all its layer can be tapped for, a name opens what its outline opens, and a sheet is over both. */
    private static boolean hasAnotherWay(View view) {
        if (view instanceof TapLayer) return true;
        for (Section section : Section.values()) {
            View outline = outline(section);
            if (outline == null) continue;
            if (view == outline) return sheet() != null;
            if (view instanceof TextView && ((TextView) view).getText().toString().contentEquals(outline.getContentDescription())) return true;
        }
        return false;
    }

    private static Rect inWindow(View view) {
        int[] at = new int[2];
        view.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }

    /** No line lost or shortened, and nothing past the edge of what it's in, but for what scrolls. */
    private void isWhole(String where, View window) {
        for (TextView text : all(window, TextView.class)) {
            if (!isInSight(text) || text.length() == 0 || text.getLayout() == null) continue;
            String what = where + ": " + named(text) + " ";
            Layout lines = text.getLayout();
            int wide = text.getWidth() - text.getTotalPaddingLeft() - text.getTotalPaddingRight();
            if (lines.getHeight() > text.getHeight() - text.getTotalPaddingTop() - text.getTotalPaddingBottom() + 1) wrong.add(what + "loses a line");
            for (int i = 0; i < lines.getLineCount(); i++) {
                if (lines.getEllipsisCount(i) > 0) wrong.add(what + "is shortened");
                if (lines.getLineMax(i) > wide + 1) wrong.add(what + "is cut off");
            }
            Rect at = inWindow(text);
            boolean across = true, down = true;
            for (ViewParent in = text.getParent(); in instanceof View; in = in.getParent()) {
                Rect around = inWindow((View) in);
                if (in instanceof ListView || in instanceof ScrollView) down = false;
                if (in instanceof HorizontalScrollView) across = false;
                if (across && (at.left < around.left || at.right > around.right)
                        || down && (at.top < around.top || at.bottom > around.bottom)) {
                    wrong.add(what + at + " is partly outside of " + in.getClass().getSimpleName() + " " + around);
                }
            }
        }
    }

    private static double contrast(int one, int other) {
        double first = Color.luminance(one), second = Color.luminance(other);
        return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
    }

    /** What {@code window} looks like over a video of one color, dimmed the way edit mode does. */
    private static Bitmap drawn(View window, int video) {
        Bitmap picture = Bitmap.createBitmap(window.getWidth(), window.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.drawColor(video);
        float dim = EditModeWindow.shown().getDialog().getWindow().getAttributes().dimAmount;
        if (window == window()) canvas.drawColor(Color.argb(Math.round(255 * dim), 0, 0, 0));
        window.draw(canvas);
        return picture;
    }

    private static final int[] VIDEOS = {Color.WHITE, Color.BLACK, Color.GRAY, SettingsUi.OVERLAY_ACCENT};

    private static String over(int video) {
        return " over #" + Integer.toHexString(video).substring(2);
    }

    private static String rounded(double ratio) {
        return String.format(Locale.ROOT, "%.2f", ratio);
    }

    /** Against what's drawn behind each text, whatever the video is like. */
    private void canBeRead(String where, View window) {
        Map<TextView, ColorStateList> colors = new LinkedHashMap<>();
        Map<TextView, Integer> shown = new LinkedHashMap<>();
        for (TextView text : all(window, TextView.class)) {
            // A dialog's title has colors of its own, which ShimmerTitleTest measures.
            if (!isInSight(text) || !text.isEnabled() || text.getPaint().getShader() != null) continue;
            colors.put(text, text.getTextColors());
            shown.put(text, text.length() > 0 ? text.getCurrentTextColor() : text.getCurrentHintTextColor());
        }
        Bitmap with = drawn(window, VIDEOS[0]);
        for (TextView text : colors.keySet()) text.setTextColor(Color.TRANSPARENT);
        for (int video : VIDEOS) {
            Bitmap without = drawn(window, video);
            for (Map.Entry<TextView, Integer> each : shown.entrySet()) {
                double least = 21;
                for (Rect line : lines(each.getKey(), without)) {
                    boolean seen = video != VIDEOS[0];
                    for (int x = line.left; x < line.right; x++) for (int y = line.top; y < line.bottom; y++) {
                        seen |= with.getPixel(x, y) != without.getPixel(x, y);
                        if (x % 3 == 0 && y % 3 == 0) least = Math.min(least, contrast(each.getValue(), without.getPixel(x, y)));
                    }
                    if (!seen && line.height() > 8) wrong.add(where + ": " + named(each.getKey()) + " " + line + " is behind something");
                }
                if (least < 4.5) wrong.add(where + ": " + named(each.getKey()) + " has " + rounded(least) + over(video));
            }
        }
        for (Map.Entry<TextView, ColorStateList> each : colors.entrySet()) each.getKey().setTextColor(each.getValue());
    }

    /** An outline, an icon or the handle, by the colors beside each other in it. */
    private void standsOut(String where, View window) {
        for (View view : all(window, View.class)) {
            boolean drawing = view instanceof SheetHandle || view.getClass() == ImageView.class && view.isClickable()
                    || view.getClass() == View.class && view.isClickable();
            if (!drawing || !isInSight(view)) continue;
            // The outline of what's edited can be under the sheet.
            if (sheet() != null && view.getClass() == View.class && at(sheet()).contains(at(view))) continue;
            for (int video : VIDEOS) {
                Bitmap with = drawn(window, video);
                view.setVisibility(View.INVISIBLE);
                Bitmap without = drawn(window, video);
                view.setVisibility(View.VISIBLE);
                double most = most(view, with, without, true);
                if (most < 3) wrong.add(where + ": " + named(view) + " has " + rounded(most) + over(video));
            }
        }
    }

    /** How much what's only in one of them differs from what's beside it there, or from what's in the other. */
    private static double most(View view, Bitmap with, Bitmap without, boolean beside) {
        Rect at = new Rect();
        view.getGlobalVisibleRect(at);
        double most = 1;
        if (!at.intersect(0, 0, with.getWidth(), with.getHeight())) return most;
        for (int x = at.left; x < at.right; x++) for (int y = at.top; y < at.bottom; y++) {
            int pixel = with.getPixel(x, y);
            if (pixel == without.getPixel(x, y)) continue;
            if (!beside) most = Math.max(most, contrast(pixel, without.getPixel(x, y)));
            else if (x > at.left && y > at.top) {
                most = Math.max(most, Math.max(contrast(pixel, with.getPixel(x - 1, y)), contrast(pixel, with.getPixel(x, y - 1))));
            }
        }
        return most;
    }

    /** What changes on a button when the keyboard gets to it. */
    private void showsTheFocus(String where, View window) {
        for (View view : all(window, View.class)) {
            if (!isInSight(view) || !view.isClickable() || !view.isFocusable() || !view.isEnabled() || view instanceof ListView) continue;
            if (!view.isImportantForAccessibility()) continue;
            for (int video : VIDEOS) {
                if (!view.requestFocus()) {
                    wrong.add(where + ": " + named(view) + " refuses the focus");
                    break;
                }
                Bitmap with = drawn(window, video);
                view.setFocusable(false);
                Bitmap without = drawn(window, video);
                view.setFocusable(true);
                double most = most(view, with, without, false);
                if (most < 3) wrong.add(where + ": " + named(view) + " changes by " + rounded(most) + over(video));
            }
        }
    }

    /** Where each line of {@code text} is that's in sight. */
    private static List<Rect> lines(TextView text, Bitmap window) {
        Layout lines = text.getLayout();
        Rect seen = new Rect(), at = inWindow(text);
        text.getGlobalVisibleRect(seen);
        List<Rect> all = new ArrayList<>();
        for (int i = 0; lines != null && i < lines.getLineCount(); i++) {
            int left = at.left + text.getTotalPaddingLeft() + (int) lines.getLineLeft(i), top = at.top + text.getTotalPaddingTop();
            Rect line = new Rect(left, top + lines.getLineTop(i), left + (int) lines.getLineMax(i), top + lines.getLineBottom(i));
            boolean empty = lines.getText().subSequence(lines.getLineStart(i), lines.getLineEnd(i)).toString().trim().isEmpty();
            if (!empty && line.intersect(seen) && line.intersect(0, 0, window.getWidth(), window.getHeight())) all.add(line);
        }
        return all;
    }

    private void open(Section section) throws Exception {
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        View screen = tikTok.activity.getWindow().getDecorView();
        cell = tikTok.feed(screen.getWidth(), screen.getHeight());
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        settle();
        press(outline(section));
    }

    private static TextView labeled(String english) {
        String label = L10n.t(sheet().getContext(), english);
        for (TextView text : all(sheet(), TextView.class)) if (text.isShown() && label.contentEquals(text.getText())) return text;
        return null;
    }

    /** The least room between two of them, across or down. */
    private static int between(View one, View other) {
        Rect first = at(one), second = at(other);
        int across = Math.max(second.left - first.right, first.left - second.right);
        return Math.max(across, Math.max(second.top - first.bottom, first.top - second.bottom));
    }

    /** In every language, over the settings and in the strip. */
    private void hasRoomBetweenTheButtons() throws Exception {
        for (String language : L10n.PICK_VALUES) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            hasRoomBetweenTheButtons(language, Element.FAVORITES, Settings.HIDE_FEED_SAVE_BUTTON, "Save and restart");
            // Nothing says what the restart is for, so the settings start higher.
            hasRoomBetweenTheButtons(language, Element.LIKE, Settings.CONFIRM_LIKE, "Save");
        }
    }

    private void hasRoomBetweenTheButtons(String language, Element element, BooleanSetting changed, String label) throws Exception {
        open(element.section);
        pick(element);
        tap(changed);
        settle();
        View save = labeled(label), close = labeled("Close"), undo = showUndo();
        assertTrue(language + " " + at(save) + at(close), between(save, close) >= 8);
        assertTrue(language + " " + at(undo) + at(save) + at(close), between(save, undo) >= 8 && between(close, undo) >= 8);
        assertTrue(language + " " + sheet().getTop(), sheet().getTop() >= 0);
        press(all(sheet(), SheetHandle.class).get(0));
        assertTrue(language + " " + at(save) + at(close), between(save, close) >= 8);
        EditMode.close();
        tikTok.close();
        settle();
    }

    @Test public void thereIsRoomBetweenSaveCloseAndUndo() throws Exception {
        hasRoomBetweenTheButtons();
    }

    @Test public void soThereIsWithLargeText() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        hasRoomBetweenTheButtons();
    }

    /** Where there's no room for the picture either, which is between them otherwise. */
    @Test @Config(sdk = 35, qualifiers = "w360dp-h380dp-mdpi") public void soThereIsInASplitScreen() throws Exception {
        hasRoomBetweenTheButtons();
        RuntimeEnvironment.setFontScale(2);
        hasRoomBetweenTheButtons();
    }

    private AccessibilityManager startScreenReader() {
        AccessibilityManager reader = (AccessibilityManager) tikTok.activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        Shadows.shadowOf(reader).setEnabled(true);
        Shadows.shadowOf(reader).setTouchExplorationEnabled(true);
        return reader;
    }

    private interface Change {
        void make() throws Exception;
    }

    /** All that a screen reader is told after {@code change}, until long after it shows. */
    private static List<String> heardAfter(AccessibilityManager reader, Change change) throws Exception {
        int already = PinnedPreviewTest.heard(reader).size();
        change.make();
        EditModeTestScreen.idle(1000);
        settle();
        List<String> heard = new ArrayList<>();
        for (CharSequence each : PinnedPreviewTest.heard(reader)) heard.add(each.toString());
        return heard.subList(already, heard.size());
    }

    private static void check(String... labels) {
        android.app.AlertDialog list = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        for (String label : labels) {
            int at = 0;
            while (!label.contentEquals(String.valueOf(list.getListView().getItemAtPosition(at)))) at++;
            Shadows.shadowOf(list).clickOnItem(at);
        }
        list.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
    }

    @Test public void aScreenReaderHearsOnceWhatAChangeDid() throws Exception {
        Settings.HIDE_RAIL_SHARE.save(true);
        open(Section.VIDEO_ACTIONS);
        AccessibilityManager reader = startScreenReader();
        pick(Element.LIKE);
        assertEquals(List.of("Like, Comments. Hidden when you save"), heardAfter(reader, () -> {
            tap("Hide buttons in the right column");
            check("Like", "Comments");
        }));
        assertEquals("the boxes say so themselves", List.of(), heardAfter(reader, () -> {
            tap("Hide buttons in the right column");
            check("Like");
        }));
        assertEquals(List.of("Like. Hidden when you save", "Hide buttons in the right column: Share. Shows on the next video"),
                heardAfter(reader, () -> {
                    tap("Hide buttons in the right column");
                    check("Like", "Share");
                }));
        pick(Element.FAVORITES);
        assertEquals(List.of("Hide the Favorites button on the feed. Shows after a restart"),
                heardAfter(reader, () -> tap(Settings.HIDE_FEED_SAVE_BUTTON)));
        assertEquals("the switch says so itself", List.of(), heardAfter(reader, () -> tap(Settings.HIDE_FEED_SAVE_BUTTON)));
    }

    @Test public void itHearsTheSectionsNameWhenAllOfItGoes() throws Exception {
        open(Section.VIDEO_ACTIONS);
        AccessibilityManager reader = startScreenReader();
        SectionSheetTest.pick("Everything");
        tap("Right column");
        assertEquals(List.of("Video actions. Hidden when you save"), heardAfter(reader, () -> tap(Settings.HIDE_FEED_ACTION_BAR)));
    }

    private static void step(SeekBar slider) {
        assertTrue(slider.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null));
    }

    @Test public void itHearsASliderOnlyOnceItsSet() throws Exception {
        open(Section.VIDEO_ACTIONS);
        AccessibilityManager reader = startScreenReader();
        SectionSheetTest.pick("Everything");
        tap("Clear display");
        openEditor(Settings.FADE_CONTROLS_OPACITY.key);
        SeekBar fade = all(dialog(), SeekBar.class).get(0);
        assertEquals(List.of(), heardAfter(reader, () -> {
            for (int i = 0; i < 4; i++) {
                step(fade);
                EditModeTestScreen.idle(1000);
            }
        }));
        assertEquals(100, Settings.FADE_CONTROLS_OPACITY.savedValue().intValue());
        ShadowDialog.getLatestDialog().dismiss();

        tap("Right column");
        openEditor(Settings.TOUCH_TARGET_SCALE.key);
        SeekBar size = all(dialog(), SeekBar.class).get(0);
        assertEquals("a step picks one and closes the list", List.of("Feed button size. Shows on the next video"),
                heardAfter(reader, () -> step(size)));
        assertFalse(ShadowDialog.getLatestDialog().isShowing());
    }

    @Test public void itHearsOfOneChangeWhenThatTurnsAnotherSettingOff() throws Exception {
        Settings.FIT_VIDEO_TO_SCREEN.save(true);
        open(Section.VIDEO);
        AccessibilityManager reader = startScreenReader();
        rows().show(only(Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN));
        settle();
        String title = rows().findPreference(Settings.KEEP_MIDDLE_VIDEO_TO_SCREEN.key).getTitle().toString();
        assertEquals(List.of(title + ". Shows after a restart"), heardAfter(reader, () -> tap(title)));
        assertFalse(Settings.FIT_VIDEO_TO_SCREEN.savedValue());
    }

    private static List<SettingsPageRows.Row> only(Setting<?> setting) {
        for (SettingsPageRows.Row row : rows().all()) if (row.setting() == setting) return List.of(row);
        throw new AssertionError(setting.key);
    }

    /** When a change shows is only known half a second after it. */
    @Test public void itHearsOfAChangeThatsSoonFollowedByAnother() throws Exception {
        open(Section.VIDEO_INFO);
        AccessibilityManager reader = startScreenReader();
        pick(Element.CREATOR);
        assertEquals(List.of("Username. Hidden when you save", "Author text size. Shows on the next video"),
                heardAfter(reader, () -> {
                    SectionSheetTest.size(32);
                    tap(Settings.HIDE_FEED_AUTHOR);
                }));
    }

    @Test public void itHearsNothingMoreAboutWhatShowsAtOnceOrIsUndone() throws Exception {
        open(Section.VIDEO_INFO);
        AccessibilityManager reader = startScreenReader();
        pick(Element.CAPTION);
        assertEquals(List.of("Caption. Hidden when you save"), heardAfter(reader, () -> tap(Settings.HIDE_FEED_CAPTION)));
        assertEquals(List.of(), heardAfter(reader, () -> tap("Undo: Hide the caption")));
        SectionSheetTest.pick("Username");
        TextView name = cell.findViewById(tikTok.feedId("CAPTION_TITLE_ID"));
        assertEquals(List.of(), heardAfter(reader, () -> {
            SectionSheetTest.size(30);
            name.setTextSize(31);
        }));
        assertEquals(List.of("Author text size. Shows on the next video"), heardAfter(reader, () -> SectionSheetTest.size(32)));
    }

    private void assertNothingWrong() {
        assertEquals("", TextUtils.join("\n", wrong));
    }

    @Test public void everythingCanBeFoundReadAndUsed() throws Exception {
        for (boolean dark : new boolean[] {true, false}) {
            RuntimeEnvironment.setQualifiers(dark ? "+night" : "+notnight");
            everywhere((where, window) -> {
                if (sheet() != null) assertEquals(dark, Utils.isDarkModeEnabled());
                canBeUsed(where, window);
                isWhole(where, window);
                canBeRead((dark ? "dark, " : "light, ") + where, window);
                standsOut((dark ? "dark, " : "light, ") + where, window);
            });
        }
        assertNothingWrong();
    }

    @Test public void theFocusStandsOutOnAllOfIt() throws Exception {
        new Instrumentation().setInTouchMode(false);
        for (boolean dark : new boolean[] {true, false}) {
            RuntimeEnvironment.setQualifiers(dark ? "+night" : "+notnight");
            everywhere((where, window) -> showsTheFocus((dark ? "dark, " : "light, ") + where, window));
        }
        assertNothingWrong();
    }

    private void isWholeIn(String... languages) throws Exception {
        RuntimeEnvironment.setFontScale(2);
        for (String language : languages) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            everywhere((where, window) -> {
                canBeUsed(language + ", " + where, window);
                isWhole(language + ", " + where, window);
            });
        }
        assertNothingWrong();
    }

    @Test public void largeTextIsAllThere() throws Exception {
        isWholeIn("en", "de", "ru");
    }

    @Test @Config(sdk = 35, qualifiers = "ar-w360dp-h780dp-mdpi") public void soItIsFromRightToLeft() throws Exception {
        isWholeIn("ar");
    }

    @Test @Config(sdk = 35, qualifiers = "w780dp-h360dp-land-mdpi") public void soItIsOnAPhoneOnItsSide() throws Exception {
        isWholeIn("en", "de", "ru");
    }
}
