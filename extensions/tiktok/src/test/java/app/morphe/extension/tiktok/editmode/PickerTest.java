/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.marks;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.report;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tile;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.titles;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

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
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.ImageView;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditModeTestScreen.Fingers;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.settings.Settings;

import com.ss.android.ugc.aweme.feed.TagTap;
import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Pointing at something on the screen: what a tap offers, where a choice leads, and the way back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class PickerTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private FrameLayout cell, tako, recap;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        FakeLabels labels = new FakeLabels();
        labels.files.put(FakeLabels.ENGLISH, FakeLabels.pack("Recap"));
        TikTokLabels.source = labels;
        new Instrumentation().setInTouchMode(true);
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
        Settings.HIDE_FEED_SAVE_BUTTON.resetToDefault();
    }

    /** As on the two screenshots: Tako over the video's buttons, Auto scroll under the search, and a sticker. */
    private void feed(boolean actionsOnTheLeft) {
        cell = tikTok.feed(360, 780);
        if (actionsOnTheLeft) tikTok.moveActionsToTheLeft(cell);
        tako = tikTok.tako(cell, actionsOnTheLeft ? 25 : 305, 288);
        tikTok.autoScroll(316, 86);
        recap = tikTok.tag(cell, "Recap", 6, 150);
    }

    static void openPicker(FakeTikTok tikTok) throws Exception {
        open(tikTok);
        all(window(), EditModeBar.class).get(0).finger.performClick();
        settle();
    }

    private static void open(FakeTikTok tikTok) throws Exception {
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        settle();
    }

    static Picker picker() {
        return EditModeWindow.shown().picker;
    }

    static void tap(int x, int y) throws Exception {
        new Fingers().tap(x, y);
        settle();
    }

    private static void tap(View view) throws Exception {
        tap(at(view).centerX(), at(view).centerY());
    }

    /** The names in the list, in order. */
    static List<String> offered() {
        List<String> names = new ArrayList<>();
        if (picker().list == null) return names;
        for (Pick pick : picker().list.picks) names.add(pick.title(picker().list.getContext()));
        return names;
    }

    /** One tap for the one that's picked, and two for another. */
    static void choose(Pick pick) {
        PickList list = picker().list;
        View row = list.row(pick);
        if (list.picked() != pick) row.performClick();
        EditModeTestScreen.idle(50);
        assertEquals(pick, list.picked());
        row.performClick();
        EditModeTestScreen.idle(50);
    }

    private static void choose(String name) {
        choose(picker().list.picks.get(offered().indexOf(name)));
    }

    private static void back() throws Exception {
        EditModeWindow.shown().getDialog().onBackPressed();
        settle();
    }

    private static boolean showsOutlines() {
        return outline(Section.VIDEO).isShown() && all(window(), EditModeBar.class).get(0).isShown();
    }

    private void offersWhatsUnderTheFinger(boolean actionsOnTheLeft) throws Exception {
        feed(actionsOnTheLeft);
        openPicker(tikTok);
        int side = actionsOnTheLeft ? -280 : 0;
        tap(tako);
        assertEquals(List.of("Tako", "Video", "Video actions"), offered());
        tap(334, 104);
        assertEquals(List.of("Auto scroll", "Video", "Top bar"), offered());
        tap(recap);
        assertEquals(List.of("Recap", "Video"), offered());
        tap(322 + side, 420);
        assertEquals(List.of("Like", "Video", "Video actions"), offered());
        tap(322 + side, 452);
        assertEquals(List.of("Counts under the buttons", "Like", "Video", "Video actions"), offered());
        tap(actionsOnTheLeft ? 180 : 100, 650);
        assertEquals(List.of("Caption", "Video", "Video info"), offered());
    }

    @Test public void aTapOffersWhatsUnderTheFingerFromTheTopDown() throws Exception {
        offersWhatsUnderTheFinger(false);
    }

    @Test public void soItDoesWithTheActionsOnTheLeft() throws Exception {
        offersWhatsUnderTheFinger(true);
    }

    @Test public void aTapJustOffASmallButtonIsStillAboutIt() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(300, 306);
        assertEquals(List.of("Tako", "Video", "Video actions"), offered());
        tap(290, 306);
        assertEquals("further off than a finger is wide", List.of("Video", "Video actions"), offered());
    }

    @Test public void whatLiesBehindIsOfferedToo() throws Exception {
        feed(false);
        FrameLayout behind = tikTok.tag(cell, "Playlist", 230, 292);
        cell.removeView(behind);
        cell.addView(behind, 1);
        openPicker(tikTok);
        tap(tako);
        assertEquals("Tako", offered().get(0));
        assertSame(behind, picker().list.picks.get(1).element.view);
        assertEquals("Video", offered().get(2));
    }

    @Test public void whatLiesOverTheVideoHasItsSettings() throws Exception {
        feed(false);
        tikTok.captions(cell, "Hello", 440);
        View bar = tikTok.progressBar(714), full = tikTok.fullScreen(cell, 125, 500), block = tikTok.blockButton(Settings.BLOCK_AUTHOR_BUTTON);
        openPicker(tikTok);
        tap(160, 456);
        assertEquals(List.of("Captions", "Video"), offered());
        tap(full);
        assertEquals(List.of("Full screen", "Video"), offered());
        tap(bar);
        assertEquals("Progress bar", offered().get(0));
        tap(block);
        assertEquals("Buttons on videos", offered().get(0));
        choose("Buttons on videos");
        settle();
        assertTrue(tile("Buttons on videos").isSelected());
        assertTrue(titles().toString(), titles().contains("Show the block button on videos"));
    }

    @Test public void theFirstOneIsPickedMarkedAndATapFromOpening() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(tako);
        PickList list = picker().list;
        assertTrue(list.row(list.picks.get(0)).isSelected());
        assertEquals(1, marks().picked.size());
        assertTrue(marks().picked.get(0).contains(at(tako)));
        assertFalse("the outlines would hide which it is", outline(Section.VIDEO).isShown());

        list.row(list.picks.get(1)).performClick();
        settle();
        assertNull("picked first", sheet());
        assertTrue(list.row(list.picks.get(1)).isSelected());
        assertFalse(list.row(list.picks.get(0)).isSelected());
        assertTrue(marks().picked.get(0).width() > 200);

        list.row(list.picks.get(0)).performClick();
        list.row(list.picks.get(0)).performClick();
        settle();
        assertNull(picker().list);
        assertTrue(tile("Tako").isSelected());
        assertTrue(titles().toString(), titles().contains("Hide the Tako bubble"));
    }

    @Test public void eachRowShowsItNamesItAndSaysWhatOpens() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(recap);
        PickList list = picker().list;
        View row = list.row(list.picks.get(0));
        assertEquals("Recap. No setting yet, opens a report", String.valueOf(row.getContentDescription()));
        assertTrue(row.getHeight() >= 48);
        for (Pick pick : list.picks) {
            ImageView picture = all(list.row(pick), ImageView.class).get(0);
            assertNotNull(pick.title(tikTok.activity), picture.getDrawable());
        }
        assertTrue(String.valueOf(list.row(list.picks.get(1)).getContentDescription()).matches("Video\\. \\d+ settings"));
        tap(tako);
        list = picker().list;
        assertTrue(String.valueOf(list.row(list.picks.get(0)).getContentDescription()).matches("Tako\\. \\d settings?, Video actions"));
    }

    @Test public void somethingWithoutASettingOpensItsReport() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(recap);
        choose("Recap");
        assertNotNull(report());
        assertTrue(report().getText().toString().contains("\"Recap\""));
        back();
        assertNull("the report was all there was to it", sheet());
        assertTrue(picker().control.isShown());
    }

    @Test public void whereTheresOneThingItOpensRightAway() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(120, 400);
        assertNull(picker().list);
        assertNotNull(sheet());
        assertTrue(rows().getView().isShown());
        back();
        assertTrue(picker().control.isShown());
    }

    @Test public void aTapBetweenTheOutlinesDoesTheSame() throws Exception {
        feed(false);
        FrameLayout loose = tikTok.tag(cell, "Playlist", 236, 210);
        open(tikTok);
        Rect at = at(loose);
        for (Section section : Section.values()) {
            View outline = outline(section);
            if (outline != null && outline.isShown()) assertFalse(section.name(), at(outline).contains(at.centerX(), at.centerY()));
        }
        tap(loose);
        assertSame(loose, picker().list.picks.get(0).element.view);
        assertFalse(showsOutlines());
        EditModeWindowTest.withText(picker().list, "Close").performClick();
        settle();
        assertTrue("back to where it was", showsOutlines());
        assertFalse(picker().control.isShown());
    }

    @Test public void theListKeepsOffTheFinger() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(tako);
        assertTrue(at(picker().list).top > 390);
        back();
        tap(100, 650);
        assertTrue("on the screen above it now", at(picker().list).bottom < 390);
        assertTrue("under the status bar", at(picker().list).top <= 0);
    }

    @Test public void tikTokGetsNoneOfIt() throws Exception {
        feed(false);
        TagTap listener = new TagTap();
        for (View view : new View[] {tako, recap, cell}) view.setOnClickListener(listener);
        openPicker(tikTok);
        int flags = EditModeWindow.shown().getDialog().getWindow().getAttributes().flags;
        assertEquals("a touch would go through", 0, flags & (WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH));
        for (View view : new View[] {tako, recap}) {
            tap(view);
            choose(picker().list.picks.get(0));
            settle();
            back();
        }
        tap(120, 400);
        assertEquals(0, listener.taps);
    }

    @Test public void theControlMovesWithTheFingerAndADragPicksNothing() throws Exception {
        feed(false);
        openPicker(tikTok);
        View control = picker().control;
        Rect before = at(control);
        assertTrue(before.toString(), before.width() >= 96 && before.height() >= 48);
        assertTrue("low on a side", before.top > 390 && (before.left <= 8 || before.right >= 352));
        for (ScreenElement element : EditModeWindow.shown().found.elements.all) {
            assertFalse(element.title(tikTok.activity), Rect.intersects(before, element.at));
        }

        // Over Tako, from its button for the list.
        Rect finger = at(picker().control.finger), target = at(tako);
        drag(finger.centerX(), finger.centerY(), target.centerX() - before.width() / 2, target.centerY());
        assertNull("it would have opened the list", picker().list);
        assertTrue(at(control) + " over " + target, Rect.intersects(at(control), target));
        tap(target.centerX() - 60, target.centerY());
        assertNotNull("a tap on it is its own", picker().list);
        assertTrue(offered().toString(), offered().size() > 10);
        back();

        finger = at(picker().control.finger);
        drag(finger.centerX(), finger.centerY(), finger.centerX() - 150, finger.centerY() + 100);
        assertFalse(Rect.intersects(at(control), target));
        tap(tako);
        assertEquals("Tako", offered().get(0));
        back();
        assertFalse("where it was left", Rect.intersects(at(control), target));
    }

    /** In steps as small as a finger's, so what it started on never loses it. */
    private static void drag(int fromX, int fromY, int toX, int toY) {
        Fingers fingers = new Fingers();
        fingers.down(fromX, fromY);
        float steps = Math.max(Math.abs(toX - fromX), Math.abs(toY - fromY)) / 8 + 1;
        for (int i = 1; i <= steps; i++) {
            fingers.move(fromX + (toX - fromX) * i / steps, fromY + (toY - fromY) * i / steps);
        }
        fingers.up(toX, toY);
        EditModeTestScreen.idle(50);
    }

    @Test public void aSwipeOrASecondFingerOnTheScreenPicksNothing() throws Exception {
        feed(false);
        openPicker(tikTok);
        Rect at = at(tako);
        drag(at.centerX(), at.centerY(), at.centerX() - 100, at.centerY());
        assertNull(picker().list);
        Fingers fingers = new Fingers();
        fingers.down(at.centerX(), at.centerY());
        fingers.join(at.centerX(), at.centerY(), 100, 400);
        fingers.lift(1, at.centerX(), at.centerY(), 100, 400);
        fingers.up(at.centerX(), at.centerY());
        settle();
        assertNull(picker().list);
        assertNull(sheet());
    }

    @Test public void theControlStaysOnTheScreen() throws Exception {
        feed(false);
        openPicker(tikTok);
        PickerControl control = picker().control;
        Rect finger = at(control.finger), area = EditModeWindow.shown().found.area;
        for (int[] corner : new int[][] {{-500, -500}, {2000, -500}, {2000, 2000}, {-500, 2000}}) {
            finger = at(control.finger);
            drag(finger.centerX(), finger.centerY(), corner[0], corner[1]);
            assertTrue(at(control) + " in " + area, area.contains(at(control)));
            assertEquals("whole", control.getWidth(), at(control).width());
        }
        assertEquals("at the corner it was dragged to", area.bottom, at(control).bottom);

        // What a turned phone leaves between its bars and its cutout.
        for (Rect turned : new Rect[] {new Rect(40, 24, 740, 336), new Rect(0, 60, 360, 732)}) {
            control.place(turned, List.of());
            Rect at = new Rect(0, 0, control.getWidth(), control.getHeight());
            at.offset((int) control.getTranslationX(), (int) control.getTranslationY());
            assertTrue(at + " in " + turned, turned.contains(at));
            assertEquals("still at that corner", turned.bottom, at.bottom);
            assertEquals(turned.left, at.left);
        }
    }

    @Test public void aScreenThatTurnsTakesTheListAway() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(tako);
        assertNotNull(picker().list);
        View screen = window();
        screen.layout(0, 0, screen.getHeight(), screen.getWidth());
        EditModeTestScreen.idle(50);
        assertNull("what it's about is somewhere else now", picker().list);
        assertTrue(picker().isUp());
    }

    @Test public void backGoesFromTheSheetToThePickerToTheOutlinesAndOut() throws Exception {
        feed(false);
        openPicker(tikTok);
        assertFalse(showsOutlines());
        assertTrue(picker().control.isShown());
        tap(tako);
        choose("Tako");
        assertNotNull(sheet());
        assertFalse(picker().control.isShown());
        back();
        assertNull(sheet());
        assertTrue(picker().control.isShown());
        tap(tako);
        back();
        assertNull(picker().list);
        assertTrue(picker().control.isShown());
        back();
        assertTrue(showsOutlines());
        assertFalse(picker().control.isShown());
        back();
        assertFalse(EditMode.isOpen());
    }

    @Test public void theControlHasAWayBackToTheOutlines() throws Exception {
        feed(false);
        openPicker(tikTok);
        List<ImageView> buttons = all(picker().control, ImageView.class);
        assertEquals("Pick something on the screen", String.valueOf(buttons.get(0).getContentDescription()));
        assertTrue("on", buttons.get(0).isSelected());
        assertEquals("Back to the outlines", String.valueOf(buttons.get(1).getContentDescription()));
        for (View button : buttons) assertTrue(button.getWidth() >= 48 && button.getHeight() >= 48);
        tap(buttons.get(1));
        assertTrue(showsOutlines());
        assertNull(sheet());
    }

    @Test public void unsavedChangesAreAskedAboutAsBefore() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(322, 548);
        choose("Favorites");
        SectionSheetTest.tap(Settings.HIDE_FEED_SAVE_BUTTON);
        back();
        assertNotNull(SectionSheetTest.question());
        assertNotNull(sheet());
        SectionSheetTest.question().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        settle();
        assertNull(sheet());
        assertTrue(picker().control.isShown());
        assertFalse(Settings.HIDE_FEED_SAVE_BUTTON.savedValue());
    }

    @Test public void holdingTheFingerSaysWhatItDoes() throws Exception {
        feed(false);
        open(tikTok);
        View finger = all(window(), EditModeBar.class).get(0).finger;
        assertEquals("Pick something on the screen", String.valueOf(finger.getContentDescription()));
        assertTrue(finger.getWidth() >= 48 && finger.getHeight() >= 48);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertEquals("Pick something on the screen", String.valueOf(finger.getTooltipText()));
        } else {
            finger.performLongClick();
            assertEquals("Pick something on the screen", ShadowToast.getTextOfLatestToast());
        }
    }

    /** In reading order, with what the tiles of all the sections have between them. */
    private void getsEverythingAsAList() {
        List<String> all = offered();
        assertTrue(all.toString(), all.containsAll(List.of("Feed tabs", "LIVE button", "Auto scroll", "Recap", "Tako", "Like", "Caption")));
        assertTrue(all.toString(), all.indexOf("Auto scroll") < all.indexOf("Recap") && all.indexOf("Recap") < all.indexOf("Tako")
                && all.indexOf("Tako") < all.indexOf("Like") && all.indexOf("Like") < all.indexOf("Caption"));
        assertEquals("each once", all.size(), new HashSet<>(all).size());
    }

    @Test public void aKeyboardGetsEverythingOnTheScreenAsAList() throws Exception {
        new Instrumentation().setInTouchMode(false);
        feed(false);
        openPicker(tikTok);
        getsEverythingAsAList();
        PickList list = picker().list;
        assertSame(list.row(list.picks.get(0)), window().findFocus());
        EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertSame(list.picks.get(1), list.picked());
        assertFalse(marks().picked.isEmpty());
        EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
        settle();
        assertNotNull(sheet());

        EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE);
        settle();
        assertNull(sheet());
        assertSame(picker().control.finger, window().findFocus());
        EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
        settle();
        assertNotNull(picker().list);
        EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE);
        EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE);
        settle();
        assertTrue(showsOutlines());
        assertSame(all(window(), EditModeBar.class).get(0).finger, window().findFocus());
    }

    @Test @Config(sdk = 35) public void aScreenReaderGetsItTooAndOpensOneWithASingleTap() throws Exception {
        AccessibilityManager reader = (AccessibilityManager) tikTok.activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        Shadows.shadowOf(reader).setEnabled(true);
        Shadows.shadowOf(reader).setTouchExplorationEnabled(true);
        feed(false);
        openPicker(tikTok);
        EditModeTestScreen.idle(500);
        getsEverythingAsAList();
        PickList list = picker().list;
        assertTrue(list.title().isAccessibilityFocused());
        list.row(list.picks.get(offered().indexOf("Tako"))).performClick();
        settle();
        assertTrue(tile("Tako").isSelected());
    }

    @Test public void thingsThatLookTheSameAreOneEntryWithAllTheirPlaces() throws Exception {
        tikTok.feed(360, 780);
        tikTok.comments(0, 230, 360, 550, 3).setBackgroundColor(Color.WHITE);
        openPicker(tikTok);
        all(window(), PickerControl.class).get(0).finger.performClick();
        settle();
        List<String> all = offered();
        assertEquals(all.toString(), all.size(), new HashSet<>(all).size());
        int like = all.indexOf(SettingMatch.title(tikTok.activity, Element.COMMENT_LIKE));
        assertTrue(all.toString(), like >= 0);
        assertEquals(3, picker().list.picks.get(like).places().size());
    }

    @Test public void theListsOwnButtonsOpenThePickedOneAndCloseIt() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(tako);
        EditModeWindowTest.withText(picker().list, "Close").performClick();
        settle();
        assertNull(picker().list);
        assertNull(sheet());
        tap(tako);
        EditModeWindowTest.withText(picker().list, "Open").performClick();
        settle();
        assertTrue(tile("Tako").isSelected());
    }

    @Test public void aTapBesideARowIsntOneOnWhatsUnderTheList() throws Exception {
        feed(false);
        openPicker(tikTok);
        tap(tako);
        PickList list = picker().list;
        Rect at = at(list);
        tap(at.left + 4, at.top + 4);
        assertSame(list, picker().list);
        tap(recap);
        assertEquals("on the screen beside it, it's a new one", "Recap", offered().get(0));
    }

    @Test public void aQuickTapElsewhereCountsUnlessTheListMovedAwayUnderIt() throws Exception {
        feed(false);
        openPicker(tikTok);
        new Fingers().tap(at(tako).centerX(), at(tako).centerY());
        Utils.awaitBackgroundTasksForTests();
        EditModeTestScreen.idle(50);
        assertEquals("Tako", offered().get(0));
        tap(recap);
        assertEquals("Recap", offered().get(0));
        back();

        picker().control.finger.performClick();
        settle();
        PickList list = picker().list;
        View row = list.row(list.picks.get(offered().indexOf("Like")));
        Rect before = at(list);
        row.performClick();
        EditModeTestScreen.idle(50);
        assertTrue(before + " " + at(list), at(list).bottom <= before.top);
        new Fingers().tap(before.centerX(), before.centerY());
        settle();
        assertSame("the second of two taps on the row", list, picker().list);
        tap(before.centerX(), before.centerY());
        assertTrue(offered().toString(), offered().size() < 6);
    }

    /** What a finger's glyph paints of its button, off and on. */
    @Test @Config(sdk = 35) public void theFingerIsDrawnAndStandsOutWhileItsOn() throws Exception {
        feed(false);
        open(tikTok);
        View off = all(window(), EditModeBar.class).get(0).finger;
        int[] offColors = colors(off);
        off.performClick();
        settle();
        int[] onColors = colors(picker().control.finger);
        assertTrue(offColors[0] + " light", offColors[0] > 40 && offColors[0] < 1000);
        assertTrue(onColors[0] + " light when on", onColors[0] > 1000);
        assertTrue(onColors[1] + " dark on it", onColors[1] > 40);
    }

    /** How many pixels are light, and how many are dark, when only {@code view} is drawn. */
    private static int[] colors(View view) {
        Bitmap picture = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(picture));
        int[] counts = new int[2];
        for (int x = 0; x < picture.getWidth(); x++) {
            for (int y = 0; y < picture.getHeight(); y++) {
                int color = picture.getPixel(x, y);
                if (Color.alpha(color) < 200) continue;
                if (Color.luminance(color) > 0.7) counts[0]++;
                if (Color.luminance(color) < 0.1) counts[1]++;
            }
        }
        return counts;
    }
}
