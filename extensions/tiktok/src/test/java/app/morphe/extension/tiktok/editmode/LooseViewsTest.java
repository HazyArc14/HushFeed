/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;

import com.ss.android.ugc.aweme.feed.TagTap;
import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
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
import java.util.Set;

/** What edit mode finds in a section besides the elements it has settings for. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class LooseViewsTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private FrameLayout cell;

    @Before public void setUp() {
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        cell = tikTok.feed(360, 780);
    }

    @After public void tearDown() {
        tikTok.close();
        EditModeTestScreen.reset();
    }

    private List<LooseElement> find(Section section, Element... withoutSettings) {
        EditModeTestScreen.idle(50);
        ElementFinder found = new ElementFinder(tikTok.activity);
        SectionBounds bounds = new SectionBounds(found.edges, found.rest, 48, SectionBounds.GAP_DP, SectionBounds.LEAST_DP);
        Set<Element> offered = EnumSet.allOf(Element.class);
        offered.removeAll(Arrays.asList(withoutSettings));
        return LooseViews.find(found, section, bounds.outlines, offered);
    }

    private static List<View> views(List<LooseElement> elements) {
        List<View> views = new ArrayList<>();
        for (LooseElement element : elements) views.add(element.view);
        return views;
    }

    private <V extends View> V add(V view, int id, int left, int top, int width, int height) {
        return FakeTikTok.add(cell, view, id, left, top, width, height);
    }

    private <V extends View> V tappable(V view) {
        view.setOnClickListener(new TagTap());
        return view;
    }

    @Test public void aFeedWithNothingButWhatHasSettingsHasNone() {
        for (Section section : new Section[] {Section.VIDEO, Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.TOP_BAR}) {
            assertEquals(section.name(), Collections.emptyList(), views(find(section)));
        }
    }

    @Test public void aTagOnTheVideoIsFoundWithWhatIsInIt() {
        View tag = tikTok.tag(cell, "LIVE event", 12, 500);

        List<LooseElement> found = find(Section.VIDEO);
        assertEquals(Collections.singletonList(tag), views(found));
        assertEquals("the tag and not its parts, which show what's on it", 2, found.get(0).leaves.size());
        assertEquals(Collections.emptyList(), views(find(Section.VIDEO_INFO)));
    }

    @Test public void anElementGoesToTheOutlineItsMiddleIsIn() {
        View tag = tikTok.tag(cell, "Playlist", 140, 600);

        assertEquals(Collections.singletonList(tag), views(find(Section.VIDEO_INFO)));
        assertEquals(Collections.emptyList(), views(find(Section.VIDEO)));
    }

    @Test public void whatHushfeedPutOnTheScreenIsLeftOut() {
        add(tikTok.text("0:12"), View.NO_ID, 12, 200, 60, 30).setTag("hushfeed_time_left");
        add(tikTok.text("Save"), View.NO_ID, 12, 240, 60, 30).setTag("morphe_save_media");
        add(tikTok.text("Block"), View.NO_ID, 12, 280, 60, 30).setOnClickListener(tapped -> { });
        add(new FakeTikTok.Scrolling(tikTok.activity), View.NO_ID, 12, 320, 200, 100).addView(tikTok.text("One of ours"));
        View theirs = add(tappable(tikTok.text("Theirs")), View.NO_ID, 12, 440, 60, 30);

        assertEquals(Collections.singletonList(theirs), views(find(Section.VIDEO)));
    }

    @Test public void aTikTokButtonHushfeedListensToIsStillTikToks() {
        View theirs = add(tikTok.text("Shop"), 0x7f0b0901, 12, 280, 60, 30);
        theirs.setOnClickListener(tapped -> { });

        assertEquals(Collections.singletonList(theirs), views(find(Section.VIDEO)));
    }

    @Test public void smallThingsAndWhatCoversTheSectionAreLeftOut() {
        add(tikTok.picture(), View.NO_ID, 12, 200, 15, 40);
        add(tappable(tikTok.picture()), View.NO_ID, 0, 0, 360, 732);

        assertEquals(Collections.emptyList(), views(find(Section.VIDEO)));
    }

    @Test public void textInATappableAreaAsLargeAsTheSectionStandsForItself() {
        FrameLayout touches = add(tappable(tikTok.box()), View.NO_ID, 0, 0, 360, 732);
        View sticker = FakeTikTok.add(touches, tikTok.text("What do you think?"), View.NO_ID, 40, 300, 200, 60);

        assertEquals(Collections.singletonList(sticker), views(find(Section.VIDEO)));
    }

    @Test public void theRowsOfAListShowOnce() {
        FrameLayout panel = tikTok.comments(0, 240, 360, 540, 5);
        FrameLayout rows = (FrameLayout) panel.findViewWithTag("rows");
        List<View> translate = new ArrayList<>();
        for (int i = 0; i < rows.getChildCount(); i++) {
            translate.add(FakeTikTok.add((FrameLayout) rows.getChildAt(i), tikTok.text("See translation"), 0x7f0b0902, 60, 44, 100, 24));
        }

        assertEquals(translate.subList(0, 1), views(find(Section.COMMENT_LIST)));
    }

    @Test public void onesThatCanBeTappedComeFirstAndThenAsTheyAreRead() {
        View text = add(tikTok.text("Paid partnership"), View.NO_ID, 12, 150, 120, 24);
        View right = tikTok.tag(cell, "Two", 160, 300), left = tikTok.tag(cell, "One", 12, 300), low = tikTok.tag(cell, "Three", 12, 400);
        assertEquals(Arrays.asList(left, right, low, text), views(find(Section.VIDEO)));

        tikTok.activity.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        assertEquals(Arrays.asList(right, left, low, text), views(find(Section.VIDEO)));
    }

    @Test public void aRowThatHoldsAnotherElementDoesntStandForIt() {
        FrameLayout row = (FrameLayout) cell.findViewById(tikTok.feedId("ANCHOR_IDS"));
        tappable(row);
        View badge = FakeTikTok.add(row, tikTok.text("Playlist"), View.NO_ID, 150, 90, 80, 24);

        assertEquals(Collections.singletonList(badge), views(find(Section.VIDEO_INFO)));
    }

    @Test public void aPageLyingOverAnotherHidesWhatsBehindIt() {
        tikTok.tag(cell, "Behind", 12, 300);
        FrameLayout cover = add(tikTok.box(), View.NO_ID, 0, 280, 280, 80);
        cover.setBackgroundColor(Color.BLACK);
        TextView front = FakeTikTok.add(cover, tikTok.text("In front"), View.NO_ID, 12, 20, 100, 24);
        assertEquals(Collections.singletonList(front), views(find(Section.VIDEO)));

        cover.setBackgroundColor(0x80000000);
        assertEquals("Seen through it", 2, find(Section.VIDEO).size());
    }

    @Test public void aDozenIsTheMost() {
        for (int i = 0; i < 20; i++) tikTok.tag(cell, "Tag " + i, 12, 90 + i * 30);

        assertEquals(12, find(Section.VIDEO).size());
    }

    @Test public void anElementWhosePatchIsMissingIsOfferedByTheNameEditModeHasForIt() {
        List<LooseElement> found = find(Section.VIDEO_ACTIONS, Element.LIKE, Element.COUNTS);

        assertEquals(2, found.size());
        assertEquals(cell.findViewById(tikTok.feedId("LIKE_BUTTON_IDS")), found.get(0).view);
        assertEquals(Element.LIKE, found.get(0).known);
        assertEquals("one of the four counts", Element.COUNTS, found.get(1).known);
        assertTrue(find(Section.VIDEO_INFO, Element.LIKE).isEmpty());
    }

    @Test public void aSectionThatLeftTheScreenHasNone() {
        tikTok.tag(cell, "LIVE event", 12, 500);

        assertEquals(Collections.emptyList(), find(Section.COMMENT_LIST));
        assertEquals(Collections.emptyList(), find(Section.PROFILE_HEADER));
    }
}
