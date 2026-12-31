/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.at;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.pick;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.rows;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.scrollDown;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.sheet;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.size;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tap;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tile;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tiles;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.titles;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.preference.Preference;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.SettingsMenuPreference;

import com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatRootFragment;
import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The picture over a section's settings: always in sight, whole, and of the screen as it is now. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PinnedPreviewTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;
    private FrameLayout cell;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        SectionSheetTest.settle();
        Settings.HIDE_FEED_CAPTION.resetToDefault();
        Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
    }

    private void showFeed() {
        View screen = tikTok.activity.getWindow().getDecorView();
        cell = tikTok.feed(screen.getWidth(), screen.getHeight());
    }

    private void open(Section section) {
        if (cell == null) showFeed();
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        EditModeTestScreen.idle(300);
        outline(section).performClick();
        EditModeTestScreen.idle(700);
    }

    private ViewGroup view(String constant) {
        return cell.findViewById(tikTok.feedId(constant));
    }

    private static void paint(View picture, int color) {
        ((ImageView) picture).setImageDrawable(new ColorDrawable(color));
    }

    private static PinnedPreview preview() {
        return all(sheet(), PinnedPreview.class).get(0);
    }

    private static Object rowOf(String title) {
        ListView list = (ListView) rows().getView();
        for (int i = 0; i < list.getCount(); i++) {
            Object row = list.getItemAtPosition(i);
            if (row instanceof Preference && title.contentEquals(((Preference) row).getTitle())) return row;
        }
        return null;
    }

    private static Bitmap drawn() {
        Bitmap picture = Bitmap.createBitmap(preview().getWidth(), preview().getHeight(), Bitmap.Config.ARGB_8888);
        preview().draw(new Canvas(picture));
        return picture;
    }

    /** The part of the preview that has {@code color}. */
    private static Rect part(int color) {
        Bitmap picture = drawn();
        Rect part = new Rect();
        for (int x = 0; x < picture.getWidth(); x++) {
            for (int y = 0; y < picture.getHeight(); y++) if (picture.getPixel(x, y) == color) part.union(new Rect(x, y, x + 1, y + 1));
        }
        return part;
    }

    /** All of something square on the screen is in the preview when it's square in there too. */
    private static int side(int color) {
        Rect part = part(color);
        assertTrue(part + " is whole", !part.isEmpty() && Math.abs(part.width() - part.height()) <= 2);
        return part.width();
    }

    @Test public void itStaysInSightAtTheEndOfTheSettingsAndShowsWhatChangesThere() {
        open(Section.VIDEO_INFO);
        pick("Everything");
        for (String title : titles()) if (rowOf(title) instanceof SettingsMenuPreference) tap(title);
        Rect place = at(preview());
        Bitmap before = drawn();
        ListView list = scrollDown();
        assertTrue("the tiles are gone", list.getFirstVisiblePosition() > 0);
        assertEquals(place, at(preview()));
        assertTrue(before.sameAs(drawn()));

        size(30);
        ((TextView) view("ANCHOR_IDS").getChildAt(0)).setTextSize(30);
        EditModeTestScreen.idle(600);
        Bitmap larger = drawn();
        assertFalse("the name is larger", before.sameAs(larger));

        tap(Settings.HIDE_FEED_CAPTION);
        assertFalse("the caption goes with Save", larger.sameAs(drawn()));
        assertEquals(place, at(preview()));
        assertTrue(list.getFirstVisiblePosition() > 0);
    }

    @Test public void anElementThatGrowsOrMovesIsAllThere() {
        showFeed();
        ViewGroup like = view("LIKE_BUTTON_IDS");
        paint(like.getChildAt(0), Color.GREEN);
        open(Section.VIDEO_ACTIONS);
        pick("Like");
        int before = side(Color.GREEN);

        like.getLayoutParams().width = 60;
        like.getLayoutParams().height = 68;
        like.getChildAt(0).getLayoutParams().width = like.getChildAt(0).getLayoutParams().height = 50;
        like.requestLayout();
        EditModeTestScreen.idle(300);
        int larger = side(Color.GREEN);
        assertTrue(before + " grew to " + larger, larger > before * 1.2);

        int top = part(Color.GREEN).top;
        like.setTranslationY(40);
        cell.requestLayout();
        EditModeTestScreen.idle(300);
        assertTrue(side(Color.GREEN) > 0 && part(Color.GREEN).top > top);
    }

    @Test public void changesThatKeepComingShowAsTheyCome() {
        showFeed();
        paint(view("LIKE_BUTTON_IDS").getChildAt(0), Color.GREEN);
        open(Section.VIDEO_ACTIONS);
        pick("Like");
        int before = part(Color.GREEN).top;
        for (int i = 1; i <= 10; i++) {
            view("LIKE_BUTTON_IDS").setTranslationY(-4 * i);
            cell.requestLayout();
            EditModeTestScreen.idle(50);
        }
        assertTrue("before they end", part(Color.GREEN).top < before);
        EditModeTestScreen.idle(150);
        assertEquals("the last one too", 0, part(Color.GREEN).top, 2);
        assertTrue(side(Color.GREEN) > 0);
    }

    @Test public void everythingIsTheWholeSection() {
        showFeed();
        paint(view("AVATAR_BUTTON_IDS").getChildAt(0), Color.GREEN);
        paint(view("MUSIC_BUTTON_IDS").getChildAt(1), Color.BLUE);
        open(Section.VIDEO_ACTIONS);
        pick("Everything");
        assertEquals("the first and the last one", side(Color.GREEN), side(Color.BLUE), 2);
        tap("Right column");
        tap("Hide the right column");
        assertTrue(part(Color.GREEN).isEmpty() && part(Color.BLUE).isEmpty());
    }

    @Test public void aSectionWithoutElementsHasItsPictureToo() {
        cell = tikTok.listPage(new ChatRootFragment(tikTok.activity), 360, 780, 80, 56);
        ((ViewGroup) cell.getChildAt(1)).removeAllViews();
        open(Section.CHAT_MESSAGES);
        assertEquals(List.of("Everything in this section"), tiles());
        assertFalse("nothing to choose from", tile("Everything").isShown());
        assertEquals(PinnedPreview.HEIGHT_DP + 8, at(preview()).height());
    }

    @Test public void whatIsntOnTheScreenIsPinnedByName() {
        open(Section.VIDEO_INFO);
        pick("Country");
        assertName("Country");
        pick("Caption");
        assertFalse(EditModeWindowTest.withText(preview(), "Country").isShown());
        view("ANCHOR_IDS").setVisibility(View.GONE);
        cell.requestLayout();
        EditModeTestScreen.idle(300);
        assertName("Caption");
        tap(Settings.HIDE_FEED_CAPTION);
        assertName("Caption. Hidden when you save");
        pick("Everything");
        assertFalse("the sheet's title says it already", at(sheet()).isEmpty() || preview().getHeight() > 0);
    }

    private static void assertName(String name) {
        assertTrue(EditModeWindowTest.withText(preview(), name).isShown());
        assertTrue("no empty box", at(preview()).height() < PinnedPreview.HEIGHT_DP / 2);
    }

    @Test public void aScreenReaderMeetsItAfterTheTitleAndBeforeTheTiles() {
        open(Section.VIDEO_INFO);
        pick("Caption");
        List<String> order = new ArrayList<>();
        read(sheet(), order);
        int title = order.indexOf("Video info"), picture = order.indexOf("Caption"), tile = order.lastIndexOf("Caption");
        assertTrue(order.toString(), title == 1 && title < picture && picture < tile);
        assertEquals("the handle is above it all", 0, order.indexOf("Settings"));
        assertTrue(order.toString(), picture < order.indexOf("Username") && tile < order.indexOf(titles().get(0)));
        tap(Settings.HIDE_FEED_CAPTION);
        order.clear();
        read(sheet(), order);
        assertEquals("Caption. Hidden when you save", order.get(picture));
    }

    private static void read(View view, List<String> order) {
        if (!view.isShown()) return;
        CharSequence said = view.getContentDescription() != null ? view.getContentDescription()
                : view instanceof TextView ? ((TextView) view).getText() : null;
        if (said != null && view.isImportantForAccessibility()) order.add(said.toString());
        if (!(view instanceof ViewGroup) || view instanceof ElementTile) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) read(((ViewGroup) view).getChildAt(i), order);
    }

    @Test public void aRowWithTheKeyboardsFocusIsNeverBehindIt() {
        new Instrumentation().setInTouchMode(false);
        open(Section.VIDEO_INFO);
        pick("Everything");
        ListView list = (ListView) rows().getView();
        int seen = 0;
        for (int key : new int[] {KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP}) {
            for (int i = 0; i < list.getCount(); i++) {
                EditModeTestScreen.press(key);
                View row = list.getSelectedView();
                if (!list.isFocused() || row == null || list.getSelectedItemPosition() == 0) continue;
                assertTrue(at(row).top >= at(preview()).bottom);
                assertEquals("all of it", row.getHeight(), at(row).height());
                seen++;
            }
        }
        assertTrue(seen + " rows", seen > 5);
    }

    /** The button on the picture, or null while there's nothing to compare. */
    private static TextView compare() {
        for (String label : new String[] {"Compare", "Before"}) {
            View button = EditModeWindowTest.withText(preview(), label);
            if (button != null && button.isShown()) return (TextView) button;
        }
        return null;
    }

    private static String pictureSays() {
        for (View view : all(preview(), View.class)) {
            if (view.isShown() && view.getContentDescription() != null) return view.getContentDescription().toString();
        }
        return null;
    }

    private static void touch(int action) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, 40, 40, 0);
        preview().dispatchTouchEvent(event);
        event.recycle();
    }

    /** Opens the caption, on magenta. */
    private View openCaption() {
        showFeed();
        cell.setBackgroundColor(Color.BLUE);
        View caption = view("ANCHOR_IDS").findViewById(tikTok.feedId("CAPTION_IDS"));
        caption.setBackgroundColor(Color.MAGENTA);
        open(Section.VIDEO_INFO);
        pick("Caption");
        return caption;
    }

    /** A setting is on, and the caption is green for it. */
    private void change(View caption) {
        tap(Settings.HIDE_CAPTION_HASHTAGS);
        caption.setBackgroundColor(Color.GREEN);
        cell.requestLayout();
        EditModeTestScreen.idle(700);
    }

    private static void assertShows(int color, int not) {
        assertFalse(part(color).isEmpty());
        assertTrue(part(not).isEmpty());
    }

    @Test public void holdingItShowsWhatWasThereBefore() {
        View caption = openCaption();
        assertNull("nothing has changed", compare());
        touch(MotionEvent.ACTION_DOWN);
        assertEquals("Caption", pictureSays());
        touch(MotionEvent.ACTION_UP);

        change(caption);
        assertShows(Color.GREEN, Color.MAGENTA);
        for (int end : new int[] {MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL}) {
            touch(MotionEvent.ACTION_DOWN);
            assertShows(Color.MAGENTA, Color.GREEN);
            assertEquals("Before", compare().getText().toString());
            touch(end);
            assertShows(Color.GREEN, Color.MAGENTA);
            assertEquals("Compare", compare().getText().toString());
        }
    }

    @Test public void itsButtonDoesTheSameWithoutHolding() {
        View caption = openCaption();
        change(caption);
        compare().performClick();
        assertShows(Color.MAGENTA, Color.GREEN);
        assertEquals("Before", compare().getText().toString());
        assertEquals("Before: Caption", pictureSays());
        EditModeWindow.shown().place();
        EditModeTestScreen.idle(700);
        assertEquals("the screen was read again meanwhile", "Before: Caption", pictureSays());
        Bitmap before = drawn();
        compare().performClick();
        assertShows(Color.GREEN, Color.MAGENTA);
        assertEquals("Caption", pictureSays());

        compare().performClick();
        tap(Settings.HIDE_FEED_CAPTION);
        assertEquals("the next change shows at once", "Caption. Hidden when you save", pictureSays());
        compare().performClick();
        assertEquals("Before: Caption", pictureSays());
        EditModeTestScreen.idle(50);
        assertTrue("without the gray", before.sameAs(drawn()));
        pick("Username");
        assertEquals("and so does what's picked next", "Username", pictureSays());
    }

    @Test public void thereIsNothingToCompareOnceAllOfItIsUndone() {
        View caption = openCaption();
        change(caption);
        assertNotNull(compare());
        String undo = "Undo: " + rows().findPreference(Settings.HIDE_CAPTION_HASHTAGS.key).getTitle();
        tap(undo);
        EditModeTestScreen.idle(700);
        assertNull(compare());

        tap(Settings.HIDE_CAPTION_HASHTAGS);
        compare().performClick();
        assertShows(Color.MAGENTA, Color.GREEN);
        pick("Everything");
        assertNotNull("the whole section has one too", compare());
    }

    @Test public void aKeyboardAndAScreenReaderCompareToo() {
        AccessibilityManager reader = (AccessibilityManager) tikTok.activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        Shadows.shadowOf(reader).setEnabled(true);
        new Instrumentation().setInTouchMode(false);
        change(openCaption());
        assertEquals(Button.class.getName(), compare().createAccessibilityNodeInfo().getClassName());
        EditModeTestScreen.assertShowsFocus(compare());
        assertTrue(tile("Caption").requestFocus());
        for (int i = 0; i < 2; i++) EditModeTestScreen.press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue("over the tiles and the search", compare().isFocused());
        for (String said : new String[] {"Before: Caption", "Caption"}) {
            int already = heard(reader).size();
            EditModeTestScreen.press(KeyEvent.KEYCODE_ENTER);
            assertEquals(said, pictureSays());
            List<CharSequence> heard = heard(reader);
            assertEquals(Collections.singletonList(said), heard.subList(already, heard.size()));
        }
    }

    private static List<CharSequence> heard(AccessibilityManager reader) {
        List<CharSequence> heard = new ArrayList<>();
        for (AccessibilityEvent event : Shadows.shadowOf(reader).getSentAccessibilityEvents()) {
            if (event.getEventType() == AccessibilityEvent.TYPE_ANNOUNCEMENT) heard.addAll(event.getText());
        }
        return heard;
    }

    /** The button in every language, on a phone, on its side, in a split screen and with large text. */
    private void hasRoomForItsButton(int least) throws Exception {
        int pictures = 0;
        for (String language : L10n.PICK_VALUES) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            String was = L10n.t(tikTok.activity, "Before"), open = L10n.t(tikTok.activity, "Compare");
            open(Section.VIDEO_INFO);
            pick(SettingMatch.title(tikTok.activity, SettingMatch.Element.CAPTION));
            tap(Settings.HIDE_CAPTION_HASHTAGS);
            EditModeTestScreen.idle(700);
            // Two rows of title and buttons, in Russian, leave a split screen none for the picture.
            boolean fits = preview().getHeight() > 0;
            if (fits) pictures++;
            for (String label : fits ? new String[] {open, was} : new String[0]) {
                TextView button = (TextView) EditModeWindowTest.withText(preview(), label);
                String where = language + " " + label + " " + at(button) + " in " + at(preview());
                assertTrue(where, button.isShown() && button.getWidth() >= 48 && button.getHeight() >= 48);
                assertTrue(where, at(preview()).contains(at(button)));
                assertEquals(where + ", with the room under the picture", at(preview()).bottom, at(button).bottom);
                assertTrue(where, button.getLineCount() == 1 && button.getLayout().getLineWidth(0) <= button.getWidth()
                        - button.getCompoundPaddingLeft() - button.getCompoundPaddingRight());
                button.performClick();
                EditModeTestScreen.idle(50);
            }
            EditMode.close();
            SectionSheetTest.settle();
        }
        assertTrue(pictures + " pictures", pictures >= least);
    }

    @Test public void aPhoneHasRoomForTheButton() throws Exception {
        hasRoomForItsButton(L10n.PICK_VALUES.length);
    }

    @Test @Config(qualifiers = "w780dp-h360dp-land-mdpi") public void aPhoneOnItsSideHasRoomForTheButton() throws Exception {
        hasRoomForItsButton(L10n.PICK_VALUES.length);
    }

    @Test @Config(qualifiers = "w360dp-h380dp-mdpi") public void aSplitScreenHasRoomForTheButton() throws Exception {
        hasRoomForItsButton(L10n.PICK_VALUES.length - 2);
    }

    @Test public void largeTextHasRoomForTheButton() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        hasRoomForItsButton(L10n.PICK_VALUES.length);
    }

    /** Everything is somewhere else then, and the old picture would show something else in its place. */
    @Test public void aWindowOfAnotherSizeHasNothingToCompare() {
        change(openCaption());
        assertNotNull(compare());
        View window = new View(tikTok.activity);
        window.layout(0, 0, 900, 700);
        sheet().fit(window, null, 0);
        EditModeWindow.shown().place();
        EditModeTestScreen.idle(700);
        assertNull(compare());
    }

    /** The first picture is of all of the screen, so there's something around what's moved since. */
    @Test public void beforeHasAllOfWhatThePictureHasNow() {
        openCaption();
        tap(Settings.HIDE_CAPTION_HASHTAGS);
        view("ANCHOR_IDS").setTranslationY(-300);
        cell.requestLayout();
        EditModeTestScreen.idle(700);
        Rect now = part(Color.BLUE);
        compare().performClick();
        assertEquals(now, part(Color.BLUE));
        assertFalse(part(Color.MAGENTA).isEmpty());
    }

    private void leavesHalfToTheSettings(int leastPicture) {
        for (Section section : new Section[] {Section.VIDEO_INFO, Section.VIDEO_ACTIONS}) {
            open(section);
            for (String tile : tiles()) {
                pick(tile);
                Rect sheet = at(sheet());
                ListView list = (ListView) rows().getView();
                String where = section + " " + tile + " " + at(list) + " in " + sheet;
                assertTrue(where, at(list).height() * 2 >= sheet.height() - 2
                        || !list.canScrollVertically(1) && !list.canScrollVertically(-1));
                assertTrue(where, preview().getHeight() == 0 || preview().getHeight() >= Math.min(leastPicture, 32));
                if (tile.equals("Caption") || tile.equals("Like")) assertTrue(where, preview().getHeight() >= leastPicture);
            }
            EditMode.close();
            EditModeTestScreen.idle(300);
        }
    }

    @Test public void aPhoneHasRoomForAllOfIt() {
        leavesHalfToTheSettings(PinnedPreview.HEIGHT_DP);
    }

    @Test @Config(qualifiers = "w780dp-h360dp-land-mdpi") public void aPhoneOnItsSideLeavesTheSettingsHalf() {
        leavesHalfToTheSettings(100);
    }

    @Test @Config(qualifiers = "w360dp-h380dp-mdpi") public void aSplitScreenLeavesTheSettingsHalf() {
        leavesHalfToTheSettings(40);
    }

    @Test public void largeTextLeavesTheSettingsHalf() {
        RuntimeEnvironment.setFontScale(2);
        leavesHalfToTheSettings(60);
    }
}
