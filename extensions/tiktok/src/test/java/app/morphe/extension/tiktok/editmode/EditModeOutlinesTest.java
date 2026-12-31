/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Rect;
import android.text.Layout;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.profile.business.ur.following.ui.FollowRelationTabActivity;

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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What edit mode shows first: an outline around each section, and the bar with the way to the rest. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class EditModeOutlinesTest {
    private static final Set<Section> FEED = EnumSet.of(Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.TOP_BAR,
            Section.BOTTOM_BAR, Section.VIDEO);
    private static final String HINT = "Tap a section, or use the finger to pick anything";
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

    private void show(Class<? extends Activity> screen) {
        tikTok = new FakeTikTok(EditModeTestScreen.show(screen).get());
    }

    private void open() {
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        EditModeTestScreen.idle(200);
    }

    private static View window() {
        return EditModeWindow.shown().getDialog().getWindow().getDecorView();
    }

    private static Rect at(View view) {
        Rect rect = new Rect();
        return view.isShown() && view.getGlobalVisibleRect(rect) ? rect : null;
    }

    private Map<Section, Rect> outlines() {
        SectionOutlines drawn = (SectionOutlines) bar().getParent();
        Map<Section, Rect> outlines = new EnumMap<>(Section.class);
        for (Section section : drawn.views.keySet()) {
            Rect outline = at(drawn.views.get(section));
            if (outline == null) continue;
            assertTrue(section + " has its name on it", Rect.intersects(outline, at(drawn.names.get(section))));
            assertEquals(EditScreens.title(tikTok.activity, section), drawn.names.get(section).getText().toString());
            outlines.put(section, outline);
        }
        return outlines;
    }

    private static View bar() {
        View bar = EditModeWindowTest.withText(window(), L10n.t(window().getContext(), "Edit mode"));
        while (!(bar instanceof EditModeBar)) bar = (View) bar.getParent();
        return bar;
    }

    @Test public void eachSectionOfTheFeedIsOutlinedOnceAndTheBarCoversNone() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        Map<Section, Rect> outlines = outlines();
        assertEquals(FEED, outlines.keySet());
        Rect bar = at(bar());
        List<Rect> all = new ArrayList<>(outlines.values());
        all.add(bar);
        for (int i = 0; i < all.size(); i++) {
            assertTrue(all.get(i).toString(), all.get(i).width() >= 48 && all.get(i).height() >= 48);
            for (int j = 0; j < i; j++) assertFalse(all.get(i) + " " + all.get(j), Rect.intersects(all.get(i), all.get(j)));
        }
        assertTrue("Around TikTok's own bar", outlines.get(Section.BOTTOM_BAR).contains(0, 732, 360, 780));
        assertTrue("Under TikTok's top row", bar.top >= outlines.get(Section.TOP_BAR).bottom);
    }

    @Test public void theOutlinesFollowTheScreen() {
        show(MainActivity.class);
        FrameLayout cell = tikTok.feed(360, 780);
        open();
        Rect before = outlines().get(Section.VIDEO_ACTIONS);
        for (String button : new String[] {"AVATAR", "LIKE", "COMMENT", "FAVORITE", "SHARE", "MUSIC"}) {
            cell.findViewById(tikTok.feedId(button + "_BUTTON_IDS")).setTranslationX(-280);
        }
        cell.findViewById(tikTok.feedId("ANCHOR_IDS")).setVisibility(View.GONE);
        cell.requestLayout();
        EditModeTestScreen.idle(100);
        Rect after = outlines().get(Section.VIDEO_ACTIONS);
        assertEquals(before.left - 280, after.left);
        assertNull(outlines().get(Section.VIDEO_INFO));
        assertTrue(outlines().get(Section.VIDEO).left > after.right);
    }

    @Test public void longNamesStayInsideTheirOutlines() {
        for (String language : new String[] {"de", "ru", "bg", "ar", "zh-hans"}) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            show(MainActivity.class);
            tikTok.feed(360, 780);
            open();
            assertEquals(language, FEED, outlines().keySet());
            EditModeWindow.shown().close();
            tikTok.close();
        }
    }

    @Test @Config(sdk = 35) @GraphicsMode(GraphicsMode.Mode.NATIVE) public void aNameShrinksBeforeItBreaksAWordOrLosesALine() {
        for (float size : new float[] {1, 2}) {
            RuntimeEnvironment.setFontScale(size);
            for (String language : new String[] {"de", "tr", "ar"}) {
                Settings.HUSHFEED_LANGUAGE.save(language);
                show(MainActivity.class);
                tikTok.feed(360, 780);
                open();
                for (TextView name : ((SectionOutlines) bar().getParent()).names.values()) {
                    Layout lines = name.getLayout();
                    for (int i = 1; i < lines.getLineCount(); i++) {
                        assertFalse(name.getText() + " at " + size, Character.isLetter(name.getText().charAt(lines.getLineStart(i) - 1)));
                    }
                    assertTrue(name.getText() + " at " + size,
                            lines.getHeight() <= name.getHeight() - name.getPaddingTop() - name.getPaddingBottom());
                }
                EditModeWindow.shown().close();
                tikTok.close();
            }
        }
    }

    /** The words on a button, or on the chip in an outline. */
    private static String name(View stop) {
        if (stop.getContentDescription() != null) return stop.getContentDescription().toString();
        return ((TextView) (stop instanceof ViewGroup ? ((ViewGroup) stop).getChildAt(0) : stop)).getText().toString();
    }

    @Test public void aScreenReaderMeetsItAllInTheOrderItsOnTheScreen() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        ArrayList<View> order = new ArrayList<>();
        window().addChildrenForAccessibility(order);
        List<String> names = new ArrayList<>();
        for (View stop : order) names.add(name(stop));
        assertEquals(List.of("Top bar", "Edit mode", "Pick something on the screen", "More settings", "Done", "Video", "Video info",
                "Video actions", "Bottom bar"), names);
    }

    @Test public void aKeyboardGoesThroughAllOfItToo() {
        new Instrumentation().setInTouchMode(false);
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        Set<String> stops = new LinkedHashSet<>();
        for (int i = 0; i < 8; i++) {
            stops.add(name(EditModeWindow.shown().getDialog().getCurrentFocus()));
            EditModeTestScreen.press(KeyEvent.KEYCODE_TAB);
        }
        assertEquals(Set.of("Top bar", "Pick something on the screen", "More settings", "Done", "Video", "Video info",
                "Video actions", "Bottom bar"), stops);
    }

    @Test @Config(sdk = 35) @GraphicsMode(GraphicsMode.Mode.NATIVE) public void theOneWithTheFocusStandsOut() {
        new Instrumentation().setInTouchMode(false);
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        List<View> stops = window().getFocusables(View.FOCUS_FORWARD);
        assertEquals(FEED.size() + 3, stops.size());
        for (View stop : stops) EditModeTestScreen.assertShowsFocus(stop);
    }

    @Test public void moreSettingsOpensThePagesWithNoPlaceOnTheScreen() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        EditModeWindowTest.withText(window(), "More settings").performClick();
        EditModeTestScreen.idle(0);
        AlertDialog pages = ShadowAlertDialog.getLatestAlertDialog();
        List<String> titles = new ArrayList<>();
        for (int i = 0; i < pages.getListView().getCount(); i++) {
            titles.add(String.valueOf(pages.getListView().getItemAtPosition(i)));
        }
        for (String page : new String[] {"Feed filter", "Privacy", "Region", "Screen time", "Pause and diagnostics",
                "Backup and restore", "Share sheet", "Colors and language"}) {
            assertTrue(page + " in " + titles, titles.contains(page));
        }
        assertFalse("All of it is on the screen", titles.contains("Comments"));

        Shadows.shadowOf(pages).clickOnItem(titles.indexOf("Privacy"));
        EditModeTestScreen.idle(0);
        Intent settings = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(settings);
        assertEquals("PRIVACY", settings.getStringExtra("hushfeed_settings_page"));
        assertTrue("The settings open over it", EditMode.isOpen());
    }

    @Test public void cancellingMoreSettingsLeavesTheOutlines() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        EditModeWindowTest.withText(window(), "More settings").performClick();
        EditModeTestScreen.idle(0);
        AlertDialog pages = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Cancel", pages.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
        pages.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        EditModeTestScreen.idle(0);
        assertFalse(pages.isShowing());
        assertEquals(FEED, outlines().keySet());
    }

    @Test public void onlyAScreenWithNothingToChangeSaysSo() {
        String nothing = "Nothing here has a Hushfeed setting yet";
        show(MainActivity.class);
        tikTok.feed(360, 780);
        open();
        assertFalse(isSaid(nothing));
        EditModeWindow.shown().close();
        tikTok.close();

        show(FollowRelationTabActivity.class);
        FakeTikTok.add(tikTok.window, tikTok.text("A shop"), View.NO_ID, 100, 30, 160, 30);
        open();
        assertTrue(isSaid(nothing));
        assertEquals(EnumSet.of(Section.OTHER_CONTENT), outlines().keySet());

        EditModeWindow.shown().close();
        assertTrue(openTheFirstTime());
        assertTrue("There's no section to tap", isSaid(nothing));
    }

    private static boolean isSaid(String text) {
        TextView line = EditModeWindowTest.withText(window(), text);
        return line != null && line.isShown();
    }

    private boolean openTheFirstTime() {
        Setting.preferences.preferences.edit().remove(EditModeWindow.HINT_SEEN).commit();
        boolean opened = EditModeTestScreen.openAsItIs(tikTok.activity);
        EditModeTestScreen.idle(200);
        return opened;
    }

    @Test public void theFirstTapTakesTheHintAwayForGood() {
        new Instrumentation().setInTouchMode(true);
        Map<String, Runnable> taps = new LinkedHashMap<>();
        taps.put("a section", () -> ((SectionOutlines) bar().getParent()).views.get(Section.VIDEO_ACTIONS).performClick());
        taps.put("the finger", () -> ((EditModeBar) bar()).finger.performClick());
        taps.put("More settings", () -> EditModeWindowTest.withText(window(), "More settings").performClick());
        taps.put("Done", EditModeTestScreen::done);
        taps.put("between the outlines", () -> new EditModeTestScreen.Fingers().tap(2, 77));
        taps.put("the hint", () -> {
            Rect hint = at(EditModeWindowTest.withText(window(), HINT));
            new EditModeTestScreen.Fingers().tap(hint.centerX(), hint.centerY());
        });
        for (Map.Entry<String, Runnable> tap : taps.entrySet()) {
            show(MainActivity.class);
            tikTok.feed(360, 780);
            EditModeTestScreen.idle(50);
            assertTrue(openTheFirstTime());
            assertTrue(tap.getKey(), isSaid(HINT));
            assertNull("nothing to see or tap under it", under(at(bar())));

            tap.getValue().run();
            EditModeTestScreen.idle(200);
            assertFalse(tap.getKey(), EditMode.isOpen() && isSaid(HINT));
            if (EditMode.isOpen()) EditModeWindow.shown().close();
            assertTrue(EditModeTestScreen.openAsItIs(tikTok.activity));
            EditModeTestScreen.idle(200);
            assertFalse("Back again after a tap on " + tap.getKey(), isSaid(HINT));
            EditModeWindow.shown().close();
            tikTok.close();
        }
    }

    /** An outline with some of {@code bar} on it, or null. */
    private Section under(Rect bar) {
        for (Map.Entry<Section, Rect> outline : outlines().entrySet()) if (Rect.intersects(outline.getValue(), bar)) return outline.getKey();
        return null;
    }

    @Test public void theHintStaysForSomeoneWhoOnlyLooked() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        EditModeTestScreen.idle(50);
        assertTrue(openTheFirstTime());
        EditModeWindow.shown().getDialog().onBackPressed();
        EditModeTestScreen.idle(50);
        assertFalse(EditMode.isOpen());
        assertTrue(EditModeTestScreen.openAsItIs(tikTok.activity));
        EditModeTestScreen.idle(200);
        assertTrue(isSaid(HINT));
    }

    @Test public void everyRowHasASectionOrAPageInMoreSettings() {
        show(MainActivity.class);
        open();
        android.preference.PreferenceManager manager = ((android.preference.PreferenceFragment)
                EditModeWindow.shown().getChildFragmentManager().findFragmentByTag("rows")).getPreferenceManager();
        List<SettingsPageRows.Row> rows = SettingsPageRows.all(manager, tikTok.activity);
        assertTrue(rows.size() > 500);
        List<TikTokPreferenceFragment.Section> offered = EditScreens.pagesOffScreen(rows);
        Set<TikTokPreferenceFragment.Section> read = EnumSet.noneOf(TikTokPreferenceFragment.Section.class);
        for (SettingsPageRows.Row row : rows) {
            read.add(row.page);
            assertTrue(row.page + " > " + row.title, EditScreens.place(row) != null || offered.contains(row.page));
        }
        for (TikTokPreferenceFragment.Section page : TikTokPreferenceFragment.Section.values()) {
            assertTrue(page.name(), read.contains(page) || offered.contains(page));
        }
    }

    @Test public void everySectionHasAName() {
        show(MainActivity.class);
        for (Section section : Section.values()) assertFalse(EditScreens.title(tikTok.activity, section).isEmpty());
    }
}
