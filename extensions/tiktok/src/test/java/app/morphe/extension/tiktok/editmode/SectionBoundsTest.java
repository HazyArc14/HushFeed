/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.util.Size;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Outlines, names and a bar that keep off each other and off what's on the screen. One dp is one pixel. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SectionBoundsTest {
    private static final int GAP = 6, LEAST = 48, LINE = 4, SIDE = 8;
    /** About what the words take in English. */
    private static final SectionBounds.Sizes SIZES = new SectionBounds.Sizes() {
        @Override public List<Size> ofBar(int most) {
            Size stacked = new Size(Math.min(232, most), 96);
            return most < 312 ? Arrays.asList(stacked) : Arrays.asList(new Size(312, 48), stacked);
        }

        @Override public List<Size> ofName(Section section, int most) {
            int longest = 0;
            String[] words = section.name().split("_");
            for (String word : words) longest = Math.max(longest, word.length());
            Size wide = new Size(8 + 5 * section.name().length(), 19);
            Size narrow = new Size(Math.min(most, 8 + 5 * longest), 5 + 14 * words.length);
            return wide.getWidth() > most ? Arrays.asList(narrow) : Arrays.asList(wide, narrow);
        }
    };

    private final List<SectionBounds.Part> edges = new ArrayList<>(), rest = new ArrayList<>();
    private final List<Rect> shown = new ArrayList<>();
    private boolean fromRight;

    /** Edit mode's places on a screen that was read from views. */
    static SectionBounds of(ElementFinder found) {
        return new SectionBounds(found.edges, found.rest, found.elements.drawn(), SIZES, 1, false);
    }

    /** As in the picture of the feed with its buttons on the left, 411 dp wide. */
    @Test public void aFeedWithItsButtonsOnTheLeft() {
        Rect pane = new Rect(0, 43, 411, 944);
        topOfTheFeed(pane);
        SectionBounds.Part tabs = add(edges, Section.BOTTOM_BAR, pane, new Rect(0, 897, 411, 944));
        iconsAtTheBottom();
        SectionBounds.Part actions = add(rest, Section.VIDEO_ACTIONS, pane, new Rect(8, 437, 63, 505), new Rect(5, 524, 71, 585),
                new Rect(5, 600, 71, 661), new Rect(5, 676, 71, 737), new Rect(5, 752, 71, 814), new Rect(11, 834, 60, 881));
        // Tako
        actions.add(new Rect(25, 392, 61, 428), LINE);
        shown.addAll(actions.elements);
        SectionBounds.Part info = add(rest, Section.VIDEO_INFO, pane, new Rect(80, 792, 351, 881));
        shown.addAll(Arrays.asList(new Rect(80, 792, 245, 808), new Rect(80, 821, 346, 855), new Rect(80, 867, 351, 881)));
        Rect sticker = new Rect(6, 143, 66, 198);
        shown.add(sticker);
        addRest(Section.VIDEO, pane, sticker);

        SectionBounds bounds = place();
        assertEquals("Around Auto scroll too", new Rect(0, 43, 411, 137), bounds.outlines.get(Section.TOP_BAR));
        assertEquals("Beside the sticker", new Rect(72, 143, 384, 191), bounds.bar);
        assertEquals("Down to the name of the bar under it", new Rect(1, 388, 75, 884), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals("Off the buttons, and off the first letters of the caption",
                new Rect(76, 788, 355, 885), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(new Rect(0, 893, 411, 944), bounds.outlines.get(Section.BOTTOM_BAR));
        assertNoneCovered(bounds);
    }

    /** As in the picture with them on the right, with a line to search for and a progress bar over the tabs. */
    @Test public void aFeedWithItsButtonsOnTheRight() {
        Rect pane = new Rect(0, 43, 411, 944);
        topOfTheFeed(pane);
        add(edges, Section.BOTTOM_BAR, pane, new Rect(0, 860, 411, 895), new Rect(0, 897, 411, 944));
        shown.addAll(Arrays.asList(new Rect(13, 872, 201, 885), new Rect(392, 872, 398, 884), new Rect(12, 893, 399, 898)));
        iconsAtTheBottom();
        SectionBounds.Part actions = add(rest, Section.VIDEO_ACTIONS, pane, new Rect(347, 399, 402, 467), new Rect(340, 488, 406, 549),
                new Rect(340, 564, 406, 625), new Rect(340, 640, 406, 701), new Rect(340, 716, 406, 778), new Rect(350, 797, 399, 844));
        actions.add(new Rect(364, 355, 399, 390), LINE);
        shown.addAll(actions.elements);
        add(rest, Section.VIDEO_INFO, pane, new Rect(16, 753, 282, 844));
        shown.addAll(Arrays.asList(new Rect(16, 756, 198, 770), new Rect(16, 785, 211, 816), new Rect(16, 830, 276, 844)));
        addRest(Section.VIDEO, pane);

        SectionBounds bounds = place();
        assertEquals(new Rect(0, 43, 411, 137), bounds.outlines.get(Section.TOP_BAR));
        assertEquals(new Rect(49, 143, 361, 191), bounds.bar);
        assertEquals(new Rect(336, 351, 410, 848), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(12, 749, 286, 848), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(new Rect(0, 856, 411, 944), bounds.outlines.get(Section.BOTTOM_BAR));
        assertNoneCovered(bounds);
    }

    @Test public void aPhoneHeldUprightHasEverySection() {
        SectionBounds bounds = phone();
        assertEquals(new Rect(0, 24, 360, 76), bounds.outlines.get(Section.TOP_BAR));
        assertEquals("Under the name of the bar above it", new Rect(24, 86, 336, 134), bounds.bar);
        assertEquals(new Rect(0, 724, 360, 776), bounds.outlines.get(Section.BOTTOM_BAR));
        assertEquals(new Rect(290, 320, 354, 690), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(12, 600, 284, 722), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(new Rect(0, 140, 284, 578), bounds.outlines.get(Section.VIDEO));
        assertNoneCovered(bounds);
    }

    @Test public void rightToLeftMirrorsAllOfIt() {
        SectionBounds english = phone();
        clear();
        fromRight = true;
        SectionBounds arabic = phone();
        assertEquals(mirrored(english.bar), arabic.bar);
        assertEquals(english.outlines.keySet(), arabic.outlines.keySet());
        for (Section section : english.outlines.keySet()) {
            assertEquals(mirrored(english.outlines.get(section)), arabic.outlines.get(section));
            assertEquals(mirrored(english.names.get(section)), arabic.names.get(section));
        }
    }

    private static Rect mirrored(Rect rect) {
        return new Rect(360 - rect.right, rect.top, 360 - rect.left, rect.bottom);
    }

    @Test public void buttonsInARowUnderTheVideoStayWhole() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        show(rest, Section.VIDEO_ACTIONS, pane, new Rect(10, 644, 60, 704), new Rect(100, 644, 150, 704),
                new Rect(190, 644, 240, 704), new Rect(290, 644, 350, 704));
        show(rest, Section.VIDEO_INFO, pane, new Rect(16, 524, 344, 628));
        addRest(Section.VIDEO, pane);
        SectionBounds bounds = place();
        assertEquals(new Rect(6, 640, 354, 708), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(12, 520, 348, 632), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(360, bounds.outlines.get(Section.VIDEO).width());
    }

    @Test public void buttonsInsideTheBottomBarLoseTheirOutline() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(200, 728, 360, 776));
        addRest(Section.VIDEO, pane);
        SectionBounds bounds = place();
        assertNull("The bottom bar has all of that place", bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertTrue(bounds.outlines.containsKey(Section.VIDEO));
    }

    @Test public void hiddenButtonsLeaveTheirPlaceToTheVideo() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        show(rest, Section.VIDEO_INFO, pane, new Rect(16, 604, 326, 718));
        addRest(Section.VIDEO, pane);
        SectionBounds bounds = place();
        assertFalse(bounds.outlines.containsKey(Section.VIDEO_ACTIONS));
        assertEquals("Down to the name of what's under it", new Rect(0, 140, 360, 578), bounds.outlines.get(Section.VIDEO));
    }

    @Test public void aPhoneOnItsSideFitsThemAll() {
        Rect pane = new Rect(24, 0, 776, 340);
        bars(pane);
        show(rest, Section.VIDEO_ACTIONS, pane, new Rect(704, 60, 760, 280));
        show(rest, Section.VIDEO_INFO, pane, new Rect(40, 204, 496, 276));
        addRest(Section.VIDEO, pane);
        assertEquals(5, place().outlines.size());
    }

    @Test public void commentsBesideTheVideoHaveTheirOwnOutlines() {
        for (boolean right : new boolean[] {true, false}) {
            clear();
            Rect feed = right ? new Rect(0, 24, 480, 776) : new Rect(370, 24, 850, 776);
            bars(feed);
            show(rest, Section.VIDEO_ACTIONS, feed, new Rect(feed.right - 66, 324, feed.right - 10, 686));
            show(rest, Section.VIDEO_INFO, feed, new Rect(feed.left + 16, 604, feed.right - 84, 718));
            addRest(Section.VIDEO, feed);
            comments(right ? new Rect(486, 24, 850, 776) : new Rect(0, 24, 364, 776));
            SectionBounds bounds = place();
            assertEquals(8, bounds.outlines.size());
            assertTrue("The bar goes over the video", feed.contains(bounds.bar));
        }
    }

    @Test public void commentsOverTheVideoLeaveItWhatIsStillVisible() {
        Rect feed = new Rect(0, 24, 360, 240);
        add(edges, Section.TOP_BAR, feed, new Rect(0, 24, 360, 72));
        shown.add(new Rect(90, 40, 270, 56));
        add(rest, Section.VIDEO_ACTIONS, feed, new Rect(294, 324, 350, 686));
        addRest(Section.VIDEO, feed);
        comments(new Rect(0, 246, 360, 776));
        SectionBounds bounds = place();
        assertNull("The comments cover the buttons", bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(0, 136, 360, 240), bounds.outlines.get(Section.VIDEO));
        assertEquals(5, bounds.outlines.size());
    }

    @Test public void theEdgesGetWhatTheBarLeavesWhereThereIsLittleHeight() {
        Rect pane = new Rect(0, 0, 640, 150);
        bars(pane);
        addRest(Section.VIDEO, pane);
        SectionBounds bounds = place();
        assertEquals(48, bounds.bar.height());
        assertNoneCovered(bounds);
        assertTrue(bounds.outlines.containsKey(Section.BOTTOM_BAR));
    }

    @Test public void theBarFindsTheOneStripThatsFree() {
        Rect pane = new Rect(0, 0, 360, 700);
        for (int top = 0; top < 700; top += 40) if (top != 400 && top != 440) shown.add(new Rect(20, top, 340, top + 38));
        addRest(Section.INBOX_MESSAGES, pane);
        assertEquals(new Rect(24, 404, 336, 452), place().bar);
    }

    @Test public void aFreeStripInASectionIsNearerTheTopThanOneUnderIt() {
        Rect pane = new Rect(0, 0, 360, 700);
        show(rest, Section.PROFILE_HEADER, pane, new Rect(130, 10, 230, 110), new Rect(20, 200, 340, 300));
        addRest(Section.PROFILE_VIDEOS, pane);
        SectionBounds bounds = place();
        assertEquals(new Rect(24, 116, 336, 164), bounds.bar);
        assertTrue(bounds.outlines.get(Section.PROFILE_HEADER).contains(20, 200, 340, 300)
                || bounds.outlines.get(Section.PROFILE_HEADER).contains(130, 10, 230, 110));
    }

    @Test public void theBarGoesToTheSideBeforeItGoesDown() {
        Rect pane = new Rect(0, 0, 844, 390);
        shown.add(new Rect(400, 0, 450, 10));
        addRest(Section.VIDEO, pane);
        assertEquals(new Rect(82, 0, 394, 48), place().bar);
    }

    @Test public void theBarStacksItsWordsWhereThatEndsHigher() {
        Rect pane = new Rect(0, 0, 360, 700);
        shown.add(new Rect(250, 0, 350, 200));
        addRest(Section.VIDEO, pane);
        assertEquals(new Rect(12, 0, 244, 96), place().bar);
        clear();
        shown.add(new Rect(250, 0, 350, 30));
        addRest(Section.VIDEO, pane);
        assertEquals("One row right under it ends higher", new Rect(24, 36, 336, 84), place().bar);
    }

    @Test public void withNoPlaceFreeTheBarCoversTheLeast() {
        Rect pane = new Rect(0, 0, 360, 700);
        for (int left = 10; left < 350; left += 70) shown.add(new Rect(left, 10, left + 40, 50));
        for (int top = 60; top < 700; top += 162) for (int left = 0; left < 360; left += 121) {
            shown.add(new Rect(left, top, left + 119, top + 160));
        }
        addRest(Section.PROFILE_VIDEOS, pane);
        Rect bar = place().bar;
        assertTrue("Over a row of videos and none of the buttons: " + bar, bar.top >= 50 && bar.bottom <= 220);
    }

    @Test public void aSmallSectionGrowsIntoFreeSpace() {
        Rect pane = new Rect(0, 0, 360, 700);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(334, 304, 350, 496));
        addRest(Section.VIDEO, pane);
        assertEquals(new Rect(312, 300, 360, 500), place().outlines.get(Section.VIDEO_ACTIONS));
    }

    @Test public void twoCloseSectionsShareWhatsBetweenThem() {
        for (int between = 0; between < 20; between++) {
            for (boolean across : new boolean[] {true, false}) {
                clear();
                Rect pane = new Rect(0, 0, 500, 900), first = new Rect(20, 300, 120, 400);
                Rect other = new Rect(first);
                other.offset(across ? 100 + between : 0, across ? 0 : 100 + between);
                show(rest, Section.VIDEO_ACTIONS, pane, first);
                show(rest, Section.VIDEO_INFO, pane, other);
                addRest(Section.VIDEO, pane);
                SectionBounds bounds = place();
                Rect one = bounds.outlines.get(Section.VIDEO_ACTIONS), two = bounds.outlines.get(Section.VIDEO_INFO);
                String places = between + " between: " + one + " " + two;
                assertTrue(places, one.contains(first) && two.contains(other));
                int left = across ? two.left - one.right : two.top - one.bottom;
                assertTrue(places, left >= Math.min(between, 1) && left >= Math.min(GAP, between - 2 * LINE));
            }
        }
    }

    @Test public void anElementUnderAnotherSectionIsLeftOutWhole() {
        Rect pane = new Rect(0, 0, 360, 700);
        show(rest, Section.VIDEO_ACTIONS, pane, new Rect(290, 300, 350, 600));
        show(rest, Section.VIDEO_INFO, pane, new Rect(16, 420, 200, 470), new Rect(16, 480, 320, 520), new Rect(16, 530, 200, 590));
        addRest(Section.VIDEO, pane);
        Rect info = place().outlines.get(Section.VIDEO_INFO);
        assertTrue(info.toString(), info.contains(16, 530, 200, 590) || info.contains(16, 420, 200, 470));
    }

    @Test public void theVideoGoesAroundWhatItWouldCut() {
        Rect pane = new Rect(0, 0, 360, 700), sticker = new Rect(40, 300, 100, 340);
        show(rest, Section.VIDEO_ACTIONS, pane, new Rect(10, 200, 60, 260), new Rect(10, 400, 60, 660));
        shown.add(sticker);
        addRest(Section.VIDEO, pane, sticker);
        Rect video = place().outlines.get(Section.VIDEO);
        assertFalse(video.toString(), Rect.intersects(video, sticker));
    }

    @Test public void aNameWithNoFreeSpotGoesOverTheLargestThing() {
        Rect pane = new Rect(0, 0, 360, 700);
        show(rest, Section.VIDEO_INFO, pane, new Rect(4, 4, 44, 64), new Rect(46, 4, 356, 64));
        show(rest, Section.VIDEO_ACTIONS, pane, new Rect(0, 66, 360, 130));
        addRest(Section.VIDEO, pane);
        Rect name = place().names.get(Section.VIDEO_INFO);
        assertTrue(name.toString(), name.left >= 44 && name.bottom <= 64);
    }

    /** With things of any size anywhere, most in a section and some in none. */
    @Test public void onRandomScreensNothingIsCoveredOrCutWithoutNeed() {
        Random random = new Random(20_261_231);
        for (int i = 0; i < 4_000; i++) {
            clear();
            fromRight = random.nextBoolean();
            int width = 240 + random.nextInt(600), height = 240 + random.nextInt(600);
            Rect whole = new Rect(random.nextInt(30), random.nextInt(50), width, height);
            Section[] feed = {Section.BOTTOM_BAR, Section.TOP_BAR, Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.VIDEO};
            boolean apart = random.nextInt(4) != 0;
            if (random.nextInt(3) != 0) {
                fill(random, whole, apart, feed);
            } else {
                boolean beside = random.nextBoolean();
                int at = 60 + random.nextInt((beside ? width : height) - 120);
                Rect first = beside ? new Rect(whole.left, whole.top, at - 3, height) : new Rect(whole.left, whole.top, width, at - 3);
                Rect second = beside ? new Rect(at + 3, whole.top, width, height) : new Rect(whole.left, at + 3, width, height);
                boolean swapped = beside && random.nextBoolean();
                fill(random, swapped ? second : first, apart, feed);
                fill(random, swapped ? first : second, apart, Section.COMMENT_BOX, Section.COMMENT_HEADER, Section.COMMENT_LIST);
            }
            place();
        }
    }

    /**
     * The first two along the edges, the last with what's left, any of them missing now and then.
     *
     * @param apart whether each section keeps to a part of the pane, as TikTok's do
     */
    private void fill(Random random, Rect pane, boolean apart, Section... sections) {
        List<Rect> own = new ArrayList<>(), all = new ArrayList<>();
        SectionBounds.Part last = new SectionBounds.Part(sections[sections.length - 1], pane, null);
        for (int i = 0; i < sections.length - 1; i++) {
            Rect place = apart ? somewhere(random, pane, 8, 1) : pane;
            if (random.nextInt(5) == 0 || touches(place, own) && apart) continue;
            own.add(place);
            SectionBounds.Part part = new SectionBounds.Part(sections[i], pane, new Rect());
            for (int tries = 1 + random.nextInt(8); tries > 0; tries--) {
                Rect each = somewhere(random, place, 4, 3);
                if (touches(each, all)) continue;
                all.add(each);
                part.add(each, LINE);
            }
            if (!part.elements.isEmpty()) (i < 2 ? edges : rest).add(part);
        }
        for (int tries = random.nextInt(20); tries > 0; tries--) {
            Rect each = somewhere(random, pane, 8, 4);
            if (touches(each, all) || touches(each, own)) continue;
            all.add(each);
            last.elements.add(each);
        }
        rest.add(last);
        shown.addAll(all);
    }

    /** From {@code least} to a share of the pane on both sides, and all of it inside. */
    private static Rect somewhere(Random random, Rect pane, int least, int share) {
        int width = Math.min(pane.width(), least + random.nextInt(1 + pane.width() / share));
        int height = Math.min(pane.height(), least + random.nextInt(1 + pane.height() / share));
        int left = pane.left + random.nextInt(1 + pane.width() - width), top = pane.top + random.nextInt(1 + pane.height() - height);
        return new Rect(left, top, left + width, top + height);
    }

    private SectionBounds phone() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        show(rest, Section.VIDEO_ACTIONS, pane, side(294, 324, 350, 374), side(297, 386, 347, 436), side(297, 450, 347, 500),
                side(297, 514, 347, 564), side(297, 578, 347, 628), side(300, 636, 344, 686));
        show(rest, Section.VIDEO_INFO, pane, side(16, 604, 140, 622), side(16, 630, 280, 690), side(16, 700, 200, 718));
        addRest(Section.VIDEO, pane);
        return place();
    }

    /** On the other side of a phone's screen in a language that's read from the right. */
    private Rect side(int left, int top, int right, int bottom) {
        Rect rect = new Rect(left, top, right, bottom);
        return fromRight ? mirrored(rect) : rect;
    }

    /** The icons and words in a bar fill less than half of it. */
    private void bars(Rect pane) {
        add(edges, Section.BOTTOM_BAR, pane, new Rect(pane.left, pane.bottom - 48, pane.right, pane.bottom));
        add(edges, Section.TOP_BAR, pane, new Rect(pane.left, pane.top, pane.right, pane.top + 48));
        int fifth = pane.width() / 5;
        for (int left = pane.left + fifth / 2 - 12; left < pane.right; left += fifth) {
            shown.add(new Rect(left, pane.bottom - 42, left + 24, pane.bottom - 6));
        }
        shown.add(new Rect(pane.left + 12, pane.top + 12, pane.left + 44, pane.top + 36));
        shown.add(new Rect(pane.left + 90, pane.top + 16, pane.right - 90, pane.top + 32));
        shown.add(new Rect(pane.right - 44, pane.top + 12, pane.right - 12, pane.top + 36));
    }

    private void comments(Rect pane) {
        show(edges, Section.COMMENT_BOX, pane, new Rect(pane.left, pane.bottom - 58, pane.right, pane.bottom));
        show(edges, Section.COMMENT_HEADER, pane, new Rect(pane.left, pane.top, pane.right, pane.top + 44));
        addRest(Section.COMMENT_LIST, pane);
    }

    private void topOfTheFeed(Rect pane) {
        SectionBounds.Part top = add(edges, Section.TOP_BAR, pane, new Rect(0, 43, 411, 99));
        Rect autoScroll = new Rect(365, 98, 399, 133);
        top.add(autoScroll, LINE);
        shown.addAll(Arrays.asList(autoScroll, new Rect(16, 63, 40, 83), new Rect(67, 65, 120, 79), new Rect(137, 65, 210, 79),
                new Rect(227, 65, 268, 79), new Rect(284, 65, 344, 79), new Rect(302, 90, 326, 92), new Rect(372, 61, 394, 82)));
    }

    private void iconsAtTheBottom() {
        shown.addAll(Arrays.asList(new Rect(30, 904, 51, 925), new Rect(27, 930, 56, 937), new Rect(111, 904, 135, 924),
                new Rect(105, 930, 142, 937), new Rect(182, 906, 229, 935), new Rect(277, 898, 312, 926),
                new Rect(274, 930, 301, 937), new Rect(360, 903, 380, 925), new Rect(354, 930, 386, 937)));
    }

    /** The same with elements that show from edge to edge. */
    private void show(List<SectionBounds.Part> parts, Section section, Rect pane, Rect... elements) {
        add(parts, section, pane, elements);
        shown.addAll(Arrays.asList(elements));
    }

    private SectionBounds.Part add(List<SectionBounds.Part> parts, Section section, Rect pane, Rect... elements) {
        SectionBounds.Part part = new SectionBounds.Part(section, pane, new Rect());
        for (Rect each : elements) part.add(each, LINE);
        parts.add(part);
        return part;
    }

    private void addRest(Section section, Rect pane, Rect... loose) {
        SectionBounds.Part part = new SectionBounds.Part(section, pane, null);
        part.elements.addAll(Arrays.asList(loose));
        rest.add(part);
    }

    private void assertNoneCovered(SectionBounds bounds) {
        for (Rect each : shown) {
            assertFalse("The bar covers " + each, Rect.intersects(bounds.bar, each));
            for (Section section : bounds.names.keySet()) {
                Rect name = bounds.names.get(section);
                assertFalse(section + " covers " + each + " with its name at " + name, Rect.intersects(name, each));
            }
        }
    }

    private void clear() {
        edges.clear();
        rest.clear();
        shown.clear();
        fromRight = false;
    }

    /** Places what was added, and holds every screen to the rules all of them share. */
    private SectionBounds place() {
        SectionBounds bounds = new SectionBounds(edges, rest, shown, SIZES, 1, fromRight);
        List<SectionBounds.Part> parts = new ArrayList<>(edges);
        parts.addAll(rest);
        String screen = describe(parts, bounds);
        assertBarCoversNoMoreThanItHasTo(bounds, screen);
        boolean apart = true;
        for (SectionBounds.Part one : parts) for (SectionBounds.Part two : parts) {
            apart &= one == two || one.core == null || two.core == null || !Rect.intersects(one.core, two.core);
        }
        for (SectionBounds.Part part : parts) {
            Rect outline = bounds.outlines.get(part.section);
            if (outline == null || bounds.bar.isEmpty()) continue;
            String at = part.section + "\n" + screen;
            assertTrue("Left its pane: " + at, part.pane.contains(outline));
            assertTrue("Too small: " + at, outline.width() >= LEAST && outline.height() >= LEAST);
            List<Rect> others = new ArrayList<>(bounds.outlines.values());
            others.remove(outline);
            others.add(bounds.bar);
            for (Section other : bounds.names.keySet()) if (other != part.section) others.add(bounds.names.get(other));
            Rect gap = new Rect(outline);
            // The others only come closer to each other than this where their elements do.
            if (part.core == null) gap.inset(1 - GAP, 1 - GAP);
            assertFalse("Over something else: " + at, touches(gap, others));
            assertNameCoversNoMoreThanItHasTo(bounds, part, parts, others, at);
            if (apart || part.core == null) assertCutsNothing(outline, part, others, at);
        }
        return bounds;
    }

    private void assertBarCoversNoMoreThanItHasTo(SectionBounds bounds, String screen) {
        if (!bounds.bar.isEmpty() && !touches(bounds.bar, shown)) return;
        for (SectionBounds.Part part : rest) {
            Rect room = new Rect(part.pane);
            room.inset(SIDE, 0);
            for (Size size : SIZES.ofBar(room.width())) {
                assertFalse("There's a free place for the bar at " + size + "\n" + screen, fits(room, size, shown));
            }
        }
    }

    private void assertNameCoversNoMoreThanItHasTo(SectionBounds bounds, SectionBounds.Part part,
            List<SectionBounds.Part> parts, List<Rect> others, String at) {
        Rect outline = bounds.outlines.get(part.section), name = bounds.names.get(part.section);
        assertTrue("Its name isn't on it: " + at, Rect.intersects(outline, name) && part.pane.contains(name));
        assertFalse("Its name is over something else: " + at, touches(name, others));
        if (!touches(name, shown)) return;
        List<Rect> kept = new ArrayList<>(shown);
        kept.addAll(others);
        for (SectionBounds.Part other : parts) if (other != part && other.core != null) kept.add(other.core);
        Rect inside = new Rect(outline);
        inside.inset(LINE, LINE);
        for (Size size : SIZES.ofName(part.section, inside.width())) {
            Rect room = new Rect(inside.left, outline.top + 1 - size.getHeight(), inside.right, outline.bottom - 1 + size.getHeight());
            assertTrue(room.intersect(part.pane));
            assertFalse("There's a free spot for its name: " + at, fits(room, size, kept));
        }
    }

    private static void assertCutsNothing(Rect outline, SectionBounds.Part part, List<Rect> others, String at) {
        for (Rect each : part.elements) {
            if (!Rect.intersects(outline, each) || outline.contains(each)) continue;
            String cut = "Cuts " + each + ": " + at;
            if (part.core != null) {
                // Then something else is over a piece of every one of them.
                for (Rect any : part.elements) assertTrue(cut, touches(any, others));
                continue;
            }
            // Then there's no room between what's loose for an outline that can be tapped.
            List<Rect> kept = new ArrayList<>(part.elements);
            for (Rect other : others) kept.add(new Rect(other.left - GAP, other.top - GAP, other.right + GAP, other.bottom + GAP));
            assertFalse(cut, fits(part.pane, new Size(LEAST, LEAST), kept));
        }
    }

    /** Whether there's a place for it off all that's {@code kept}, from trying every single one. */
    static boolean fits(Rect room, Size size, List<Rect> kept) {
        int across = room.width() - size.getWidth() + 1, down = room.height() - size.getHeight() + 1;
        if (across <= 0 || down <= 0) return false;
        boolean[][] taken = new boolean[down][across];
        for (Rect each : kept) {
            int from = Math.max(0, each.left - size.getWidth() + 1 - room.left), to = Math.min(across, each.right - room.left);
            int first = Math.max(0, each.top - size.getHeight() + 1 - room.top), last = Math.min(down, each.bottom - room.top);
            for (int top = first; top < last && from < to; top++) Arrays.fill(taken[top], from, to, true);
        }
        for (boolean[] row : taken) for (boolean each : row) if (!each) return true;
        return false;
    }

    static boolean touches(Rect rect, List<Rect> others) {
        for (Rect each : others) if (Rect.intersects(rect, each)) return true;
        return false;
    }

    private String describe(List<SectionBounds.Part> parts, SectionBounds bounds) {
        List<String> lines = new ArrayList<>(Arrays.asList("bar " + bounds.bar, "shown " + shown));
        for (SectionBounds.Part part : parts) {
            lines.add(part.section + " in " + part.pane + " with " + part.elements + " got " + bounds.outlines.get(part.section)
                    + " and its name " + bounds.names.get(part.section));
        }
        return String.join("\n", lines);
    }
}
