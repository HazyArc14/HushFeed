/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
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
public class ScreenElementsTest {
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

    private List<ScreenElement> find(Section section, Element... withoutSettings) {
        EditModeTestScreen.idle(50);
        ElementFinder found = new ElementFinder(tikTok.activity);
        SectionBounds bounds = SectionBoundsTest.of(found);
        Set<Element> offered = EnumSet.allOf(Element.class);
        offered.removeAll(Arrays.asList(withoutSettings));
        found.elements.name(tikTok.activity, Collections.emptyMap());
        return found.elements.besides(tikTok.activity, section, bounds.outlines, offered);
    }

    private static List<View> views(List<ScreenElement> elements) {
        List<View> views = new ArrayList<>();
        for (ScreenElement element : elements) views.add(element.view);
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

        List<ScreenElement> found = find(Section.VIDEO);
        assertEquals(Collections.singletonList(tag), views(found));
        assertEquals("the tag and not its parts, which show what's on it", 2, found.get(0).leaves.size());
        assertEquals(Collections.emptyList(), views(find(Section.VIDEO_INFO)));
    }

    @Test public void anElementGoesToTheOutlineItsMiddleIsIn() {
        View tag = tikTok.tag(cell, "Playlist", 140, 600);

        assertEquals(Collections.singletonList(tag), views(find(Section.VIDEO_INFO)));
        assertEquals(Collections.emptyList(), views(find(Section.VIDEO)));
    }

    private static final class Ours extends FrameLayout {
        Ours(Context context) {
            super(context);
        }
    }

    @Test public void whatHushfeedPutOnTheScreenIsLeftOut() {
        add(tikTok.text("0:12"), View.NO_ID, 12, 200, 60, 30).setTag("hushfeed_time_left");
        add(tikTok.text("Save"), View.NO_ID, 12, 240, 60, 30).setTag("morphe_save_media");
        add(tikTok.text("Block"), View.NO_ID, 12, 280, 60, 30).setOnClickListener(tapped -> { });
        add(new Ours(tikTok.activity), View.NO_ID, 12, 320, 200, 100).addView(tikTok.text("One of ours"));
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

    private Rect wanted(Section section) {
        EditModeTestScreen.idle(50);
        for (SectionBounds.Part part : new ElementFinder(tikTok.activity).all()) if (part.section == section) return part.wanted;
        throw new AssertionError(section);
    }

    @Test public void aSmallButtonBesideASectionJoinsIt() {
        Rect alone = wanted(Section.VIDEO_ACTIONS);
        tikTok.tako(cell, 305, 288);
        Rect with = wanted(Section.VIDEO_ACTIONS);
        assertTrue(with.toString(), with.contains(305, 288, 341, 324));
        assertEquals("and nothing more", new Rect(alone.left, with.top, alone.right, alone.bottom), with);
        assertTrue(with.toString(), with.top >= 280);
    }

    @Test public void soDoesOneEditModeHasNoNameFor() {
        add(tappable(tikTok.picture()), View.NO_ID, 305, 280, 40, 40);
        assertTrue(wanted(Section.VIDEO_ACTIONS).contains(305, 280, 345, 320));
    }

    @Test public void whatsFurtherAwayLargerOrOnlyShownDoesnt() {
        Rect alone = wanted(Section.VIDEO_ACTIONS);
        View button = add(tappable(tikTok.picture()), View.NO_ID, 305, 250, 40, 40);
        assertEquals("further away", alone, wanted(Section.VIDEO_ACTIONS));
        cell.removeView(button);
        View card = add(tappable(tikTok.picture()), View.NO_ID, 200, 280, 150, 40);
        assertEquals("a card", alone, wanted(Section.VIDEO_ACTIONS));
        cell.removeView(card);
        add(tikTok.picture(), View.NO_ID, 305, 280, 40, 40);
        assertEquals("nothing a tap is about", alone, wanted(Section.VIDEO_ACTIONS));
    }

    @Test public void anOutlineDoesntGrowOverAnotherElement() {
        Rect alone = wanted(Section.VIDEO_ACTIONS);
        tikTok.tako(cell, 305, 288);
        View sticker = tikTok.tag(cell, "Poll", 200, 296);
        assertEquals("it would cut the sticker", alone, wanted(Section.VIDEO_ACTIONS));
        cell.removeView(sticker);
        assertTrue(wanted(Section.VIDEO_ACTIONS).top < 296);
    }

    @Test public void autoScrollJoinsTheBarAboveIt() {
        int bottom = wanted(Section.TOP_BAR).bottom;
        tikTok.autoScroll(316, 86);
        assertTrue(wanted(Section.TOP_BAR).contains(316, 86, 352, 122));
        tikTok.tag(cell, "Recap", 6, 100);
        assertEquals("the sticker beside it isn't one of the bar's", bottom, wanted(Section.TOP_BAR).bottom);
    }

    private List<Rect> drawn() {
        EditModeTestScreen.idle(50);
        return new ElementFinder(tikTok.activity).elements.drawn();
    }

    @Test public void onlyWhatShowsIsInTheWay() {
        List<Rect> before = drawn();
        add(new View(tikTok.activity), View.NO_ID, 0, 400, 360, 332).setBackgroundColor(0x80000000);
        add(tappable(tikTok.box()), View.NO_ID, 20, 200, 200, 200);
        assertEquals("a shade over the video, and a frame around nothing", before, drawn());

        tikTok.autoScroll(316, 86);
        assertTrue("its picture and not the frame", drawn().contains(new Rect(322, 92, 346, 116)));
        add(tikTok.box(), View.NO_ID, 20, 150, 100, 40).setBackgroundColor(Color.BLACK);
        assertTrue("a box that's painted", drawn().contains(new Rect(20, 150, 120, 190)));
    }

    private List<Rect> loose() {
        EditModeTestScreen.idle(50);
        for (SectionBounds.Part part : new ElementFinder(tikTok.activity).rest) if (part.section == Section.VIDEO) return part.elements;
        throw new AssertionError();
    }

    @Test public void theVideoGoesAroundWhatsInNoOtherSection() {
        assertEquals(Collections.emptyList(), loose());
        tikTok.tag(cell, "Recap", 6, 140);
        tikTok.tag(cell, "Playlist", 140, 600);
        assertEquals("and not what's in the video's info", Collections.singletonList(new Rect(6, 140, 126, 168)), loose());
        add(tappable(tikTok.picture()), View.NO_ID, 20, 250, 220, 100);
        assertEquals("nor what's too wide to go around", 1, loose().size());
    }

    @Test public void itGoesAroundAButtonThatOnlyTouchesTheActionsToo() {
        Rect block = new Rect();
        tikTok.blockButton(Settings.BLOCK_AUTHOR_BUTTON).getGlobalVisibleRect(block);
        for (SectionBounds.Part part : new ElementFinder(tikTok.activity).rest) {
            if (part.section == Section.VIDEO_ACTIONS) assertTrue("the line around them", Rect.intersects(part.wanted, block));
        }
        assertEquals(Collections.singletonList(block), loose());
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
        List<ScreenElement> found = find(Section.VIDEO_ACTIONS, Element.LIKE, Element.COUNTS);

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
