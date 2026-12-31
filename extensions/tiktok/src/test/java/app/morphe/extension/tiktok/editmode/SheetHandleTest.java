/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.answer;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.button;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.pick;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.question;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.restartFor;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tap;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tile;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.titles;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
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
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/** The handle that takes a sheet down to a strip, so the screen under it can be seen, and back up. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SheetHandleTest {
    private static final int STRIP = 56;

    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private FrameLayout cell;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        FakeLabels labels = new FakeLabels();
        labels.files.put(FakeLabels.ENGLISH, FakeLabels.pack("LIVE event"));
        TikTokLabels.source = labels;
        new Instrumentation().setInTouchMode(true);
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
        setAnimations(1);
        Settings.HIDE_FEED_CAPTION.resetToDefault();
        Settings.HIDE_CAPTION_HASHTAGS.resetToDefault();
        Settings.HIDE_FEED_SAVE_BUTTON.resetToDefault();
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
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
        EditModeTestScreen.idle(700);
    }

    private static SheetHandle handle() {
        return all(sheet(), SheetHandle.class).get(0);
    }

    private static PinnedPreview preview() {
        return all(sheet(), PinnedPreview.class).get(0);
    }

    private static ListView list() {
        return (ListView) rows().getView();
    }

    private static void press() {
        handle().performClick();
        EditModeTestScreen.idle(300);
    }

    private static TextView save() {
        TextView save = button(L10n.t(sheet().getContext(), "Save"));
        return save != null ? save : button(L10n.t(sheet().getContext(), "Save and restart"));
    }

    private static TextView close() {
        return button(L10n.t(sheet().getContext(), "Close"));
    }

    private static void assertDown() {
        assertFalse(list().isShown());
        assertTrue(preview().isShown());
        assertTrue(save().isShown() && close().isShown());
        assertEquals(0, sheet().getTranslationY(), 0);
        assertEquals(STRIP, sheet().getHeight() - sheet().getPaddingBottom());
    }

    private static void assertUp() {
        assertTrue(list().isShown() && sheet().title().isShown());
        assertEquals(0, sheet().getTranslationY(), 0);
    }

    private static void setAnimations(float scale) {
        ReflectionHelpers.callStaticMethod(ValueAnimator.class, "setDurationScale", ClassParameter.from(float.class, scale));
    }

    /** With the bars and the keyboard that a window has none of here. */
    private void fit(int top, int bottom, int keyboard) {
        View window = new View(tikTok.activity) {
            @Override public WindowInsets getRootWindowInsets() {
                return SectionSearchTest.insets(top, bottom, keyboard);
            }
        };
        window.layout(0, 0, window().getWidth(), window().getHeight());
        sheet().fit(window, new Rect(window().getWidth() - 100, 300, window().getWidth(), 600), keyboard);
        EditModeTestScreen.idle(50);
    }

    @Test public void aPressLeavesThePictureSaveAndCloseUnderTheSection() {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        list().setSelection(4);
        EditModeTestScreen.idle(700);
        Rect whole = at(sheet());
        int first = list().getFirstVisiblePosition(), offset = list().getChildAt(0).getTop();
        assertTrue("it covers what's edited", whole.contains(at(cell.findViewById(tikTok.feedId("CAPTION_IDS")))));

        press();
        assertDown();
        assertFalse(sheet().title().isShown());
        Rect strip = at(sheet()), picture = at(preview()), save = at(save()), close = at(close());
        assertEquals(780, strip.bottom);
        assertTrue(strip + "", at(cell.findViewById(tikTok.feedId("MUSIC_IDS"))).bottom <= strip.top);
        assertTrue(picture + " " + save + " " + close, strip.contains(picture) && strip.contains(save) && strip.contains(close)
                && picture.right <= save.left && save.right <= close.left);
        assertEquals("Caption. Hidden when you save", description(preview()));
        assertTrue(save().isEnabled());

        press();
        assertUp();
        assertEquals(whole, at(sheet()));
        assertEquals(PinnedPreview.HEIGHT_DP + 8, at(preview()).height());
        assertEquals(first, list().getFirstVisiblePosition());
        assertEquals(offset, list().getChildAt(0).getTop());
        list().setSelection(0);
        EditModeTestScreen.idle(50);
        assertTrue(tile("Caption").isSelected());
    }

    private static String description(View view) {
        for (View each : all(view, View.class)) if (each.getContentDescription() != null) return each.getContentDescription().toString();
        return null;
    }

    @Test public void aFingerPullsItDownAndBackUp() {
        open(Section.VIDEO_INFO);
        Rect title = at(sheet().title());
        int x = title.centerX(), y = title.centerY();
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        fingers.down(x, y);
        for (int step = 8; step <= 208; step += 8) fingers.move(x, y + step);
        float under = sheet().getTranslationY();
        assertTrue("it follows the finger from where the pull began: " + under, under > 180 && under <= 200);
        assertTrue("with its settings", list().isShown());
        fingers.up(x, y + 208);
        EditModeTestScreen.idle(300);
        assertDown();

        Rect strip = at(sheet());
        y = strip.top + 20;
        int height = sheet().getHeight();
        fingers.down(x, y);
        for (int step = 8; step <= 208; step += 8) {
            fingers.move(x, y - step);
            EditModeTestScreen.idle(16);
        }
        assertTrue(sheet().getHeight() > height);
        assertEquals("its top is where the finger has it", under, strip.top - (sheet().getTop() + sheet().getTranslationY()), 8);
        fingers.up(x, y - 208);
        EditModeTestScreen.idle(300);
        assertUp();
    }

    @Test public void afterAShortPullItGoesBack() {
        open(Section.VIDEO_INFO);
        Rect title = at(sheet().title());
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        for (int way : new int[] {1, -1}) {
            int y = way > 0 ? title.centerY() : at(sheet()).top + 20;
            fingers.down(100, y);
            for (int step = 8; step <= 40; step += 8) {
                fingers.move(100, y + way * step);
                EditModeTestScreen.idle(16);
            }
            fingers.up(100, y + way * 40);
            EditModeTestScreen.idle(300);
            if (way < 0) assertDown();
            else assertUp();
            if (way > 0) press();
        }
    }

    @Test public void aSwipeAcrossDoesntPull() {
        open(Section.VIDEO_INFO);
        Rect title = at(sheet().title());
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        fingers.down(title.left, title.top + 8);
        for (int step = 8; step <= 240; step += 8) {
            fingers.move(title.left + step, title.top + 8 + step / 3);
            assertEquals(0, sheet().getTranslationY(), 0);
        }
        // Off the handle by now, or it would be a press.
        fingers.up(title.left + 240, title.top + 88);
        EditModeTestScreen.idle(300);
        assertUp();
    }

    @Test public void aPullDoesNothingElseWhereItStarts() {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        EditModeTestScreen.idle(700);
        for (View start : new View[] {save(), close(), preview()}) {
            Rect from = at(start);
            EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
            fingers.down(from.centerX(), from.centerY());
            for (int step = 8; step <= 80; step += 8) fingers.move(from.centerX(), from.centerY() + step);
            fingers.up(from.centerX(), from.centerY() + 80);
            EditModeTestScreen.idle(300);
            assertDown();
            assertNull(question());
            assertEquals("the picture is of now again", "Caption. Hidden when you save", description(preview()));
            press();
        }
    }

    @Test public void theSettingsScrollUnderAFinger() {
        open(Section.VIDEO_INFO);
        pick("Everything");
        Rect settings = at(list());
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        for (int way : new int[] {-1, 1}) {
            // Both times it starts on a setting.
            int y = way < 0 ? settings.bottom - 10 : settings.top + 100;
            fingers.down(100, y);
            for (int step = 8; step <= 120; step += 8) {
                fingers.move(100, y + way * step);
                assertEquals(0, sheet().getTranslationY(), 0);
            }
            fingers.up(100, y + way * 120);
            EditModeTestScreen.idle(300);
            assertUp();
            if (way < 0) assertTrue(list().canScrollVertically(-1));
        }
        assertEquals("Save and Close stay where they are", at(sheet()).top + 8, at(close()).top);
    }

    /** With something to compare the picture keeps the finger to itself, and without it leaves it to the handle. */
    @Test public void aTapOnTheTitleOrOnTheStripsPictureDoesWhatTheHandleDoes() {
        open(Section.VIDEO_INFO);
        pick("Caption");
        for (boolean changed : new boolean[] {false, true}) {
            for (boolean edge : new boolean[] {false, true}) {
                Rect title = at(sheet().title());
                new EditModeTestScreen.Fingers().tap(title.left + 10, title.bottom - 2);
                EditModeTestScreen.idle(300);
                assertDown();
                Rect picture = at(preview());
                assertTrue(picture + "", picture.width() >= 48 && picture.height() >= 48);
                new EditModeTestScreen.Fingers().tap(picture.centerX(), edge ? picture.bottom - 2 : picture.centerY());
                EditModeTestScreen.idle(300);
                assertUp();
            }
            if (changed) continue;
            tap(Settings.HIDE_FEED_CAPTION);
            EditModeTestScreen.idle(700);
        }
    }

    @Test public void holdingTheStripsPictureShowsItFromBeforeTheChanges() {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        press();
        assertNull("no room for the button", shown("Compare"));
        Rect picture = at(preview());
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        fingers.down(picture.centerX(), picture.centerY());
        assertEquals("Before: Caption", description(preview()));
        EditModeTestScreen.idle(800);
        fingers.up(picture.centerX(), picture.centerY());
        EditModeTestScreen.idle(300);
        assertEquals("Caption. Hidden when you save", description(preview()));
        assertDown();
        press();
        assertNotNull(shown("Compare"));
    }

    private static TextView shown(String label) {
        TextView button = button(label);
        return button != null && button.isShown() ? button : null;
    }

    @Test public void itsAButtonThatSaysWhetherTheSettingsAreThere() {
        open(Section.VIDEO_INFO);
        for (boolean open : new boolean[] {true, false}) {
            AccessibilityNodeInfo node = handle().createAccessibilityNodeInfo();
            String state = open ? "Expanded" : "Collapsed";
            boolean apart = Build.VERSION.SDK_INT >= 30;
            assertEquals(apart ? "Settings" : "Settings. " + state, node.getContentDescription().toString());
            if (apart) assertEquals(state, node.getStateDescription().toString());
            assertEquals("android.widget.Button", node.getClassName().toString());
            assertTrue(node.isClickable() && node.isFocusable());
            assertTrue(handle().getWidth() >= 48 && handle().getHeight() >= 48);
            assertFalse(handle().performAccessibilityAction(open ? AccessibilityNodeInfo.ACTION_EXPAND
                    : AccessibilityNodeInfo.ACTION_COLLAPSE, null));
            assertTrue(handle().performAccessibilityAction(open ? AccessibilityNodeInfo.ACTION_COLLAPSE
                    : AccessibilityNodeInfo.ACTION_EXPAND, null));
            EditModeTestScreen.idle(300);
            if (open) assertDown();
            else assertUp();
        }
    }

    /** An arrow that points down is higher at its ends than in its middle. */
    @Test @Config(sdk = 35) public void itsArrowPointsWhereAPressTakesTheSheet() {
        open(Section.VIDEO_INFO);
        for (boolean open : new boolean[] {true, false}) {
            Bitmap drawn = Bitmap.createBitmap(handle().getWidth(), handle().getHeight(), Bitmap.Config.ARGB_8888);
            handle().draw(new Canvas(drawn));
            int middle = drawn.getWidth() / 2, ends = top(drawn, middle - 14), tip = top(drawn, middle);
            assertTrue(ends + " " + tip, open ? ends < tip : ends > tip);
            press();
        }
    }

    private static int top(Bitmap drawn, int x) {
        for (int y = 0; y < drawn.getHeight(); y++) if (Color.alpha(drawn.getPixel(x, y)) > 128) return y;
        throw new AssertionError("nothing at " + x);
    }

    @Test public void aKeyboardPressesItAndStaysOnIt() {
        new Instrumentation().setInTouchMode(false);
        open(Section.VIDEO_INFO);
        for (int i = 0; i < 6 && !handle().isFocused(); i++) EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_UP);
        assertSame(handle(), window().findFocus());
        for (boolean down : new boolean[] {true, false}) {
            EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
            EditModeTestScreen.idle(300);
            if (down) assertDown();
            else assertUp();
            assertSame(handle(), window().findFocus());
        }
        EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
        EditModeTestScreen.idle(300);
        EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_DOWN);
        // Android 6 also goes to a button that's off.
        assertSame(Build.VERSION.SDK_INT < 28 ? save() : close(), window().findFocus());
        EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_UP);
        assertSame(handle(), window().findFocus());
        if (Build.VERSION.SDK_INT >= 26) EditModeTestScreen.assertShowsFocus(handle());
    }

    @Test public void withAnimationsOffItIsThereAtOnce() {
        open(Section.VIDEO_INFO);
        setAnimations(0);
        for (boolean down : new boolean[] {true, false}) {
            handle().performClick();
            EditModeTestScreen.idle(17);
            if (down) assertDown();
            else assertUp();
        }
    }

    @Test public void theStripIsClearOfTheNavigationBarAndTheKeyboard() {
        open(Section.VIDEO_INFO);
        fit(24, 48, 0);
        press();
        assertDown();
        assertEquals(new Rect(0, 780 - 48 - STRIP, 360, 780), at(sheet()));
        assertEquals(780 - 48, at(preview()).bottom);
        fit(24, 48, 300);
        assertDown();
        assertEquals("on the keyboard", new Rect(0, 780 - 300 - STRIP, 360, 780 - 300), at(sheet()));
    }

    /** On a tall phone whose tabs are at the bottom, as in the screenshots edit mode was judged by. */
    @Test @Config(sdk = 35, qualifiers = "w411dp-h944dp-mdpi") public void theStripIsUnderTheVideosInfoAndItsButtons() {
        for (boolean left : new boolean[] {false, true}) {
            tikTok.close();
            tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
            cell = tikTok.feed(411, 944);
            if (left) tikTok.moveActionsToTheLeft(cell);
            openOver(Section.VIDEO_INFO);
            press();
            assertDown();
            for (String lowest : new String[] {"MUSIC_IDS", "MUSIC_BUTTON_IDS"}) {
                Rect seen = at(cell.findViewById(tikTok.feedId(lowest)));
                assertTrue(lowest + " " + seen + " over " + at(sheet()), seen.bottom <= at(sheet()).top);
            }
            EditMode.close();
            EditModeTestScreen.idle(300);
        }
    }

    /** Or it would jump once it's there, and at the start of the way back. */
    @Test public void itSinksToJustWhereTheStripIs() {
        sinksToTheStrip(false);
    }

    @Test @Config(sdk = 35) public void soItDoesWhereTheButtonsAreUnderThePicture() {
        Settings.HUSHFEED_LANGUAGE.save("de");
        RuntimeEnvironment.setFontScale(2);
        sinksToTheStrip(true);
    }

    private void sinksToTheStrip(boolean twoRows) {
        for (int keyboard : new int[] {0, 300}) {
            open(Section.VIDEO_INFO);
            fit(24, 48, keyboard);
            float whole = at(sheet()).top;
            Rect title = at(sheet().title());
            EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
            fingers.down(100, title.centerY());
            for (int step = 20; step <= 700; step += 20) fingers.move(100, title.centerY() + step);
            float sunk = sheet().getTop() + sheet().getTranslationY();
            assertTrue(list().isShown());
            fingers.up(100, title.centerY() + 700);
            EditModeTestScreen.idle(300);
            assertFalse(list().isShown());
            assertEquals(twoRows, at(save()).top >= at(preview()).bottom);
            assertEquals(sheet().getTop(), sunk, 0);
            assertTrue(sunk + " from " + whole, sunk > whole);

            int y = at(sheet()).top + 20;
            fingers.down(100, y);
            for (int step = 4; step <= 24; step += 4) fingers.move(100, y - step);
            EditModeTestScreen.idle(16);
            assertTrue(list().isShown());
            assertEquals(sunk, sheet().getTop() + sheet().getTranslationY(), 24);
            fingers.up(100, y - 24);
            EditMode.close();
            EditModeTestScreen.idle(300);
        }
    }

    @Test public void theKeyboardGoesWithTheSettings() {
        open(Section.VIDEO_INFO);
        InputMethodManager typing = (InputMethodManager) tikTok.activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        View box = sheet().findViewWithTag("settings_search_input");
        assertTrue(box.requestFocus());
        typing.showSoftInput(box, 0);
        assertTrue(Shadows.shadowOf(typing).isSoftInputVisible());
        press();
        assertDown();
        assertFalse(Shadows.shadowOf(typing).isSoftInputVisible());
    }

    @Test @Config(sdk = 35, qualifiers = "w900dp-h700dp-mdpi") public void besideTheScreenTheStripIsAtTheBottomOfItsSide() {
        open(Section.VIDEO_ACTIONS);
        fit(24, 48, 0);
        Rect panel = at(sheet());
        assertEquals(new Rect(0, 0, 400, 700), panel);
        press();
        assertDown();
        assertEquals(new Rect(0, 700 - 48 - STRIP, 400, 700), at(sheet()));
        press();
        assertUp();
        assertEquals(panel, at(sheet()));
    }

    @Test public void aReportHasNoHandleAndNoLineAboutARestart() throws Exception {
        cell = tikTok.feed(360, 780);
        tikTok.tag(cell, "LIVE event", 230, 520);
        openOver(Section.VIDEO_ACTIONS);
        settle();
        pick("Favorites");
        tap(Settings.HIDE_FEED_SAVE_BUTTON);
        assertTrue(handle().isShown());
        assertNotNull(restartFor());

        pick("LIVE event");
        assertFalse(handle().isShown() || preview().isShown());
        assertNull(restartFor());
        Rect report = at(all(sheet(), ReportPage.class).get(0));
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        fingers.tap(report.left + 10, report.top + 10);
        assertUpWithReport();
        fingers.down(report.left + 10, report.top + 10);
        for (int step = 8; step <= 80; step += 8) fingers.move(report.left + 10, report.top + 10 + step);
        assertUpWithReport();
        fingers.up(report.left + 10, report.top + 90);
        EditModeTestScreen.idle(300);
        assertUpWithReport();
        button("Back").performClick();
        EditModeTestScreen.idle(300);
        assertTrue(handle().isShown() && preview().isShown());
        assertNotNull(restartFor());

        press();
        assertDown();
        assertNull("the strip is one row", restartFor());
        press();
        assertNotNull(restartFor());
    }

    private static void assertUpWithReport() {
        assertEquals(0, sheet().getTranslationY(), 0);
        assertTrue(all(sheet(), ReportPage.class).get(0).isShown());
    }

    @Test public void backInTheStripAsksAboutChangesLikeClose() throws Exception {
        open(Section.VIDEO_INFO);
        pick("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        press();
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");
        assertDown();
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        answer(AlertDialog.BUTTON_NEGATIVE, "Discard");
        assertNull(sheet());
        assertTrue(EditMode.isOpen());
    }

    @Test public void backInTheStripLeavesASearchNobodySees() {
        open(Section.VIDEO_INFO);
        ((EditText) sheet().findViewWithTag("settings_search_input")).setText("caption");
        EditModeTestScreen.idle(50);
        press();
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(300);
        assertNull(sheet());
        assertTrue(EditMode.isOpen());
    }

    /** In one row, or with the buttons under the picture when their words are too long for that. */
    private void fitsIntoTheStrip() throws Exception {
        for (String language : L10n.PICK_VALUES) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            for (boolean restarts : new boolean[] {false, true}) {
                open(Section.VIDEO_ACTIONS);
                pick(SettingMatch.title(tikTok.activity, SettingMatch.Element.FAVORITES));
                if (restarts) tap(Settings.HIDE_FEED_SAVE_BUTTON);
                press();
                Rect strip = at(sheet()), picture = at(preview());
                String where = language + " " + picture + " in " + strip;
                assertTrue(where, picture.width() >= 96 && picture.height() == 48 && strip.contains(picture));
                assertTrue(where, picture.width() > 300 || strip.height() == STRIP);
                for (TextView button : new TextView[] {save(), close()}) {
                    where = language + " " + button.getText() + " " + at(button) + " in " + strip;
                    assertTrue(where, strip.contains(at(button)) && !Rect.intersects(at(button), picture));
                    assertTrue(where, button.getHeight() >= 48 && at(button).height() == button.getHeight());
                    assertTrue(where, button.getLayout().getHeight() <= button.getHeight());
                    for (int line = 0; line < button.getLineCount(); line++) {
                        assertEquals(where, 0, button.getLayout().getEllipsisCount(line));
                        assertTrue(where, button.getLayout().getLineMax(line) <= button.getWidth() - button.getPaddingLeft() - button.getPaddingRight() + 1);
                    }
                }
                EditMode.close();
                settle();
            }
        }
    }

    @Test @Config(sdk = 35) public void everyLanguageFitsIntoTheStrip() throws Exception {
        fitsIntoTheStrip();
    }

    @Test @Config(sdk = 35) public void soDoesLargeText() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        fitsIntoTheStrip();
    }

    @Test @Config(sdk = 35, qualifiers = "ar-w360dp-h780dp-mdpi") public void fromRightToLeftItIsTheOtherWayAround() {
        open(Section.VIDEO_INFO);
        press();
        assertDown();
        Rect picture = at(preview()), save = at(save()), close = at(close());
        assertTrue(picture + " " + save + " " + close, close.right <= save.left && save.right <= picture.left);
    }
}
