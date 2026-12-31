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

import androidx.fragment.app.Fragment;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.blockauthor.FeedVisibility;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.detail.ui.DetailPageFragment;
import com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatRootFragment;
import com.ss.android.ugc.aweme.inbox.v2.InboxFragmentV2;
import com.ss.android.ugc.aweme.live.LivePlayActivity;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.aweme.search.pages.core.ui.fragment.SearchRootFragment;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nMyProfileFragment;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nUserProfileFragment;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Which screen edit mode takes TikTok's for, and how it splits the ones without a video. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class OtherScreensTest {
    private static final Set<Section> FEED = EnumSet.of(Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.TOP_BAR,
            Section.BOTTOM_BAR, Section.VIDEO);
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private Activity activity;
    private ElementFinder found;
    private SectionBounds bounds;

    @After public void tearDown() {
        if (tikTok != null) tikTok.close();
        EditModeTestScreen.reset();
    }

    private void show(Class<? extends Activity> screen) {
        if (tikTok != null) tikTok.close();
        activity = EditModeTestScreen.show(screen).get();
        tikTok = new FakeTikTok(activity);
    }

    /** What edit mode finds, once it's checked that no outline touches another or the bar. */
    private Set<Section> read() {
        EditModeTestScreen.idle(50);
        found = new ElementFinder(activity);
        bounds = SectionBoundsTest.of(found);
        List<Rect> all = new ArrayList<>(bounds.outlines.values());
        all.add(bounds.bar);
        for (int i = 0; i < all.size(); i++) {
            for (int j = 0; j < i; j++) assertFalse(all.get(i) + " " + all.get(j), Rect.intersects(all.get(i), all.get(j)));
        }
        Set<Section> sections = EnumSet.noneOf(Section.class);
        for (SectionBounds.Part part : found.all()) {
            sections.add(part.section);
            Rect outline = bounds.outlines.get(part.section);
            assertTrue(part.section + " " + outline, outline == null || part.pane.contains(outline));
        }
        return sections;
    }

    private Rect outline(Section section) {
        return bounds.outlines.get(section);
    }

    private Rect wanted(Section section) {
        for (SectionBounds.Part part : found.all()) if (part.section == section) return part.wanted;
        return null;
    }

    @Test public void aProfileIsItsHeaderAndItsVideos() {
        show(MainActivity.class);
        tikTok.profile(new I18nMyProfileFragment(activity), 360, 780, 380, true);
        tikTok.tabs(360, 780, "PROFILE");
        assertEquals(EnumSet.of(Section.BOTTOM_BAR, Section.PROFILE_HEADER, Section.PROFILE_VIDEOS), read());
        assertEquals(new Rect(0, found.area.top, 360, FakeTikTok.HEAD + 380), wanted(Section.PROFILE_HEADER));
        assertEquals("The bar goes under the photo, off the buttons at the top", FakeTikTok.HEAD + 96 + SectionBounds.GAP_DP, bounds.bar.top);
        assertTrue("The outline goes around the part with the most in it", outline(Section.PROFILE_HEADER).contains(180, 120));
        assertTrue(outline(Section.PROFILE_VIDEOS).contains(180, 600));
        assertFalse("The tabs lie over the videos", outline(Section.PROFILE_VIDEOS).contains(180, 740));
        assertEquals(1, found.views.get(Element.PROFILE_VIEWS).size());
        assertEquals(1, found.views.get(Element.ADD_FRIENDS).size());
        assertTrue(found.views.containsKey(Element.INBOX_TAB));
    }

    @Test public void aProfileWithNoVideosInSightIsAllHeader() {
        for (boolean videos : new boolean[] {true, false}) {
            show(MainActivity.class);
            tikTok.profile(new I18nMyProfileFragment(activity), 360, 780, videos ? 640 : 380, videos);
            tikTok.tabs(360, 780, "PROFILE");
            assertEquals(EnumSet.of(Section.BOTTOM_BAR, Section.PROFILE_HEADER), read());
            assertTrue(outline(Section.PROFILE_HEADER).contains(180, 700));
            assertTrue("More settings has them", found.panes.containsKey(Section.PROFILE_VIDEOS));
        }
    }

    @Test @Config(qualifiers = "w780dp-h360dp-mdpi") public void aProfileOnItsSideIsAllHeaderUntilItScrolls() {
        show(MainActivity.class);
        FrameLayout page = tikTok.profile(new I18nMyProfileFragment(activity), 780, 360, 380, true);
        assertEquals(EnumSet.of(Section.PROFILE_HEADER), read());
        page.getChildAt(0).setScrollY(340);
        assertEquals(EnumSet.of(Section.PROFILE_HEADER, Section.PROFILE_VIDEOS), read());
        assertTrue(outline(Section.PROFILE_VIDEOS).contains(390, 300));
    }

    @Test public void aNewPageUnderATabIsKnownByTheTab() {
        show(MainActivity.class);
        tikTok.profile(new Fragment(activity), 360, 780, 380, true);
        tikTok.tabs(360, 780, "PROFILE");
        assertEquals(EnumSet.of(Section.BOTTOM_BAR, Section.PROFILE_HEADER, Section.PROFILE_VIDEOS), read());

        show(MainActivity.class);
        tikTok.inbox(new Fragment(activity), 360, 780);
        tikTok.tabs(360, 780, "INBOX");
        assertEquals(EnumSet.of(Section.BOTTOM_BAR, Section.INBOX_TOP, Section.INBOX_STORIES, Section.INBOX_MESSAGES), read());
    }

    @Test public void aCreatorsProfileASwipeAwayFromTheirVideoIsAProfile() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        for (int i = 0; i < tikTok.window.getChildCount(); i++) tikTok.window.getChildAt(i).setTranslationX(-360);
        tikTok.profile(new I18nUserProfileFragment(activity), 360, 780, 380, true);
        assertEquals(EnumSet.of(Section.PROFILE_HEADER, Section.PROFILE_VIDEOS), read());

        show(DetailActivity.class);
        tikTok.profile(new I18nUserProfileFragment(activity), 360, 780, 380, true);
        assertEquals(EnumSet.of(Section.PROFILE_HEADER, Section.PROFILE_VIDEOS), read());
    }

    @Test public void aVideoOpenedOverAProfileIsAVideo() {
        show(MainActivity.class);
        tikTok.profile(new I18nMyProfileFragment(activity), 360, 780, 380, true);
        tikTok.tabs(360, 780, "PROFILE").setVisibility(View.GONE);
        FrameLayout page = FakeTikTok.page(FakeTikTok.add(tikTok.window, tikTok.box(), View.NO_ID, 0, 0, 360, 780),
                new DetailPageFragment(activity));
        tikTok.fill(page, 360, 780);
        assertEquals(EnumSet.of(Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.VIDEO), read());
    }

    @Test public void aPageWithNextToNothingOnItIsntInFront() {
        show(MainActivity.class);
        tikTok.profile(new I18nMyProfileFragment(activity), 360, 780, 380, true);
        FrameLayout over = FakeTikTok.page(FakeTikTok.add(tikTok.window, tikTok.box(), View.NO_ID, 0, 0, 360, 780),
                new DetailPageFragment(activity));
        FakeTikTok.add(over, tikTok.picture(), View.NO_ID, 280, 600, 60, 60);
        assertEquals(EnumSet.of(Section.PROFILE_HEADER, Section.PROFILE_VIDEOS), read());
    }

    @Test public void theInboxHasItsStoriesUnderItsBar() {
        show(MainActivity.class);
        FrameLayout page = tikTok.inbox(new InboxFragmentV2(activity), 360, 780);
        tikTok.tabs(360, 780, "INBOX");
        assertEquals(EnumSet.of(Section.BOTTOM_BAR, Section.INBOX_TOP, Section.INBOX_STORIES, Section.INBOX_MESSAGES), read());
        assertEquals(FakeTikTok.HEAD, wanted(Section.INBOX_TOP).bottom);
        assertTrue(outline(Section.INBOX_STORIES).contains(180, 120));
        assertFalse("The bar covers none of it", SectionBoundsTest.touches(bounds.bar, found.elements.drawn()));
        assertTrue(outline(Section.INBOX_MESSAGES).contains(180, 600));
        assertTrue(found.views.containsKey(Element.ADD_PEOPLE) && found.views.containsKey(Element.INBOX_SEARCH));
        assertFalse(found.views.containsKey(Element.ACTIVITY_STATUS));

        ((ViewGroup) page.getChildAt(page.getChildCount() - 1)).getChildAt(0).setVisibility(View.GONE);
        assertEquals(EnumSet.of(Section.BOTTOM_BAR, Section.INBOX_TOP, Section.INBOX_MESSAGES), read());
        assertTrue("A hidden tray can come back", found.panes.containsKey(Section.INBOX_STORIES));
    }

    @Test public void aChatIsItsBarItsMessagesAndTheBox() {
        show(MainActivity.class);
        tikTok.tabs(360, 780, "INBOX").setVisibility(View.GONE);
        tikTok.listPage(new ChatRootFragment(activity), 360, 780, 80, 56);
        assertEquals(EnumSet.of(Section.CHAT_TOP, Section.CHAT_MESSAGES, Section.CHAT_BOX), read());
        assertEquals(new Rect(0, found.area.top, 360, 80), wanted(Section.CHAT_TOP));
        assertEquals(new Rect(0, 724, 360, 780), wanted(Section.CHAT_BOX));
    }

    @Test public void searchIsItsBarAndTheResults() {
        show(MainActivity.class);
        tikTok.listPage(new SearchRootFragment(activity), 360, 780, 120, 0);
        assertEquals(EnumSet.of(Section.SEARCH_TOP, Section.SEARCH_RESULTS), read());
        assertEquals(120, wanted(Section.SEARCH_TOP).bottom);
        assertTrue(outline(Section.SEARCH_RESULTS).contains(180, 760));
    }

    @Test public void aLiveRoomIsOneSection() {
        show(LivePlayActivity.class);
        tikTok.listPage(new Fragment(activity), 360, 780, 480, 56);
        assertEquals(EnumSet.of(Section.LIVE_ROOM), read());
        assertNull(wanted(Section.LIVE_ROOM));
        assertEquals(found.area, found.panes.get(Section.LIVE_ROOM));
    }

    @Test public void aStoryIsAVideoWithoutTheFeedsPartsUnderIt() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        assertEquals(FEED, read());
        FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.id(FeedVisibility.class, "STORY_PAGER_RESOURCE_NAME"), 0, 0, 360, 780);
        assertEquals(EnumSet.of(Section.VIDEO), read());
        assertFalse(found.views.containsKey(Element.LIKE));
    }

    @Test public void theFriendsTabHasAFeedToo() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        tikTok.pick("FRIENDS");
        assertEquals(FEED, read());
        tikTok.comments(0, 230, 360, 550, 12);
        assertTrue("Also under its comments", read().contains(Section.VIDEO));
        tikTok.pick("PROFILE");
        tikTok.window.getChildAt(0).setVisibility(View.GONE);
        assertFalse(read().contains(Section.VIDEO));
    }

    @Test public void theFeedsBarsStayAroundATabWithoutVideos() {
        show(MainActivity.class);
        tikTok.feed(360, 780);
        assertEquals(FEED, read());
        tikTok.window.getChildAt(0).setTranslationX(-360);
        View explore = tikTok.listPage(new Fragment(activity), 360, 780, 130, 48);
        tikTok.window.removeView(explore);
        tikTok.window.addView(explore, 0);
        assertEquals(EnumSet.of(Section.TOP_BAR, Section.BOTTOM_BAR, Section.OTHER_TOP, Section.OTHER_CONTENT), read());
        assertEquals("The tab's own row starts where the feed's ends", wanted(Section.TOP_BAR).bottom, wanted(Section.OTHER_TOP).top);
        assertTrue(found.views.containsKey(Element.TABS) && found.views.containsKey(Element.HOME_TAB));
        assertTrue(outline(Section.OTHER_CONTENT).contains(180, 600));

        ((ViewGroup) explore).removeViewAt(1);
        assertEquals("No list", EnumSet.of(Section.TOP_BAR, Section.BOTTOM_BAR, Section.OTHER_CONTENT), read());
        assertTrue("The bar covers no tab", bounds.bar.top >= wanted(Section.TOP_BAR).bottom);
    }

    @Test public void theOneInFrontOfTwoListsIsTheOne() {
        show(MainActivity.class);
        tikTok.listPage(new Fragment(activity), 360, 780, 200, 100);
        tikTok.listPage(new SearchRootFragment(activity), 360, 780, 100, 200);
        read();
        assertEquals(100, wanted(Section.SEARCH_TOP).bottom);
    }

    @Test public void pagesAreReadInnermostFirst() {
        show(MainActivity.class);
        FrameLayout page = tikTok.profile(new I18nMyProfileFragment(activity), 360, 780, 200, true);
        EditModeTestScreen.idle(50);
        List<String> pages = Pages.inFront(activity.getWindow().getDecorView(), new Rect(0, 0, 360, 780));
        assertEquals(2, pages.size());
        assertTrue(pages.toString(), pages.get(0).endsWith("AwemeListFragmentImpl") && pages.get(1).endsWith("I18nMyProfileFragment"));
        assertTrue(Pages.areIn(page));
        assertEquals(Collections.emptyList(), Pages.inFront(tikTok.box(), new Rect(0, 0, 360, 780)));
        assertNull(Pages.of(tikTok.text("No page")));
    }
}
