/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tap;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.os.Looper;
import android.preference.Preference;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BaseSettings;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditModeTestScreen.Fingers;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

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
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What edit mode does on TikTok's main thread comes in small pieces, and the debug log says how long the user waited. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class EditModeSpeedTest {
    private static final Pattern TIME = Pattern.compile("(.*) took (\\d+) ms");

    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private FrameLayout cell;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        FakeLabels labels = new FakeLabels();
        labels.files.put(FakeLabels.ENGLISH, FakeLabels.pack("Recap"));
        TikTokLabels.source = labels;
        new Instrumentation().setInTouchMode(true);
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        cell = tikTok.feed(360, 780);
        EditModeTestScreen.idle(50);
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
        Settings.HIDE_FEED_SAVE_BUTTON.resetToDefault();
    }

    /** What took its time since the last call, in order. */
    private static List<String> timed() {
        List<String> timed = new ArrayList<>();
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            Matcher time = TIME.matcher(item.msg);
            if (time.matches()) timed.add(time.group(1));
        }
        ShadowLog.clear();
        return timed;
    }

    private static long time(String what) {
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            Matcher time = TIME.matcher(item.msg);
            if (time.matches() && what.equals(time.group(1))) return Long.parseLong(time.group(2));
        }
        throw new AssertionError("nothing about " + what);
    }

    private static void back() throws Exception {
        EditModeWindow.shown().getDialog().onBackPressed();
        settle();
    }

    private void useEverything() throws Exception {
        EditModeTestScreen.open(tikTok.activity);
        settle();
        outline(Section.VIDEO_INFO).performClick();
        settle();
        back();
        PickerTest.picker().turnOn();
        settle();
        PickerTest.tap(320, 430);
        assertNotNull(PickerTest.picker().list);
        back();
    }

    @Test public void theDebugLogSaysHowLongEachStepTook() throws Exception {
        BaseSettings.DEBUG.save(true);
        ShadowLog.clear();
        useEverything();
        assertEquals(List.of("Opening edit mode", "Opening the sheet for VIDEO_INFO", "Listing what to pick from"), timed());
    }

    @Test public void withoutDebugLoggingItSaysNothing() throws Exception {
        BaseSettings.DEBUG.save(false);
        ShadowLog.clear();
        useEverything();
        assertEquals(List.of(), timed());
    }

    /** A tap that hits one thing opens it, and the user waited for that since the tap. */
    @Test public void theLogSaysHowLongTheOnlyThingUnderTheFingerTook() throws Exception {
        BaseSettings.DEBUG.save(true);
        EditModeTestScreen.open(tikTok.activity);
        settle();
        PickerTest.picker().turnOn();
        settle();
        ShadowLog.clear();
        PickerTest.tap(180, 200);
        assertNotNull(sheet());
        assertEquals(List.of("Opening the sheet for VIDEO"), timed());
    }

    /** TikTok's main thread may be busy when the second is over. */
    @Test public void theHoldCountsFromWhenItWasLongEnough() throws Exception {
        BaseSettings.DEBUG.save(true);
        EditMode.resumed(tikTok.activity);
        ShadowLog.clear();
        Fingers fingers = new Fingers(tikTok.activity);
        fingers.down(100, 300);
        fingers.join(100, 300, 200, 320);
        ShadowSystemClock.advanceBy(Duration.ofMillis(EditModeGesture.HOLD_MS + 120));
        EditModeTestScreen.idle(50);
        assertTrue(EditMode.isOpen());
        long took = time("Opening edit mode");
        assertTrue("took " + took, took >= 120 && took <= 170);
    }

    /** How many settings pages were read, and how many of them have their rows made for a sheet. */
    private static int pages() {
        Map<?, ?> made = ReflectionHelpers.getField(rows(), "pages");
        return ReflectionHelpers.<Integer>getStaticField(SettingsPageRows.class, "pagesRead") + made.size();
    }

    private interface Ask {
        void tap() throws Exception;
    }

    /** With none of the settings read, {@code ask} is answered, and no step until then reads more than one page. */
    private void isAnsweredAPageAtATime(Ask ask, Ask answered) throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        int before = pages();
        ask.tap();
        for (int step = 0; step < 400; step++) {
            assertTrue((pages() - before) + " pages in one step", pages() - before <= 1);
            before = pages();
            Shadows.shadowOf(Looper.getMainLooper()).runOneTask();
            if (rows().getView() == null) throw new AssertionError("closed");
        }
        settle();
        answered.tap();
    }

    @Test public void aListOfEverythingWaitsForTheSettings() throws Exception {
        isAnsweredAPageAtATime(() -> PickerTest.picker().listAll(), () -> assertNotNull(PickerTest.picker().list));
    }

    @Test public void aTapWithThePickerWaitsForTheSettings() throws Exception {
        // The clock starts at about zero here, and the picker would take it for the second of two quick taps.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        isAnsweredAPageAtATime(() -> {
            PickerTest.picker().turnOn();
            PickerTest.picker().tap(320, 430);
        }, () -> assertNotNull(PickerTest.picker().list));
    }

    @Test public void moreSettingsWaitsForTheSettings() throws Exception {
        isAnsweredAPageAtATime(() -> EditModeWindowTest.withText(window(), "More settings").performClick(),
                () -> assertTrue(ShadowDialog.getLatestDialog() != EditModeWindow.shown().getDialog()
                        && ShadowDialog.getLatestDialog().isShowing()));
    }

    /** It makes the rows it shows, which are ready by then for any later tap. */
    @Test public void aTapOnASectionWaitsForTheSettings() throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        outline(Section.VIDEO_INFO).performClick();
        assertNull("it read all of them at once", sheet());
        settle();
        assertNotNull(sheet());
        assertEquals(Section.VIDEO_INFO.name(), ReflectionHelpers.getField(sheet(), "section").toString());
    }

    private static boolean says(String words) {
        for (View each : all(window(), TextView.class)) {
            if (each.isShown() && words.contentEquals(((TextView) each).getText())) return true;
        }
        return false;
    }

    /** Only a wait the user notices, and only after a tap. */
    @Test public void aWaitThatTakesLongerIsTold() throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        for (int step = 0; step < 4; step++) Shadows.shadowOf(Looper.getMainLooper()).runOneTask();
        outline(Section.VIDEO_INFO).performClick();
        assertFalse(says("Loading settings"));
        ShadowSystemClock.advanceBy(Duration.ofMillis(200));
        for (int step = 0; step < 4; step++) Shadows.shadowOf(Looper.getMainLooper()).runOneTask();
        assertTrue(says("Loading settings"));
        assertNull(sheet());
        settle();
        assertNotNull(sheet());
        back();
        assertFalse(says("Loading settings"));
    }

    /** Only the last of several quick taps is answered. */
    @Test public void aSecondTapReplacesTheFirst() throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        outline(Section.VIDEO_INFO).performClick();
        outline(Section.VIDEO_ACTIONS).performClick();
        settle();
        assertEquals(Section.VIDEO_ACTIONS.name(), ReflectionHelpers.getField(sheet(), "section").toString());
    }

    /** Then the section says that it can't open, instead of nothing at all. */
    @Test public void aTapIsAnsweredWhenTheSettingsCantBeRead() throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        outline(Section.VIDEO_INFO).performClick();
        ReflectionHelpers.setField(EditModeWindow.shown(), "rows", null);
        List<String> said = new ArrayList<>();
        Utils.setToastObserver(said::add);
        EditModeTestScreen.idle(50);
        Utils.setToastObserver(null);
        assertTrue(said.toString(), said.contains("Settings couldn't open"));
    }

    /** Turning the picker on, and off again, leaves a tap behind that came before it. */
    @Test public void thePickerLeavesAnEarlierTapBehind() throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        outline(Section.VIDEO_INFO).performClick();
        all(window(), EditModeBar.class).get(0).finger.performClick();
        settle();
        assertNull(sheet());
        EditMode.close();
        settle();
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        PickerTest.picker().turnOn();
        new Fingers().tap(320, 430);
        PickerTest.picker().back();
        settle();
        assertNull(PickerTest.picker().list);
    }

    @Test public void aTapIsForgottenWhenEditModeIsClosedFirst() throws Exception {
        SettingsPageRows.resetForTests();
        assertTrue(EditMode.open(tikTok.activity));
        outline(Section.VIDEO_INFO).performClick();
        EditMode.close();
        settle();
        assertFalse(EditMode.isOpen());
        EditModeTestScreen.open(tikTok.activity);
        settle();
        assertNull(sheet());
    }

    private static Map<TikTokPreferenceFragment.Section, Map<String, Preference>> made() {
        return new HashMap<>(ReflectionHelpers.<Map<TikTokPreferenceFragment.Section, Map<String, Preference>>>
                getField(rows(), "pages"));
    }

    /** A sheet has to make none of them, so it opens right away. */
    @Test public void everySheetsRowsAreMadeBeforeItOpens() throws Exception {
        EditModeTestScreen.open(tikTok.activity);
        settle();
        Map<?, ?> made = made();
        assertFalse(made.isEmpty());
        for (Section section : new Section[] {Section.VIDEO, Section.VIDEO_INFO, Section.VIDEO_ACTIONS, Section.BOTTOM_BAR}) {
            outline(section).performClick();
            settle();
            assertEquals(section + " needed more", made.keySet(), made().keySet());
            back();
        }
        for (Map.Entry<TikTokPreferenceFragment.Section, Map<String, Preference>> page : made().entrySet()) {
            assertSame(page.getKey() + " was made again", made.get(page.getKey()), page.getValue());
        }
    }

    /** What a row says and offers can depend on what was changed. */
    @Test public void afterAChangeTheyAreMadeAgain() throws Exception {
        EditModeTestScreen.open(tikTok.activity);
        settle();
        Map<?, ?> made = made();
        outline(Section.VIDEO_ACTIONS).performClick();
        settle();
        SectionSheetTest.pick("Like");
        tap(Settings.CONFIRM_LIKE);
        SectionSheetTest.button("Save").performClick();
        settle();
        assertNull(sheet());
        assertEquals("ready for the next tap", made.keySet(), made().keySet());
        for (TikTokPreferenceFragment.Section page : made().keySet()) assertNotSame(page + "", made.get(page), made().get(page));
        Settings.CONFIRM_LIKE.resetToDefault();
    }

    /** One of Hushfeed's settings pages, say, which was opened from "More settings". */
    @Test public void afterAnotherScreenTheyAreMadeAgain() throws Exception {
        EditModeTestScreen.open(tikTok.activity);
        settle();
        Map<?, ?> made = made();
        rows().onStop();
        rows().onStart();
        assertTrue(made().isEmpty());
        EditModeWindow.shown().onStop();
        EditModeWindow.shown().onStart();
        settle();
        assertEquals("ready for the next tap", made.keySet(), made().keySet());
    }

    /** TikTok goes on when the phone's theme changes, and edit mode over it. */
    @Test public void forTheOtherThemeTheyAreMadeAgain() throws Exception {
        EditModeTestScreen.open(tikTok.activity);
        settle();
        Map<?, ?> made = made();
        Configuration dark = new Configuration(tikTok.activity.getResources().getConfiguration());
        dark.uiMode = dark.uiMode & ~Configuration.UI_MODE_NIGHT_MASK | Configuration.UI_MODE_NIGHT_YES;
        tikTok.activity.getResources().updateConfiguration(dark, tikTok.activity.getResources().getDisplayMetrics());
        outline(Section.VIDEO_INFO).performClick();
        settle();
        assertFalse(made().isEmpty());
        for (TikTokPreferenceFragment.Section page : made().keySet()) assertNotSame(page + "", made.get(page), made().get(page));
        back();
        assertEquals("ready for the next tap", made.keySet(), made().keySet());
    }

    /** Android 7 and older can't copy a window, and drawing TikTok's again takes longer than a frame. */
    @Test @Config(sdk = 23) public void whatsPickedShowsBeforeItsPictureIsDrawn() throws Exception {
        int[] drawn = {0};
        cell.addView(new View(tikTok.activity) {
            @Override protected void onDraw(Canvas canvas) {
                drawn[0]++;
            }
        }, new FrameLayout.LayoutParams(20, 20));
        EditModeTestScreen.idle(50);
        PickerTest.openPicker(tikTok);
        drawn[0] = 0;
        boolean[] shown = {false};
        PickerTest.picker().listAll();
        for (int step = 0; step < 400 && !shown[0]; step++) {
            Shadows.shadowOf(Looper.getMainLooper()).runOneTask();
            Utils.awaitBackgroundTasksForTests();
            shown[0] = PickerTest.picker().list != null;
        }
        assertTrue(shown[0]);
        assertEquals("drawn before the list is there", 0, drawn[0]);
        settle();
        assertTrue(drawn[0] > 0);
        assertNotNull(all(window(), PickList.class).get(0));
    }
}
