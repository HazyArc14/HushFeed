/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.editmode.TikTokLabels.Label;

import com.ss.android.ugc.aweme.feed.TagTap;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.profile.business.profile.ui.v2.I18nMyProfileFragment;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a report says about an element, and what it keeps to itself. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class ElementReportTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private final Map<String, Label> known = new HashMap<>();
    private FakeTikTok tikTok;

    @Before public void setUp() {
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        known.put("LIVE-Event", new Label("LIVE-Event", "LIVE event", Arrays.asList(0x7f110003, 0x7f110004)));
    }

    @After public void tearDown() {
        tikTok.close();
        EditModeTestScreen.reset();
    }

    private String report(Section section, Set<Element> offered) {
        EditModeTestScreen.idle(50);
        ElementFinder found = new ElementFinder(tikTok.activity);
        SectionBounds bounds = SectionBoundsTest.of(found);
        found.elements.name(tikTok.activity, known);
        List<ScreenElement> elements = found.elements.besides(tikTok.activity, section, bounds.outlines, offered);
        assertEquals(1, elements.size());
        return ElementReport.of(tikTok.activity, elements.get(0), section, found);
    }

    private String report(View view) {
        ScreenElement element = new ScreenElement(view, new Rect(0, 0, 100, 40), new Rect(0, 0, 360, 780), null);
        element.leaves.addAll(ElementFinder.leaves(Collections.singletonList(view), null));
        element.readLabels(known);
        return ElementReport.of(tikTok.activity, element, Section.VIDEO, new ElementFinder(tikTok.activity));
    }

    private static void assertHas(String report, String... lines) {
        List<String> all = Arrays.asList(report.split("\n"));
        for (String line : lines) assertTrue(line + " in\n" + report, all.contains(line));
    }

    @Test public void itSaysWhatTheElementIsAndWhereItsCodeCanBeFound() {
        FrameLayout cell = tikTok.feed(360, 780);
        tikTok.tag(cell, "LIVE-Event", 12, 500).setOnLongClickListener(new TagTap());

        assertHas(report(Section.VIDEO, EnumSet.allOf(Element.class)),
                "### Requested behavior and trigger", "A Hushfeed setting for \"LIVE event\" in the section \"Video\".",
                "### Affected surface", "Feed",
                "### Current behavior", "TikTok shows it, and edit mode found no Hushfeed setting for it.",
                "Screen: video", "Section: Video", "Split view: no", "Window: 360 x 780 dp",
                "Activity: com.ss.android.ugc.aweme.main.MainActivity", "List adapter: not found",
                "Named by: TikTok's own label", "Resource name: not found",
                "Text: \"LIVE-Event\", in English \"LIVE event\", string 0x7f110003, 0x7f110004, name not found",
                "Place: 120 x 28 dp, 12 dp from the left and 500 dp from the top",
                "Can be tapped: yes",
                "Tap listener: com.ss.android.ugc.aweme.feed.TagTap", "Hold listener: com.ss.android.ugc.aweme.feed.TagTap",
                "- com.ss.android.ugc.aweme.common.widget.VerticalViewPager, no id", "- ImageView, no id", "- TextView, no id");
    }

    @Test public void whatPeopleWroteStaysOut() {
        FrameLayout cell = tikTok.feed(360, 780);
        FrameLayout tag = tikTok.tag(cell, "LIVE-Event", 12, 500);
        tag.setContentDescription("Photo of zach_1999");
        ((TextView) tag.getChildAt(1)).setHint("https://vm.example/abc");
        tag.setTag("7300000000000000000");
        String report = report(Section.VIDEO, EnumSet.allOf(Element.class));

        for (String secret : new String[] {"zach_1999", "Photo of", "vm.example", "7300000000000000000", new TagTap().toString()}) {
            assertFalse(secret + " in\n" + report, report.contains(secret));
        }
        assertTrue(report, report.contains("name not found; has other text, left out\n"));

        known.clear();
        report = report(Section.VIDEO, EnumSet.allOf(Element.class));
        assertHas(report, "Named by: its kind and place", "Text: has text, left out", "A Hushfeed setting for \"Button, on the left\" in the section \"Video\".");
        assertFalse(report, report.contains("LIVE"));
    }

    @Test public void whatTikToksBuildersCallItIsOnlyInTheDetails() {
        View button = FakeTikTok.add(tikTok.feed(360, 780), tikTok.picture(), android.R.id.closeButton, 250, 300, 100, 40);
        button.setOnClickListener(new TagTap());
        String report = report(button);

        assertHas(report, "A Hushfeed setting for \"Button, top left\" in the section \"Video\".",
                "Named by: its kind and place", "Resource name: closeButton");
        assertFalse(report, report.contains("Close button"));
    }

    @Test public void aLookupThatFailsCostsItsOwnLine() {
        FrameLayout cell = tikTok.feed(360, 780);
        boolean[] broken = new boolean[1];
        TextView label = FakeTikTok.add(cell, new TextView(tikTok.activity) {
            @Override public boolean isClickable() {
                if (broken[0]) throw new IllegalStateException("not now");
                return super.isClickable();
            }
        }, View.NO_ID, 0, 300, 100, 40);
        label.setText("LIVE-Event");
        EditModeTestScreen.idle(50);
        broken[0] = true;

        assertHas(report(label), "A Hushfeed setting for \"LIVE event\" in the section \"Video\".", "Can be tapped: not found", "Tap listener: not found",
                "Icon: not found", "Place: 100 x 40 dp, 0 dp from the left and 300 dp from the top",
                "- FrameLayout, id 0x01020002 content");
    }

    @Test public void aRowSaysWhichListItIsInAndOnWhichPage() {
        FrameLayout page = tikTok.profile(new I18nMyProfileFragment(tikTok.activity), 360, 780, 300, false);
        ListView list = FakeTikTok.add(page, new ListView(tikTok.activity), 0x7f0b0901, 0, 300, 360, 300);
        list.setAdapter(new ArrayAdapter<>(tikTok.activity, android.R.layout.simple_list_item_1, new String[] {"zach_1999"}));
        EditModeTestScreen.idle(50);
        String report = report(list.getChildAt(0));

        assertHas(report, "Page: " + I18nMyProfileFragment.class.getName(),
                "List adapter: android.widget.ArrayAdapter in ListView", "Text: has text, left out",
                "- ListView, id 0x7f0b0901 name not found");
        assertFalse(report, report.contains("zach_1999"));
    }

    private static final class Wrapped implements View.OnClickListener {
        final View.OnClickListener theirs;

        Wrapped(View.OnClickListener theirs) {
            this.theirs = theirs;
        }

        @Override public void onClick(View view) {
            theirs.onClick(view);
        }
    }

    @Test public void aListenerHushfeedPutOnIsNamedWithTikToksInside() {
        View button = FakeTikTok.add(tikTok.feed(360, 780), tikTok.text("Shop"), 0x7f0b0901, 0, 300, 100, 40);
        button.setOnClickListener(new Wrapped(new TagTap()));
        assertHas(report(button), "Tap listener: com.ss.android.ugc.aweme.feed.TagTap, wrapped by Hushfeed's " + Wrapped.class.getName());

        button.setOnClickListener(new Wrapped(null));
        assertHas(report(button), "Tap listener: " + Wrapped.class.getName() + ", which is Hushfeed's");
    }

    @Test public void oneWhosePatchIsMissingSaysSo() {
        tikTok.feed(360, 780);
        Set<Element> offered = EnumSet.allOf(Element.class);
        offered.remove(Element.LIKE);

        assertHas(report(Section.VIDEO_ACTIONS, offered), "A Hushfeed setting for \"Like\" in the section \"Video actions\".", "Named by: edit mode",
                "TikTok shows it, and edit mode found no Hushfeed setting for it. A patch that isn't in this build may have one.");
    }

    @Test @Config(sdk = 35, qualifiers = "w900dp-h700dp-mdpi") public void splitViewSaysWhichSideTheCommentsAreOn() {
        for (boolean right : new boolean[] {true, false}) {
            FrameLayout cell = tikTok.feed(500, 700);
            for (int i = 0; i < tikTok.window.getChildCount(); i++) {
                tikTok.window.getChildAt(i).setTranslationX(right ? 0 : 400);
            }
            tikTok.comments(right ? 500 : 0, 0, 400, 700, 12);
            tikTok.tag(cell, "LIVE-Event", 12, 300);

            assertHas(report(Section.VIDEO, EnumSet.allOf(Element.class)), "Window: 900 x 700 dp",
                    "Split view: yes, with the comments on the " + (right ? "right" : "left"),
                    "Place: 120 x 28 dp, " + (right ? 12 : 412) + " dp from the left and 300 dp from the top");
            tikTok.window.removeAllViews();
        }
    }

    @Test public void commentsOverTheVideoArentSplitView() {
        tikTok.feed(360, 780);
        FrameLayout panel = tikTok.comments(0, 240, 360, 540, 5);
        FrameLayout row = (FrameLayout) ((ViewGroup) panel.findViewWithTag("rows")).getChildAt(0);
        FakeTikTok.add(row, tikTok.text("LIVE-Event"), View.NO_ID, 60, 44, 100, 24);

        assertHas(report(Section.COMMENT_LIST, EnumSet.allOf(Element.class)), "Split view: no", "Comments", "Section: Comments");
    }

    @Test public void theFileIsNamedAfterTheElement() {
        assertEquals("hushfeed-element-live-event.txt", ElementReport.fileName("LIVE event"));
        assertEquals("hushfeed-element-button-top-right.txt", ElementReport.fileName("Button, top right"));
        assertEquals("hushfeed-element-q-a.txt", ElementReport.fileName(" Q&A! "));
        assertEquals("hushfeed-element.txt", ElementReport.fileName("关注"));
        String longest = ElementReport.fileName("See what the people you follow are watching right now and why");
        assertTrue(longest, longest.length() <= "hushfeed-element-.txt".length() + 40 && !longest.contains("-.txt"));
    }
}
