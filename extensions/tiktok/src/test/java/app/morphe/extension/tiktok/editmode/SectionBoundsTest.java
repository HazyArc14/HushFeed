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

import app.morphe.extension.tiktok.editmode.EditScreens.Section;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Outlines that never touch, on made-up screens where one dp is one pixel. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SectionBoundsTest {
    private static final int GAP = 6, LEAST = 48, BAR = 52;

    private final List<SectionBounds.Part> edges = new ArrayList<>();
    private final List<SectionBounds.Part> rest = new ArrayList<>();

    @Test public void aPhoneHeldUprightHasEverySection() {
        SectionBounds bounds = phone(new Rect(0, 24, 360, 776));
        assertEquals(new Rect(0, 24, 360, 72), bounds.outlines.get(Section.TOP_BAR));
        assertEquals(new Rect(0, 78, 360, 130), bounds.bar);
        assertEquals(new Rect(0, 728, 360, 776), bounds.outlines.get(Section.BOTTOM_BAR));
        assertEquals(new Rect(290, 320, 354, 690), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(12, 600, 284, 722), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(new Rect(0, 136, 284, 594), bounds.outlines.get(Section.VIDEO));
    }

    @Test public void buttonsOnTheLeftSwapTheVideoToTheRight() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(6, 320, 70, 690));
        add(rest, Section.VIDEO_INFO, pane, new Rect(12, 600, 330, 720));
        add(rest, Section.VIDEO, pane, null);
        SectionBounds bounds = place();
        assertEquals(new Rect(6, 320, 70, 690), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(76, 600, 330, 720), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(new Rect(76, 136, 360, 594), bounds.outlines.get(Section.VIDEO));
    }

    @Test public void rightToLeftMirrorsTheOutlines() {
        Rect pane = new Rect(0, 24, 360, 776);
        Map<Section, Rect> english = phone(pane).outlines;
        edges.clear();
        rest.clear();
        bars(pane);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(6, 320, 70, 690));
        add(rest, Section.VIDEO_INFO, pane, new Rect(30, 600, 348, 722));
        add(rest, Section.VIDEO, pane, null);
        Map<Section, Rect> arabic = place().outlines;
        assertEquals(english.keySet(), arabic.keySet());
        for (Section section : english.keySet()) {
            Rect there = english.get(section);
            assertEquals(new Rect(360 - there.right, there.top, 360 - there.left, there.bottom), arabic.get(section));
        }
    }

    @Test public void buttonsInARowUnderTheVideoStayWhole() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(0, 640, 360, 708));
        add(rest, Section.VIDEO_INFO, pane, new Rect(12, 520, 348, 632));
        add(rest, Section.VIDEO, pane, null);
        SectionBounds bounds = place();
        assertEquals(new Rect(0, 640, 360, 708), bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(12, 520, 348, 632), bounds.outlines.get(Section.VIDEO_INFO));
        assertEquals(new Rect(0, 136, 360, 514), bounds.outlines.get(Section.VIDEO));
    }

    @Test public void buttonsInsideTheBottomBarLoseTheirOutline() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(200, 728, 360, 776));
        add(rest, Section.VIDEO, pane, null);
        SectionBounds bounds = place();
        assertNull("The bottom bar has all of that place", bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertTrue(bounds.outlines.containsKey(Section.VIDEO));
    }

    @Test public void hiddenButtonsLeaveTheirPlaceToTheVideo() {
        Rect pane = new Rect(0, 24, 360, 776);
        bars(pane);
        add(rest, Section.VIDEO_INFO, pane, new Rect(12, 600, 330, 722));
        add(rest, Section.VIDEO, pane, null);
        SectionBounds bounds = place();
        assertFalse(bounds.outlines.containsKey(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(0, 136, 360, 594), bounds.outlines.get(Section.VIDEO));
    }

    @Test public void aPhoneOnItsSideFitsThemAll() {
        Rect pane = new Rect(24, 0, 776, 340);
        add(edges, Section.BOTTOM_BAR, pane, new Rect(24, 292, 776, 340));
        add(edges, Section.TOP_BAR, pane, new Rect(24, 0, 776, 44));
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(700, 20, 764, 330));
        add(rest, Section.VIDEO_INFO, pane, new Rect(36, 200, 500, 280));
        add(rest, Section.VIDEO, pane, null);
        assertEquals(5, place().outlines.size());
    }

    @Test public void commentsBesideTheVideoHaveTheirOwnOutlines() {
        for (boolean right : new boolean[] {true, false}) {
            edges.clear();
            rest.clear();
            Rect feed = right ? new Rect(0, 24, 480, 776) : new Rect(370, 24, 850, 776);
            Rect comments = right ? new Rect(486, 24, 850, 776) : new Rect(0, 24, 364, 776);
            bars(feed);
            add(rest, Section.VIDEO_ACTIONS, feed, new Rect(feed.right - 70, 320, feed.right - 6, 690));
            add(rest, Section.VIDEO_INFO, feed, new Rect(feed.left + 12, 600, feed.right - 80, 722));
            add(rest, Section.VIDEO, feed, null);
            comments(comments);
            SectionBounds bounds = place();
            assertEquals(8, bounds.outlines.size());
            assertTrue("The bar goes over the video", feed.contains(bounds.bar));
        }
    }

    @Test public void commentsOverTheVideoLeaveItWhatIsStillVisible() {
        Rect feed = new Rect(0, 24, 360, 240);
        add(edges, Section.TOP_BAR, feed, new Rect(0, 24, 360, 72));
        add(rest, Section.VIDEO_ACTIONS, feed, new Rect(290, 320, 354, 690));
        add(rest, Section.VIDEO, feed, null);
        comments(new Rect(0, 246, 360, 776));
        SectionBounds bounds = place();
        assertNull("The comments cover the buttons", bounds.outlines.get(Section.VIDEO_ACTIONS));
        assertEquals(new Rect(0, 136, 360, 240), bounds.outlines.get(Section.VIDEO));
        assertEquals(5, bounds.outlines.size());
    }

    @Test public void theBarMovesToTheCommentsWhenTheyFillTheScreen() {
        Rect pane = new Rect(0, 24, 360, 776);
        comments(pane);
        SectionBounds bounds = place();
        assertEquals(new Rect(0, 78, 360, 130), bounds.bar);
        assertEquals(new Rect(0, 136, 360, 708), bounds.outlines.get(Section.COMMENT_LIST));
    }

    @Test public void theBarComesFirstWhereThereIsLittleHeight() {
        Rect pane = new Rect(0, 0, 640, 150);
        add(edges, Section.BOTTOM_BAR, pane, new Rect(0, 102, 640, 150));
        add(edges, Section.TOP_BAR, pane, new Rect(0, 0, 640, 48));
        add(rest, Section.VIDEO, pane, null);
        SectionBounds bounds = place();
        assertEquals(BAR, bounds.bar.height());
        assertTrue(bounds.outlines.containsKey(Section.BOTTOM_BAR));
    }

    @Test public void aSmallSectionGrowsIntoFreeSpace() {
        Rect pane = new Rect(0, 0, 360, 700);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(330, 300, 354, 500));
        add(rest, Section.VIDEO, pane, null);
        Rect grown = place().outlines.get(Section.VIDEO_ACTIONS);
        assertEquals(new Rect(312, 300, 360, 500), grown);
    }

    @Test public void randomScreensNeverHaveTwoOutlinesTouching() {
        Random random = new Random(20_261_230);
        for (int i = 0; i < 6_000; i++) {
            edges.clear();
            rest.clear();
            int width = 200 + random.nextInt(900), height = 200 + random.nextInt(900);
            Rect whole = new Rect(random.nextInt(30), random.nextInt(50), width, height);
            if (random.nextInt(3) == 0) {
                boolean beside = random.nextBoolean();
                int at = 60 + random.nextInt((beside ? width : height) - 120);
                Rect feed = beside ? new Rect(whole.left, whole.top, at - 3, height)
                        : new Rect(whole.left, whole.top, width, at - 3);
                Rect comments = beside ? new Rect(at + 3, whole.top, width, height)
                        : new Rect(whole.left, at + 3, width, height);
                if (beside && random.nextBoolean()) {
                    Rect left = feed;
                    feed = comments;
                    comments = left;
                }
                if (feed.isEmpty() || comments.isEmpty()) continue;
                fill(random, feed, Section.BOTTOM_BAR, Section.TOP_BAR, Section.VIDEO_ACTIONS, Section.VIDEO_INFO,
                        Section.VIDEO);
                fill(random, comments, Section.COMMENT_BOX, Section.COMMENT_HEADER, Section.COMMENT_LIST);
            } else {
                fill(random, whole, Section.BOTTOM_BAR, Section.TOP_BAR, Section.VIDEO_ACTIONS, Section.VIDEO_INFO,
                        Section.VIDEO);
            }
            place();
        }
    }

    /** The first two along the edges, the last with what's left, any of them missing now and then. */
    private void fill(Random random, Rect pane, Section... sections) {
        for (int i = 0; i < sections.length; i++) {
            if (i < sections.length - 1 && random.nextInt(5) == 0) continue;
            add(i < 2 ? edges : rest, sections[i], pane, i == sections.length - 1 ? null : somewhere(random, pane));
        }
    }

    /** Often half outside the pane, as the views TikTok keeps laid out off the screen are. */
    private static Rect somewhere(Random random, Rect pane) {
        int left = pane.left - 60 + random.nextInt(pane.width() + 60);
        int top = pane.top - 60 + random.nextInt(pane.height() + 60);
        return new Rect(left, top, left + 1 + random.nextInt(pane.width() + 20), top + 1 + random.nextInt(pane.height() + 20));
    }

    private SectionBounds phone(Rect pane) {
        bars(pane);
        add(rest, Section.VIDEO_ACTIONS, pane, new Rect(290, 320, 354, 690));
        add(rest, Section.VIDEO_INFO, pane, new Rect(12, 600, 330, 722));
        add(rest, Section.VIDEO, pane, null);
        return place();
    }

    private void bars(Rect pane) {
        add(edges, Section.BOTTOM_BAR, pane, new Rect(pane.left, pane.bottom - 48, pane.right, pane.bottom));
        add(edges, Section.TOP_BAR, pane, new Rect(pane.left, pane.top, pane.right, pane.top + 48));
    }

    private void comments(Rect pane) {
        add(edges, Section.COMMENT_BOX, pane, new Rect(pane.left, pane.bottom - 62, pane.right, pane.bottom));
        add(edges, Section.COMMENT_HEADER, pane, new Rect(pane.left, pane.top, pane.right, pane.top + 48));
        add(rest, Section.COMMENT_LIST, pane, null);
    }

    private static void add(List<SectionBounds.Part> parts, Section section, Rect pane, Rect wanted) {
        parts.add(new SectionBounds.Part(section, pane, wanted));
    }

    /** Places what was added, and holds every screen to the rules all of them share. */
    private SectionBounds place() {
        SectionBounds bounds = new SectionBounds(edges, rest, BAR, GAP, LEAST);
        List<SectionBounds.Part> parts = new ArrayList<>(edges);
        parts.addAll(rest);
        String screen = describe(parts, bounds);
        List<Rect> placed = new ArrayList<>();
        for (SectionBounds.Part part : parts) {
            Rect outline = bounds.outlines.get(part.section);
            if (outline == null) continue;
            assertTrue(part.section + " left its pane\n" + screen, part.pane.contains(outline));
            assertTrue(part.section + " is too small\n" + screen, outline.width() >= LEAST && outline.height() >= LEAST);
            placed.add(outline);
        }
        if (!bounds.bar.isEmpty()) placed.add(bounds.bar);
        for (int i = 0; i < placed.size(); i++) {
            for (int j = 0; j < i; j++) {
                Rect kept = new Rect(placed.get(j));
                kept.inset(1 - GAP, 1 - GAP);
                assertFalse(placed.get(i) + " touches " + placed.get(j) + "\n" + screen, Rect.intersects(kept, placed.get(i)));
            }
        }
        return bounds;
    }

    private static String describe(List<SectionBounds.Part> parts, SectionBounds bounds) {
        List<String> lines = new ArrayList<>(Arrays.asList("bar " + bounds.bar));
        for (SectionBounds.Part part : parts) {
            lines.add(part.section + " in " + part.pane + " wants " + part.wanted + " got " + bounds.outlines.get(part.section));
        }
        return String.join("\n", lines);
    }
}
