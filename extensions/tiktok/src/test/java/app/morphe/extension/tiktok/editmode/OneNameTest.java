/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.PickerTest.choose;
import static app.morphe.extension.tiktok.editmode.PickerTest.picker;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.report;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;

import com.ss.android.ugc.aweme.inbox.v2.InboxFragmentV2;
import com.ss.android.ugc.aweme.live.LivePlayActivity;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nMyProfileFragment;
import com.ss.android.ugc.profile.business.ur.following.ui.FollowRelationTabActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** A thing goes by one name wherever edit mode shows it or says it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class OneNameTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        FakeLabels labels = new FakeLabels();
        labels.files.put(FakeLabels.ENGLISH, FakeLabels.pack("LIVE event", "Playlist"));
        labels.files.put(FakeLabels.GERMAN, FakeLabels.pack("LIVE-Event", "Playliste"));
        TikTokLabels.source = labels;
        new Instrumentation().setInTouchMode(true);
    }

    @After public void tearDown() throws Exception {
        if (tikTok != null) tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
    }

    private static void back() throws Exception {
        EditModeWindow.shown().getDialog().onBackPressed();
        settle();
    }

    private static String text(View view) {
        return ((TextView) view).getText().toString();
    }

    private static void assertSays(String name, View view) {
        String said = String.valueOf(view.getContentDescription());
        assertTrue(said + " for " + name, said.equals(name) || said.startsWith(name + ". "));
    }

    private void everythingHasOneName(Class<? extends Activity> screen, Consumer<FakeTikTok> layout) throws Exception {
        tikTok = new FakeTikTok(EditModeTestScreen.show(screen).get());
        layout.accept(tikTok);
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        settle();

        Map<Section, String> sections = new EnumMap<>(Section.class);
        Map<View, String> tiles = new HashMap<>();
        for (Section section : all(window(), SectionOutlines.class).get(0).views.keySet()) {
            String name = String.valueOf(outline(section).getContentDescription());
            sections.put(section, name);
            assertNotNull(name, EditModeWindowTest.withText(all(window(), SectionOutlines.class).get(0), name));
            outline(section).performClick();
            settle();
            assertEquals(name, text(sheet().title()));
            for (Map.Entry<ScreenElement, ElementTile> tile : sheet().loose.tiles.entrySet()) {
                tiles.put(tile.getKey().view, text(all(tile.getValue(), TextView.class).get(0)));
                assertSays(tiles.get(tile.getKey().view), tile.getValue());
            }
            back();
        }

        all(window(), EditModeBar.class).get(0).finger.performClick();
        settle();
        int count = 1;
        for (int i = 0; i < count; i++) {
            picker().listAll();
            settle();
            Pick pick = picker().list.picks.get(i);
            count = picker().list.picks.size();
            View row = picker().list.row(pick);
            String name = text(all(row, TextView.class).get(0));
            assertSays(name, row);
            if (tiles.containsKey(pick.element.view)) assertEquals(tiles.get(pick.element.view), name);
            choose(pick);
            settle();
            if (pick.isReport()) assertReported(pick, name);
            else assertPicked(name, sections.get(pick.section));
            back();
        }
        assertTrue(count + " things", count >= 5);
        EditMode.close();
        tikTok.close();
        settle();
    }

    private static void assertPicked(String name, String section) {
        if (section != null) assertEquals(section, text(sheet().title()));
        ElementTile picked = null;
        for (ElementTile tile : all(sheet(), ElementTile.class)) if (tile.isSelected()) picked = tile;
        assertEquals(name, text(all(picked, TextView.class).get(0)));
        assertSays(name, picked);
        View preview = all(sheet(), PinnedPreview.class).get(0);
        if (preview.isShown()) assertNotNull(name, find(preview, name));
    }

    /** The first view in {@code view} that's read out as {@code name}, or null. */
    private static View find(View view, String name) {
        for (View each : all(view, View.class)) if (name.contentEquals(String.valueOf(each.getContentDescription()))) return each;
        return null;
    }

    private void assertReported(Pick pick, String name) {
        assertEquals(name, text(all(sheet(), ReportPage.class).get(0).title()));
        String english = pick.element.englishTitle(tikTok.activity), report = text(report());
        assertEquals(name + " is " + english, isEnglish(), english.equals(name));
        assertTrue(report, report.contains("A Hushfeed setting for \"" + english + "\" in the section "));
    }

    private static boolean isEnglish() {
        return L10n.t("Search").equals("Search");
    }

    private void onEveryScreen() throws Exception {
        String event = isEnglish() ? "LIVE event" : "LIVE-Event";
        everythingHasOneName(MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            tikTok.tako(cell, 305, 288);
            tikTok.autoScroll(316, 86);
            tikTok.searchIcon(312, 24);
            tikTok.tag(cell, event, 6, 150);
            tikTok.tag(cell, "zach_1999", 6, 200);
            tikTok.tag(cell, "zach_2000", 6, 230);
            tikTok.captions(cell, "Hello", 440);
            tikTok.progressBar(714);
        });
        everythingHasOneName(MainActivity.class, tikTok -> {
            tikTok.feed(360, 780);
            tikTok.comments(0, 230, 360, 550, 4);
        });
        everythingHasOneName(MainActivity.class, tikTok -> {
            tikTok.bindProfile(tikTok.profile(new I18nMyProfileFragment(tikTok.activity), 360, 780, 380, true));
            tikTok.tabs(360, 780, "PROFILE");
        });
        everythingHasOneName(MainActivity.class, tikTok -> {
            tikTok.bindInbox(tikTok.inbox(new InboxFragmentV2(tikTok.activity), 360, 780),
                    "Activity", "New followers", "Message requests", "Archive");
            tikTok.tabs(360, 780, "INBOX");
        });
        everythingHasOneName(LivePlayActivity.class, tikTok ->
                tikTok.bindLive(tikTok.listPage(new Object(), 360, 780, 480, 56)));
        everythingHasOneName(FollowRelationTabActivity.class, tikTok -> tikTok.listPage(new Object(), 360, 780, 100, 60));
    }

    @Test public void everythingGoesByOneName() throws Exception {
        onEveryScreen();
    }

    @Test @Config(sdk = 35, qualifiers = "de-w360dp-h780dp-mdpi") public void soItDoesInAnotherLanguage() throws Exception {
        onEveryScreen();
    }
}
