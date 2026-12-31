/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.editmode.TikTokLabels.Label;
import app.morphe.extension.tiktok.settings.L10n;

import com.ss.android.ugc.aweme.feed.TagTap;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** What edit mode calls an element, from the best clue there is on it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35})
public class ScreenElementTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private static final Rect AREA = new Rect(0, 0, 300, 600);

    private Activity context;
    private FrameLayout screen, group;
    private final Map<String, Label> known = new HashMap<>();

    @Before public void setUp() {
        context = Robolectric.buildActivity(Activity.class).setup().get();
        screen = new FrameLayout(context);
        group = new FrameLayout(context);
        screen.addView(group);
        screen.addView(text("Something else"));
        known.put("LIVE-Event", new Label("LIVE-Event", "LIVE event", Collections.singletonList(0x7f110003)));
        known.put("Teilen", new Label("Teilen", "Share", Collections.singletonList(0x7f110004)));
    }

    private TextView text(String words) {
        TextView text = new TextView(context);
        text.setText(words);
        return text;
    }

    private ImageView picture() {
        ImageView picture = new ImageView(context);
        picture.setImageDrawable(new ColorDrawable(Color.RED));
        return picture;
    }

    private ScreenElement of(View view) {
        return of(view, new Rect(100, 200, 200, 230));
    }

    private ScreenElement of(View view, Rect at) {
        ScreenElement element = new ScreenElement(view, at, AREA, null);
        element.leaves.addAll(ElementFinder.leaves(Collections.singletonList(view), null));
        element.readLabels(known);
        return element;
    }

    @Test public void tiktoksOwnLabelOnItIsItsName() {
        group.addView(picture());
        group.addView(text(" LIVE-Event\n"));
        ScreenElement tag = of(group);

        assertEquals("LIVE-Event", tag.title(context));
        assertEquals("LIVE event", tag.englishTitle(context));
        assertEquals("LIVE event", tag.meaning(context));
    }

    @Test public void aLabelThatIsOnlyReadOutNamesItToo() {
        ImageView arrow = picture();
        arrow.setContentDescription("Teilen");
        group.addView(arrow);

        assertEquals("Teilen", of(group).title(context));
        assertEquals("Teilen", of(arrow).title(context));
    }

    @Test public void whatSomeoneWroteNeverNamesIt() {
        group.addView(text("zach_1999"));
        ScreenElement name = of(group);

        assertEquals("Text, in the middle", name.title(context));
        assertNull(name.meaning(context));
    }

    @Test public void whatTikToksBuildersCallItIsAClueAndNeverItsName() {
        TextView title = text("zach_1999");
        title.setId(android.R.id.closeButton);
        group.addView(title);
        for (View view : new View[] {title, group}) {
            assertEquals("Close button", of(view).meaning(context));
            assertEquals("Text, in the middle", of(view).title(context));
            assertEquals("Text, in the middle", of(view).englishTitle(context));
        }

        title.setId(View.NO_ID);
        group.setId(android.R.id.primary);
        assertEquals("the only thing in it", "Primary", of(title).meaning(context));
        group.addView(picture());
        assertNull("one of two", of(title).meaning(context));
    }

    /** Stands in for the drawable TikTok's icons are. */
    public static final class Icon extends ColorDrawable {
        public final int iconRes;

        Icon(int iconRes) {
            super(Color.WHITE);
            this.iconRes = iconRes;
        }
    }

    @Test public void soIsTheNameOfAnIcon() {
        ImageView icon = new ImageView(context);
        icon.setImageDrawable(new Icon(android.R.drawable.ic_menu_camera));
        group.addView(icon);

        assertEquals("Menu camera", of(group).meaning(context));
        assertEquals("Picture, in the middle", of(group).title(context));
    }

    @Test public void thingsWithOneIdAreOfOneKindUnlessTheirIconsDiffer() {
        ImageView first = new ImageView(context), second = new ImageView(context);
        for (ImageView icon : new ImageView[] {first, second}) {
            icon.setId(0x7f0b0901);
            icon.setImageDrawable(new Icon(android.R.drawable.ic_menu_camera));
        }
        assertEquals("rows of a list", of(first).kind(), of(second).kind());
        assertEquals(of(first).group(context), of(second).group(context));

        second.setImageDrawable(new Icon(android.R.drawable.ic_menu_call));
        assertNotEquals("tabs", of(first).kind(), of(second).kind());
        assertNotEquals(of(first).group(context), of(second).group(context));
    }

    @Test public void resourceNamesTurnIntoWords() {
        String[][] names = {
            {"tv_music_name", "Music name"}, {"icon_3pt_live_music", "Live music"}, {"tvSeeMore", "See more"},
            {"close_button", "Close button"}, {"iv_avatar_ring_2", "Avatar ring"}, {"btn_reset_all", "Reset all"},
        };
        for (String[] each : names) assertEquals(each[1], ScreenElement.wordsOf(each[0]));
        for (String nothing : new String[] {null, "", "ku8", "e86", "iv_icon", "text", "v_content", "view_2"}) {
            assertNull(nothing, ScreenElement.wordsOf(nothing));
        }
    }

    @Test public void theRestGoByKindAndPlace() {
        View text = text("zach_1999"), picture = picture(), button = text("12.3K");
        button.setOnClickListener(new TagTap());

        assertEquals("Text, top left", of(text, new Rect(0, 0, 50, 20)).title(context));
        assertEquals("Picture, at the top", of(picture, new Rect(120, 20, 180, 80)).title(context));
        assertEquals("Button, top right", of(button, new Rect(250, 20, 300, 80)).title(context));
        assertEquals("Text, on the left", of(text, new Rect(0, 280, 60, 300)).title(context));
        assertEquals("Text, on the right", of(text, new Rect(240, 280, 300, 300)).title(context));
        assertEquals("Picture, bottom left", of(picture, new Rect(0, 560, 40, 600)).title(context));
        assertEquals("Picture, at the bottom", of(picture, new Rect(130, 560, 170, 600)).title(context));
        assertEquals("Button, bottom right", of(button, new Rect(260, 560, 300, 600)).title(context));
        assertEquals("Hushfeed's own idea of it isn't what it means", null, of(button).meaning(context));
    }

    @Test public void anotherOneOfTheSameNameHasANumber() {
        ScreenElement second = of(text("LIVE-Event"));
        second.number = 2;

        assertEquals("LIVE-Event (2)", second.title(context));
        assertEquals("LIVE event (2)", second.englishTitle(context));
        assertEquals("and its settings are found without it", "LIVE event", second.meaning(context));

        second = of(text("zach_1999"));
        second.number = 3;
        assertEquals("Text, in the middle (3)", second.title(context));
        assertEquals("Text, in the middle (3)", second.englishTitle(context));
    }

    @Test @Config(qualifiers = "de") public void aPhoneInAnotherLanguageStillGetsAnEnglishReport() {
        ScreenElement button = of(picture(), new Rect(0, 560, 40, 600));

        assertEquals(L10n.f(context, "%1$s, %2$s", L10n.t(context, "Picture"), L10n.t(context, "bottom left")), button.title(context));
        assertEquals("Bild, unten links", button.title(context));
        assertEquals("Picture, bottom left", button.englishTitle(context));
    }

    @Test @Config(qualifiers = "de") public void oneEditModeKnowsGoesByThatName() {
        TextView like = text("LIVE-Event");
        ScreenElement element = new ScreenElement(like, new Rect(0, 0, 40, 40), AREA, Element.LIKE);
        element.leaves.add(like);
        element.readLabels(known);

        assertEquals(L10n.t(context, "Like"), element.title(context));
        assertEquals("Like", element.englishTitle(context));
        assertEquals("Like", element.meaning(context));
    }
}
