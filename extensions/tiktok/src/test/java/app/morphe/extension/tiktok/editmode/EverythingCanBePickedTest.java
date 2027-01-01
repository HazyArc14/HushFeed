/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.PickerTest.choose;
import static app.morphe.extension.tiktok.editmode.PickerTest.offered;
import static app.morphe.extension.tiktok.editmode.PickerTest.picker;
import static app.morphe.extension.tiktok.editmode.PickerTest.tap;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.report;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.titles;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.window;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.fragment.app.Fragment;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.blockauthor.FeedVisibility;
import app.morphe.extension.tiktok.settings.Settings;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatRootFragment;
import com.ss.android.ugc.aweme.inbox.v2.InboxFragmentV2;
import com.ss.android.ugc.aweme.live.LivePlayActivity;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.aweme.search.pages.core.ui.fragment.SearchRootFragment;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nMyProfileFragment;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nUserProfileFragment;
import com.ss.android.ugc.profile.business.ur.following.ui.FollowRelationTabActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The requirement as a test: whatever can be tapped on any screen can be picked, and leads somewhere. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("deprecation")
public class EverythingCanBePickedTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        TikTokLabels.source = new FakeLabels();
        new Instrumentation().setInTouchMode(true);
    }

    @After public void tearDown() throws Exception {
        if (tikTok != null) tikTok.close();
        EditModeTestScreen.reset();
        settle();
        TikTokLabels.source = TikTokLabels.ASSETS;
    }

    /** A TikTok screen, and what builds it. */
    private interface Layout {
        void in(FakeTikTok tikTok);
    }

    private static boolean isIn(View view, View other) {
        for (ViewParent at = view.getParent(); at instanceof View; at = at.getParent()) if (at == other) return true;
        return view == other;
    }

    /** Whether choosing {@code pick} is about {@code view}: that view itself, or the element edit mode knows it's a part of. */
    private static boolean isAbout(Pick pick, View view) {
        if (pick.element == null) return false;
        if (pick.element.view == view) return true;
        if (pick.element.known == null) return false;
        for (View part : EditModeWindow.shown().found.allOf(pick.element.known)) if (isIn(view, part)) return true;
        return false;
    }

    /** Everything in sight that TikTok listens to, without what an opaque page lies over. */
    private static List<View> tappable(View root, List<View> found) {
        Rect at = new Rect();
        if (!root.isShown() || !root.getGlobalVisibleRect(at)) return found;
        if (root.getBackground() != null && root.getBackground().getOpacity() == PixelFormat.OPAQUE) {
            for (Iterator<View> each = found.iterator(); each.hasNext(); ) if (at.contains(at(each.next()))) each.remove();
        }
        if (root.isClickable()) found.add(root);
        if (!(root instanceof ViewGroup)) return found;
        for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) tappable(((ViewGroup) root).getChildAt(i), found);
        return found;
    }

    /** The last thing drawn at a point, or null when there's none. */
    private static View topAt(View root, int x, int y) {
        Rect at = new Rect();
        if (!root.isShown() || !root.getGlobalVisibleRect(at) || !at.contains(x, y)) return null;
        if (!(root instanceof ViewGroup)) return ElementFinder.draws(root) ? root : null;
        ViewGroup group = (ViewGroup) root;
        View top = null;
        for (int i = group.getChildCount() - 1; i >= 0 && top == null; i--) top = topAt(group.getChildAt(i), x, y);
        return top;
    }

    private void everythingCanBePicked(String name, Class<? extends Activity> screen, Layout layout) throws Exception {
        tikTok = new FakeTikTok(EditModeTestScreen.show(screen).get());
        layout.in(tikTok);
        tikTok.listenToAll();
        PickerTest.openPicker(tikTok);
        List<View> views = tappable(tikTok.window, new ArrayList<>());
        assertTrue(name + " has " + views.size(), views.size() >= 5);
        for (View view : views) {
            Rect at = at(view);
            String what = name + ": " + view + " at " + at;
            tap(at.centerX(), at.centerY());
            assertNotNull(what, picker().list);
            Pick chosen = null;
            for (Pick pick : picker().list.picks) if (chosen == null && isAbout(pick, view)) chosen = pick;
            assertNotNull(what + " in " + offered(), chosen);
            View top = topAt(tikTok.window, at.centerX(), at.centerY());
            if (top == null || isIn(top, view)) assertEquals(what + " in " + offered(), 0, picker().list.picks.indexOf(chosen));

            choose(chosen);
            assertNotNull(what, sheet());
            if (chosen.settings == 0) assertNotNull(what, report());
            else assertTrue(what, rows().getView().isShown() && !titles().isEmpty());
            EditModeWindow.shown().getDialog().onBackPressed();
            EditModeTestScreen.idle(50);
            assertNull(what, sheet());
        }
        EditMode.close();
        tikTok.close();
        EditModeTestScreen.idle(50);
    }

    @Test public void everythingInTheFeedCanBePicked() throws Exception {
        everythingCanBePicked("feed", MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            tikTok.tako(cell, 305, 288);
            tikTok.autoScroll(316, 76);
            tikTok.searchIcon(312, 24);
            tikTok.tag(cell, "Recap", 12, 90);
            tikTok.captions(cell, "Hello", 440);
            tikTok.progressBar(714);
            tikTok.fullScreen(cell, 125, 500);
            tikTok.blockButton(Settings.BLOCK_AUTHOR_BUTTON);
        });
        everythingCanBePicked("feed with the actions on the left", MainActivity.class, tikTok -> {
            FrameLayout cell = tikTok.feed(360, 780);
            tikTok.moveActionsToTheLeft(cell);
            tikTok.tako(cell, 25, 288);
            tikTok.autoScroll(316, 76);
        });
    }

    @Test public void everythingOverAndBesideAVideoCanBePicked() throws Exception {
        everythingCanBePicked("comments", MainActivity.class, tikTok -> {
            tikTok.feed(360, 780);
            tikTok.comments(0, 230, 360, 550, 4).setBackgroundColor(Color.WHITE);
        });
        everythingCanBePicked("opened video", DetailActivity.class, tikTok -> {
            FrameLayout cell = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("CELL_ROOT_ID"), 0, 0, 360, 730);
            tikTok.fill(cell, 360, 730);
            FrameLayout bar = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("DETAIL_COMMENT_BAR_IDS"), 0, 0, 360, 780);
            FakeTikTok.add(bar, tikTok.text("Add comment..."), View.NO_ID, 0, 731, 360, 49);
            FrameLayout top = FakeTikTok.add(tikTok.window, tikTok.box(), tikTok.feedId("TOP_SEARCH_BAR_IDS"), 0, 24, 360, 52);
            FakeTikTok.add(top, tikTok.picture(), tikTok.feedId("DETAIL_BACK_BUTTON_IDS"), 0, 2, 48, 48);
            FakeTikTok.add(top, tikTok.text("Find related content"), tikTok.feedId("DETAIL_SEARCH_BOX_IDS"), 48, 6, 300, 40);
        });
        everythingCanBePicked("story", MainActivity.class, tikTok -> {
            tikTok.feed(360, 780);
            FrameLayout story = FakeTikTok.add(tikTok.window, tikTok.box(),
                    tikTok.id(FeedVisibility.class, "STORY_PAGER_RESOURCE_NAME"), 0, 0, 360, 780);
            story.setBackgroundColor(Color.BLACK);
            for (int i = 0; i < 5; i++) FakeTikTok.add(story, tikTok.picture(), View.NO_ID, 300, 100 + i * 80, 48, 48);
        });
    }

    @Test public void everythingOnAProfileAndInTheInboxCanBePicked() throws Exception {
        everythingCanBePicked("own profile", MainActivity.class, tikTok -> {
            tikTok.bindProfile(tikTok.profile(new I18nMyProfileFragment(tikTok.activity), 360, 780, 380, true));
            tikTok.tabs(360, 780, "PROFILE");
        });
        everythingCanBePicked("profile", MainActivity.class, tikTok ->
                tikTok.profile(new I18nUserProfileFragment(tikTok.activity), 360, 780, 380, true));
        everythingCanBePicked("inbox", MainActivity.class, tikTok -> {
            tikTok.bindInbox(tikTok.inbox(new InboxFragmentV2(tikTok.activity), 360, 780),
                    "Activity", "New followers", "Message requests", "Archive");
            tikTok.tabs(360, 780, "INBOX");
        });
    }

    @Test public void everythingOnTheOtherScreensCanBePicked() throws Exception {
        everythingCanBePicked("chat", MainActivity.class, tikTok ->
                tikTok.listPage(new ChatRootFragment(tikTok.activity), 360, 780, 80, 56));
        everythingCanBePicked("search", MainActivity.class, tikTok ->
                tikTok.listPage(new SearchRootFragment(tikTok.activity), 360, 780, 120, 0));
        everythingCanBePicked("LIVE", LivePlayActivity.class, tikTok ->
                tikTok.bindLive(tikTok.listPage(new Fragment(tikTok.activity), 360, 780, 480, 56)));
        everythingCanBePicked("Explore", MainActivity.class, tikTok -> {
            tikTok.feed(360, 780);
            tikTok.window.getChildAt(0).setTranslationX(-360);
            View explore = tikTok.listPage(new Fragment(tikTok.activity), 360, 780, 130, 48);
            tikTok.window.removeView(explore);
            tikTok.window.addView(explore, 0);
        });
        everythingCanBePicked("a page nobody planned for", FollowRelationTabActivity.class, tikTok ->
                tikTok.listPage(new Object(), 360, 780, 100, 60));
    }
}
