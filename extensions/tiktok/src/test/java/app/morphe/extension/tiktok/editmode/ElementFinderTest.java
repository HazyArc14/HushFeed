/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.blockauthor.BlockAuthorOverlay;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.feed.VideoOverlayHider;
import app.morphe.extension.tiktok.interaction.PausedVideoButtons;
import app.morphe.extension.tiktok.settings.Settings;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.profile.business.ur.following.ui.FollowRelationTabActivity;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What edit mode reads off TikTok's screens. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class ElementFinderTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;

    @After public void tearDown() {
        if (tikTok != null) tikTok.close();
        EditModeTestScreen.reset();
        Settings.PAUSED_FIND_SONG.resetToDefault();
        Settings.INVISIBLE_CONTROLS_BUTTON.resetToDefault();
    }

    private ElementFinder read(Class<? extends Activity> screen, Layout layout) {
        tikTok = new FakeTikTok(EditModeTestScreen.show(screen).get());
        layout.in(tikTok);
        return again();
    }

    private ElementFinder again() {
        EditModeTestScreen.idle(50);
        return new ElementFinder(tikTok.activity);
    }

    private interface Layout {
        void in(FakeTikTok tikTok);
    }

    private static Set<Section> sections(ElementFinder found) {
        Set<Section> sections = EnumSet.noneOf(Section.class);
        for (SectionBounds.Part part : found.all()) sections.add(part.section);
        return sections;
    }

    private static Rect wanted(ElementFinder found, Section section) {
        for (SectionBounds.Part part : found.all()) if (part.section == section) return part.wanted;
        return null;
    }

    private static Rect pane(ElementFinder found, Section section) {
        for (SectionBounds.Part part : found.all()) if (part.section == section) return part.pane;
        return null;
    }

    @Test public void theFeedsSectionsAreWhereTikToksViewsAre() {
        ElementFinder found = read(MainActivity.class, tikTok -> tikTok.feed(360, 780));
        assertEquals(EnumSet.of(Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.TOP_BAR, Section.BOTTOM_BAR,
                Section.VIDEO), sections(found));
        assertEquals(new Rect(0, 20, 360, 76), wanted(found, Section.TOP_BAR));
        assertEquals(new Rect(0, 728, 360, 780), wanted(found, Section.BOTTOM_BAR));
        // The avatar's top to the disc's bottom, without the notes the disc's own frame leaves room for.
        assertEquals(new Rect(286, 328, 358, 718), wanted(found, Section.VIDEO_ACTIONS));
        assertEquals("As wide as its words, not as its frame", new Rect(8, 598, 276, 720), wanted(found, Section.VIDEO_INFO));
        assertNull("The video gets the room the others leave", wanted(found, Section.VIDEO));
        for (Element element : new Element[] {Element.AVATAR, Element.LIKE, Element.COMMENT, Element.FAVORITES,
                Element.SHARE, Element.DISC, Element.CREATOR, Element.DATE, Element.CAPTION, Element.MUSIC, Element.TABS,
                Element.LIVE_BUTTON, Element.HOME_TAB, Element.INBOX_TAB}) {
            assertEquals(element + " in the video in front only", 1, found.views.get(element).size());
        }
        assertEquals(4, found.views.get(Element.COUNTS).size());
        assertFalse("An empty search bar isn't on the screen", found.views.containsKey(Element.SEARCH_BAR));
        assertFalse(found.views.containsKey(Element.SIDE_MENU));
    }

    @Test public void whatLiesOverTheVideoIsFoundWhereverItIsKept() {
        View[] added = new View[6];
        ElementFinder found = read(MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            FrameLayout next = (FrameLayout) ((ViewGroup) cell.getParent()).getChildAt(0);
            added[0] = tikTok.captions(cell, "Hello", 440);
            added[1] = tikTok.progressBar(714);
            added[2] = tikTok.fullScreen(cell, 125, 500);
            added[3] = tikTok.blockButton(Settings.BLOCK_AUTHOR_BUTTON);
            added[4] = tikTok.captions(next, "Of the next video", 440);
            added[5] = tikTok.fullScreen(next, 125, 500);
        });
        assertEquals(Collections.singletonList(added[0]), found.views.get(Element.CAPTIONS));
        assertEquals(Collections.singletonList(added[1]), found.views.get(Element.PROGRESS_BAR));
        assertEquals(Collections.singletonList(added[2]), found.views.get(Element.FULL_SCREEN));
        assertEquals("the ones that are switched off don't count", Collections.singletonList(added[3]),
                found.views.get(Element.VIDEO_BUTTONS));
        assertNull("The video still gets the room the others leave", wanted(found, Section.VIDEO));

        ((TextView) ((ViewGroup) added[0]).getChildAt(0)).setText("");
        Settings.BLOCK_AUTHOR_BUTTON.save(false);
        BlockAuthorOverlay.refresh();
        found = again();
        assertFalse("nothing is said now", found.views.containsKey(Element.CAPTIONS));
        assertFalse(found.views.containsKey(Element.VIDEO_BUTTONS));
        assertTrue(found.views.containsKey(Element.PROGRESS_BAR) && found.views.containsKey(Element.FULL_SCREEN));
    }

    @Test public void theButtonsBesideThePlayIconAndTheEyeAreHushfeedsOwn() throws Exception {
        EditModeTestScreen.withEveryPatch();
        ElementFinder found = read(MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            ImageView icon = FakeTikTok.add(cell, tikTok.picture(), View.NO_ID, 150, 330, 60, 60);
            Settings.PAUSED_FIND_SONG.save(true);
            Settings.INVISIBLE_CONTROLS_BUTTON.save(true);
            PausedVideoButtons.shown(icon);
            EditModeTestScreen.idle(50);
            VideoOverlayHider.refreshFor(tikTok.activity);
        });
        List<String> names = new ArrayList<>();
        for (View view : found.views.get(Element.VIDEO_BUTTONS)) names.add(String.valueOf(view.getContentDescription()));
        assertEquals("Translate is off, and its place stays empty", Arrays.asList("Find song", "Make the controls invisible"), names);
        for (View view : found.views.get(Element.VIDEO_BUTTONS)) {
            boolean picked = false;
            for (ScreenElement element : found.elements.all) picked |= element.view == view && element.known == Element.VIDEO_BUTTONS;
            assertTrue("the picker has " + view.getContentDescription(), picked);
        }
    }

    @Test public void buttonsLeftOnAnotherScreenArentOnThisOne() {
        ElementFinder found = read(MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            tikTok.fullScreen(cell, 125, 500);
            ImageView icon = FakeTikTok.add(cell, tikTok.picture(), View.NO_ID, 150, 330, 60, 60);
            Settings.PAUSED_FIND_SONG.save(true);
            PausedVideoButtons.shown(icon);
        });
        assertEquals(1, found.views.get(Element.VIDEO_BUTTONS).size());
        FakeTikTok feed = tikTok;
        found = read(DetailActivity.class, tikTok -> {
            FrameLayout cell = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("CELL_ROOT_ID"), 0, 0, 360, 730);
            tikTok.fill(cell, 360, 730);
        });
        assertTrue("still there, on the screen behind this one", PausedVideoButtons.buttons()[0].isShown());
        assertFalse(found.views.containsKey(Element.VIDEO_BUTTONS));
        assertFalse(found.views.containsKey(Element.FULL_SCREEN));
        feed.close();
    }

    @Test public void whatCantBeSeenDoesntCount() {
        ElementFinder found = read(MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            cell.findViewById(tikTok.feedId("LIKE_BUTTON_IDS")).setVisibility(View.GONE);
            cell.findViewById(tikTok.feedId("COMMENT_BUTTON_IDS")).setAlpha(0);
            cell.findViewById(tikTok.feedId("SHARE_BUTTON_IDS")).setTranslationX(500);
            ((View) cell.findViewById(tikTok.feedId("ANCHOR_IDS"))).setVisibility(View.INVISIBLE);
        });
        for (Element element : new Element[] {Element.LIKE, Element.COMMENT, Element.SHARE, Element.CAPTION, Element.CREATOR}) {
            assertFalse(element.name(), found.views.containsKey(element));
        }
        assertTrue(found.views.containsKey(Element.FAVORITES));
        assertEquals("Only the count of what shows", 1, found.views.get(Element.COUNTS).size());
        assertFalse(sections(found).contains(Section.VIDEO_INFO));
    }

    @Test public void theOutlineFollowsButtonsMovedToTheLeft() {
        ElementFinder found = read(MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            for (String button : new String[] {"AVATAR", "LIKE", "COMMENT", "FAVORITE", "SHARE", "MUSIC"}) {
                cell.findViewById(tikTok.feedId(button + "_BUTTON_IDS")).setTranslationX(-280);
            }
        });
        Rect actions = wanted(found, Section.VIDEO_ACTIONS);
        assertTrue(actions.toString(), actions.left < 20 && actions.right < 80);
    }

    @Test public void commentsOverTheVideoLeaveItTheRestOfTheScreen() {
        ElementFinder found = read(MainActivity.class, tikTok -> {
            tikTok.feed(360, 780);
            tikTok.comments(0, 230, 360, 550, 12);
        });
        assertEquals(new Rect(0, found.area.top, 360, 230), pane(found, Section.VIDEO));
        assertFalse("The comments cover the buttons", outlines(found).containsKey(Section.VIDEO_ACTIONS));
        assertEquals("Down to the header's buttons", new Rect(0, 230, 360, 274), wanted(found, Section.COMMENT_HEADER));
        assertEquals(new Rect(0, 731, 360, 780), wanted(found, Section.COMMENT_BOX));
        assertEquals(new Rect(0, 230, 360, 780), pane(found, Section.COMMENT_LIST));
        assertEquals(1, found.views.get(Element.COMMENT_CLOSE).size());
        assertEquals(1, found.views.get(Element.COMMENT_EXPAND).size());
        int shown = found.views.get(Element.COMMENT_AVATAR).size();
        assertTrue("Only the comments in sight: " + shown, shown > 3 && shown < 8);
        assertTrue(found.views.get(Element.COMMENT_NAME).size() >= shown);
        assertTrue(found.views.containsKey(Element.COMMENT_LIKE) && found.views.containsKey(Element.COMMENT_DISLIKE));
        for (Element covered : new Element[] {Element.LIKE, Element.CREATOR, Element.CAPTION}) {
            assertFalse(covered + " is under the comments", found.views.containsKey(covered));
        }
    }

    private static Map<Section, Rect> outlines(ElementFinder found) {
        return SectionBoundsTest.of(found).outlines;
    }

    @Test public void aShortListStillLeavesTheBoxAtTheFoot() {
        ElementFinder found = read(MainActivity.class, tikTok -> {
            tikTok.feed(360, 780);
            tikTok.comments(0, 230, 360, 550, 2);
        });
        assertEquals(new Rect(0, 731, 360, 780), wanted(found, Section.COMMENT_BOX));
        Rect list = outlines(found).get(Section.COMMENT_LIST);
        assertTrue("The empty room under two comments is theirs too: " + list, list.height() > 380);
    }

    @Test @Config(qualifiers = "w840dp-h780dp-mdpi") public void commentsBesideTheVideoAreAPaneOfTheirOwn() {
        for (boolean right : new boolean[] {true, false}) {
            ElementFinder found = read(MainActivity.class, tikTok -> {
                FrameLayout cell = tikTok.feed(500, 780);
                ((View) cell.getParent()).setTranslationX(right ? 0 : 340);
                tikTok.comments(right ? 500 : 0, 0, 340, 780, 12);
            });
            Rect video = pane(found, Section.VIDEO), comments = pane(found, Section.COMMENT_LIST);
            assertEquals(500, video.width());
            assertEquals(340, comments.width());
            assertEquals(right, video.left < comments.left);
            assertFalse(Rect.intersects(video, comments));
            assertTrue(outlines(found).containsKey(Section.VIDEO_ACTIONS));
            assertTrue(video.contains(outlines(found).get(Section.VIDEO_ACTIONS)));
            assertEquals("The creator's name isn't a commenter's", "creator",
                    ((TextView) found.views.get(Element.CREATOR).get(0)).getText());
            tearDown();
        }
    }

    @Test @Config(qualifiers = "w840dp-h780dp-mdpi") public void whatReachesUnderTheCommentsEndsAtThem() {
        ElementFinder found = read(MainActivity.class, tikTok -> {
            tikTok.feed(840, 780);
            tikTok.comments(500, 0, 340, 780, 12);
        });
        assertEquals(500, found.placesOf(Element.CAPTION).get(0).right);
        assertTrue(found.placesOf(Element.LIKE).isEmpty());
        assertTrue(found.panes.get(Section.COMMENT_LIST).contains(found.placesOf(Element.COMMENT_AVATAR).get(0)));
    }

    @Test public void anOpenedVideosCommentBarIsAsTallAsWhatItShows() {
        ElementFinder found = read(DetailActivity.class, tikTok -> {
            FrameLayout cell = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("CELL_ROOT_ID"), 0, 0, 360, 730);
            tikTok.fill(cell, 360, 730);
            FrameLayout page = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("DETAIL_COMMENT_BAR_IDS"), 0, 0,
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            FakeTikTok.add(page, tikTok.text("Add comment..."), View.NO_ID, 0, 731, 360, 49);
            FrameLayout top = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("TOP_SEARCH_BAR_IDS"), 0, 24, 360, 52);
            FakeTikTok.add(top, tikTok.picture(), tikTok.feedId("DETAIL_BACK_BUTTON_IDS"), 0, 2, 48, 48);
            FakeTikTok.add(top, tikTok.text("Find related content"), tikTok.feedId("DETAIL_SEARCH_BOX_IDS"), 48, 6, 300, 40);
        });
        assertEquals(new Rect(0, 727, 360, 780), wanted(found, Section.BOTTOM_BAR));
        assertEquals(new Rect(0, 20, 360, 80), wanted(found, Section.TOP_BAR));
        for (Element element : new Element[] {Element.COMMENT_BAR, Element.OPENED_BACK, Element.OPENED_SEARCH}) {
            assertTrue(element.name(), found.views.containsKey(element));
        }
        assertFalse("That's the feed's", found.views.containsKey(Element.SEARCH));
    }

    @Test public void aScreenNobodyPlannedForIsSplitByItsLargestList() {
        ElementFinder found = read(FollowRelationTabActivity.class, tikTok -> {
            FakeTikTok.add(tikTok.window, tikTok.text("Title"), View.NO_ID, 100, 30, 160, 30);
            ScrollView page = FakeTikTok.add(tikTok.window, new ScrollView(tikTok.activity), View.NO_ID, 0, 80, 360, 640);
            FrameLayout inside = tikTok.box();
            page.addView(inside);
            ScrollView grid = FakeTikTok.add(inside, new ScrollView(tikTok.activity), View.NO_ID, 0, 200, 360, 440);
            grid.addView(tikTok.box());
            FakeTikTok.add(inside, tikTok.text("Above the grid"), View.NO_ID, 0, 100, 360, 40);
            FakeTikTok.add(tikTok.window, tikTok.text("Buy"), View.NO_ID, 0, 730, 360, 50);
        });
        assertEquals(Arrays.asList(Section.OTHER_BOTTOM, Section.OTHER_TOP, Section.OTHER_CONTENT),
                Arrays.asList(found.all().get(0).section, found.all().get(1).section, found.all().get(2).section));
        assertEquals("The grid, not the page around it", new Rect(0, found.area.top, 360, 220), wanted(found, Section.OTHER_TOP));
        assertEquals(new Rect(0, 730, 360, 780), wanted(found, Section.OTHER_BOTTOM));
    }

    @Test public void aScreenWithNoListIsAllContent() {
        ElementFinder found = read(FollowRelationTabActivity.class, tikTok ->
                FakeTikTok.add(tikTok.window, tikTok.text("Title"), View.NO_ID, 100, 30, 160, 30));
        assertEquals(EnumSet.of(Section.OTHER_CONTENT), sections(found));
        assertEquals(found.area, pane(found, Section.OTHER_CONTENT));
    }
}
