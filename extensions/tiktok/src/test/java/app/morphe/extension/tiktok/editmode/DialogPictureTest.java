/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.all;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.outline;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.pick;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.settle;
import static app.morphe.extension.tiktok.editmode.SectionSheetTest.tap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;

import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

/** The picture inside a dialog that's typed in, where the keyboard would cover the sheet's own. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DialogPictureTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private FakeTikTok tikTok;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        Settings.HUSHFEED_LANGUAGE.resetToDefault();
    }

    private void open(Section section, SettingMatch.Element element) {
        FrameLayout cell = tikTok.feed(360, 780);
        View caption = cell.findViewById(tikTok.feedId("CAPTION_IDS"));
        caption.setBackgroundColor(Color.MAGENTA);
        if (section == Section.COMMENT_LIST) tikTok.comments(0, 230, 360, 550, 4);
        EditModeTestScreen.idle(50);
        assertTrue(EditModeTestScreen.open(tikTok.activity));
        EditModeTestScreen.idle(300);
        outline(section).performClick();
        EditModeTestScreen.idle(300);
        pick(SettingMatch.title(tikTok.activity, element));
        EditModeTestScreen.idle(700);
    }

    /** The dialog in a window this high, which is less with the keyboard open. */
    private static ViewGroup dialog(int height) {
        ViewGroup dialog = (ViewGroup) ShadowDialog.getLatestDialog().getWindow().getDecorView();
        dialog.measure(View.MeasureSpec.makeMeasureSpec(dialog.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
        dialog.layout(0, 0, dialog.getMeasuredWidth(), dialog.getMeasuredHeight());
        return dialog;
    }

    private static Rect in(ViewGroup dialog, View view) {
        Rect at = new Rect(0, 0, view.getWidth(), view.getHeight());
        dialog.offsetDescendantRectToMyCoords(view, at);
        return at;
    }

    private static void close() {
        ShadowDialog.getLatestDialog().dismiss();
        EditMode.close();
        EditModeTestScreen.idle(300);
    }

    @Test public void numbersTextsAndColorsHaveItUnderTheirTitle() {
        Object[][] settings = {
                {Section.VIDEO_INFO, SettingMatch.Element.CAPTION, "Description text size"},
                {Section.VIDEO_ACTIONS, SettingMatch.Element.LIKE, "Like color"},
                {Section.COMMENT_LIST, SettingMatch.Element.COMMENT_NAME, "Highlighted commenters"},
        };
        for (Object[] setting : settings) {
            String title = (String) setting[2];
            open((Section) setting[0], (SettingMatch.Element) setting[1]);
            tap(title);
            if (title.equals("Like color")) {
                ListView choices = ((AlertDialog) ShadowDialog.getLatestDialog()).getListView();
                assertEquals("a choice covers no keyboard", 0, all(dialog(700), DialogPicture.class).size());
                int custom = choices.getCount() - 1;
                choices.performItemClick(choices.getChildAt(custom), custom, custom);
                EditModeTestScreen.idle(50);
            }
            ViewGroup dialog = dialog(700);
            assertEquals(title, 1, all(dialog, DialogPicture.class).size());
            Rect picture = in(dialog, all(dialog, PinnedPreview.class).get(0)), name = in(dialog, EditModeWindowTest.withText(dialog, title));
            assertTrue(title + " " + name + " " + picture, name.bottom <= picture.top && picture.top < name.bottom + 24);
            assertEquals(title, PinnedPreview.HEIGHT_DP + 14, picture.height());
            assertTrue(title, picture.bottom <= in(dialog, all(dialog, EditText.class).get(0)).top);
            close();
        }
    }

    @Test public void itShowsWhatTheSettingIsAbout() {
        open(Section.VIDEO_INFO, SettingMatch.Element.CAPTION);
        tap("Description text size");
        ViewGroup dialog = dialog(480);
        View picture = all(dialog, PinnedPreview.class).get(0);
        assertEquals("Caption", ((ViewGroup) picture).getChildAt(0).getContentDescription().toString());
        Bitmap drawn = Bitmap.createBitmap(picture.getWidth(), picture.getHeight(), Bitmap.Config.ARGB_8888);
        picture.draw(new Canvas(drawn));
        int found = 0;
        for (int x = 0; x < drawn.getWidth(); x++) for (int y = 0; y < drawn.getHeight(); y++) if (drawn.getPixel(x, y) == Color.MAGENTA) found++;
        assertTrue(found + " of its pixels", found > 1000);
        close();
    }

    @Test public void whatIsntOnTheScreenHasNone() {
        open(Section.VIDEO, SettingMatch.Element.CAPTIONS);
        tap("Caption height");
        ViewGroup dialog = dialog(700);
        assertEquals(1, all(dialog, EditText.class).size());
        assertEquals(0, all(dialog, DialogPicture.class).size());
        close();
    }

    /** From a whole phone down to {@code lowest}, with a picture from {@code least} on. A keyboard leaves about 450. */
    private void theFieldComesFirst(int least, int lowest) throws Exception {
        for (String language : L10n.PICK_VALUES) {
            Settings.HUSHFEED_LANGUAGE.save(language);
            open(Section.VIDEO_INFO, SettingMatch.Element.CAPTION);
            tap(L10n.t(tikTok.activity, "Description text size"));
            for (int height = 720; height >= lowest; height -= 40) {
                ViewGroup dialog = dialog(height);
                View field = all(dialog, EditText.class).get(0), box = (View) field.getParent();
                Rect picture = in(dialog, all(dialog, PinnedPreview.class).get(0));
                String where = language + " in " + height + ": " + picture + " over " + in(dialog, field);
                assertTrue(where, picture.height() == 0 || picture.height() >= 40 + 14);
                assertTrue(where, picture.height() > 0 || height < least);
                assertTrue(where, field.getHeight() >= 48 && field.getBottom() <= box.getHeight() - box.getPaddingBottom());
                for (TextView text : all(dialog, TextView.class)) {
                    if (text != field && text.isShown() && !text.canScrollVertically(1)) assertTrue(where, text.getHeight() > 0);
                }
            }
            close();
            settle();
        }
    }

    @Test public void theFieldStaysWholeWithTheKeyboardOpen() throws Exception {
        theFieldComesFirst(320, 240);
    }

    @Test public void soItDoesInLargeText() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        theFieldComesFirst(440, 320);
    }
}
