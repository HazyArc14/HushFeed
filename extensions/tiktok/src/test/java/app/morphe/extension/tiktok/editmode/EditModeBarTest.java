/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.text.Layout;
import android.util.Size;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.settings.Settings;

import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.List;

/** The bar and the section names over TikTok's screen, at the size their words really take. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h944dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EditModeBarTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
    }

    @After public void tearDown() {
        if (tikTok != null) tikTok.close();
        EditModeTestScreen.reset();
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
    }

    private FrameLayout feed(int width, int height) {
        if (tikTok != null) tikTok.close();
        if (EditMode.isOpen()) EditModeWindow.shown().close();
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        return tikTok.feed(width, height);
    }

    private void open() {
        open(false);
    }

    /** With its hint under the buttons the first time. */
    private void open(boolean first) {
        EditModeTestScreen.idle(50);
        Setting.preferences.preferences.edit().putBoolean(EditModeWindow.HINT_SEEN, !first).commit();
        assertTrue(EditModeTestScreen.openAsItIs(tikTok.activity));
        EditModeTestScreen.idle(200);
    }

    private static EditModeBar bar() {
        return (EditModeBar) all(window(), EditModeBar.class).get(0);
    }

    private static void assertCoversNoMoreThanItHasTo(String when) {
        ElementFinder found = EditModeWindow.shown().found;
        List<Rect> drawn = found.elements.drawn();
        Rect bar = at(bar()), room = new Rect(found.area);
        assertTrue(when, found.area.contains(bar));
        room.inset(8, 0);
        if (!SectionBoundsTest.touches(bar, drawn)) return;
        for (Size size : bar().sizes(room.width())) {
            assertFalse(when + ": " + bar + " is over something, and there's a free place", SectionBoundsTest.fits(room, size, drawn));
        }
    }

    @Test public void itStaysOffAutoScrollAndWhatsAcrossFromIt() {
        for (int i = 0; i < 4; i++) {
            boolean left = i % 2 == 1, first = i > 1;
            FrameLayout cell = feed(411, 944);
            View arrow = tikTok.autoScroll(365, 86), sticker = tikTok.tag(cell, "Recap", 6, 92);
            tikTok.tako(cell, 356, 460);
            if (left) tikTok.moveActionsToTheLeft(cell);
            open(first);
            String when = "Buttons on the " + (left ? "left" : "right") + (first ? ", the first time" : "") + ", the bar at " + at(bar());
            assertFalse(when, Rect.intersects(at(bar()), at(arrow)) || Rect.intersects(at(bar()), at(sticker)));
            assertTrue(when + " is near the top", at(bar()).bottom < 250);
            assertCoversNoMoreThanItHasTo(when);
            for (TextView name : ((SectionOutlines) bar().getParent()).names.values()) {
                assertFalse(when + ", " + name.getText(), SectionBoundsTest.touches(at(name), EditModeWindow.shown().found.elements.drawn()));
            }
        }
    }

    @Test public void oneRowIsAsWideAsItsWords() {
        feed(411, 944);
        open();
        assertEquals(48, bar().getHeight());
        assertTrue("The bar is " + bar().getWidth() + " wide", bar().getWidth() < 340);
    }

    private static void assertWhole(String when, TextView text) {
        Layout lines = text.getLayout();
        assertTrue(when + " loses a line", lines.getHeight() <= text.getHeight() - text.getPaddingTop() - text.getPaddingBottom());
        for (int i = 0; i < lines.getLineCount(); i++) {
            assertEquals(when + " ends early", 0, lines.getEllipsisCount(i));
            assertTrue(when + " is cut", lines.getLineMax(i) <= text.getWidth() - text.getPaddingLeft() - text.getPaddingRight() + 1);
            boolean breaksWord = i > 0 && Character.isLetter(text.getText().charAt(lines.getLineStart(i) - 1));
            assertFalse(when + " breaks a word", breaksWord);
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp-mdpi") public void allOfItFitsANarrowPhone() {
        for (int i = 0; i < 12; i++) {
            String language = List.of("en", "de", "ru", "ar", "bg", "tr").get(i % 6);
            boolean first = i > 5;
            for (float size : new float[] {1, 1.3f, 2}) {
                Settings.HUSHFEED_LANGUAGE.save(language);
                RuntimeEnvironment.setFontScale(size);
                FrameLayout cell = feed(320, 640);
                tikTok.autoScroll(276, 86);
                tikTok.tag(cell, "Recap", 6, 92);
                open(first);
                String when = language + " at " + size + (first ? " the first time" : "");
                assertCoversNoMoreThanItHasTo(when);
                for (View each : all(bar(), TextView.class)) {
                    if (each.isShown()) assertWhole(when + ": " + ((TextView) each).getText(), (TextView) each);
                }
                assertEquals(when, first ? 1 : 0, all(bar(), TextView.class).stream().filter(each -> each.isShown()
                        && each.getAccessibilityLiveRegion() == View.ACCESSIBILITY_LIVE_REGION_POLITE).count());
                int buttons = 0;
                for (View each : all(bar(), View.class)) {
                    if (!each.isShown() || !each.isClickable()) continue;
                    buttons++;
                    Rect seen = at(each);
                    assertTrue(when + ": a button at " + seen, seen.width() >= 48 && seen.height() >= 48
                            && seen.width() == each.getWidth() && seen.height() == each.getHeight());
                }
                assertEquals(when, 3, buttons);
            }
        }
    }
}
