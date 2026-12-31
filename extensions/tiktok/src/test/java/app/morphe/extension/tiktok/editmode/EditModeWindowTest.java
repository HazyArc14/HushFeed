/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.preference.Preference;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.TextView;

import app.morphe.extension.shared.settings.PausedProcess;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.live.ScreenRecordConsentActivity;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.OpenEditModePreference;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

/** Edit mode's window: over which screens it opens, and everything that closes it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 28, 35})
public class EditModeWindowTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();

    private ActivityController<MainActivity> controller;
    private Activity screen;

    @Before public void setUp() {
        controller = EditModeTestScreen.show(MainActivity.class);
        screen = controller.get();
    }

    @After public void tearDown() {
        EditModeTestScreen.reset();
        PausedProcess.set(false);
        Settings.EDIT_MODE.resetToDefault();
    }

    private Dialog open() {
        assertTrue(EditModeTestScreen.open(screen));
        Dialog dialog = EditModeWindow.shown().getDialog();
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private void assertClosed(Dialog dialog) {
        EditModeTestScreen.idle(0);
        assertFalse(EditMode.isOpen());
        assertFalse(dialog.isShowing());
        assertNull(screen.getFragmentManager().findFragmentByTag(EditModeWindow.TAG));
    }

    static TextView withText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            TextView found = withText(((ViewGroup) view).getChildAt(i), text);
            if (found != null) return found;
        }
        return null;
    }

    @Test public void theWindowCoversTheScreenDimsItLightlyAndSaysItsNameToAReader() {
        Dialog dialog = open();
        WindowManager.LayoutParams at = dialog.getWindow().getAttributes();
        assertEquals("Edit mode", String.valueOf(at.getTitle()));
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, at.width);
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, at.height);
        assertTrue((at.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0);
        assertEquals(0.35f, at.dimAmount, 0.01f);
        assertFalse(screen.isFinishing());
    }

    @Test public void aScreenKeptOutOfScreenshotsKeepsItOutToo() {
        Dialog dialog = open();
        assertEquals(0, dialog.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE);
        EditMode.close();
        assertClosed(dialog);
        screen.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        assertTrue((open().getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
    }

    @Test @Config(sdk = 35) public void aBarThatWasHiddenStaysHidden() {
        screen.getWindow().getInsetsController().hide(WindowInsets.Type.statusBars());
        EditModeTestScreen.idle(0);
        View window = open().getWindow().getDecorView();
        EditModeTestScreen.idle(100);
        assertFalse(window.getRootWindowInsets().isVisible(WindowInsets.Type.statusBars()));
        assertTrue(window.getRootWindowInsets().isVisible(WindowInsets.Type.navigationBars()));
    }

    @Test public void doneAndBackCloseIt() {
        Dialog dialog = open();
        TextView done = withText(dialog.getWindow().getDecorView(), "Done");
        float density = screen.getResources().getDisplayMetrics().density;
        assertTrue(done.getMinimumHeight() >= 48 * density && done.getMinimumWidth() >= 48 * density);
        AccessibilityNodeInfo heard = AccessibilityNodeInfo.obtain();
        done.onInitializeAccessibilityNodeInfo(heard);
        assertEquals(Button.class.getName(), String.valueOf(heard.getClassName()));
        done.performClick();
        assertClosed(dialog);

        dialog = open();
        dialog.onBackPressed();
        assertClosed(dialog);
    }

    @Test public void onlyOneOpensAtATimeAndNoneOnAScreenThatsLeaving() {
        Dialog dialog = open();
        assertFalse(EditModeTestScreen.open(screen));
        assertSame(dialog, EditModeWindow.shown().getDialog());
        EditMode.close();
        assertClosed(dialog);
        screen.finish();
        assertFalse(EditModeTestScreen.open(screen));
    }

    @Test public void theSmallWindowAnotherScreenAndTheScreenGoingAwayCloseIt() {
        Dialog dialog = open();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            EditModeWindow.shown().onPictureInPictureModeChanged(true, new Configuration());
            assertClosed(dialog);
            dialog = open();
        }

        Activity video = EditModeTestScreen.show(DetailActivity.class).get();
        EditMode.resumed(video);
        assertClosed(dialog);

        dialog = open();
        controller.pause().stop().destroy();
        EditModeTestScreen.idle(0);
        assertFalse(EditMode.isOpen());
        assertFalse(dialog.isShowing());
    }

    @Test public void comingBackToTheSameScreenAndHushfeedsOwnHelpersKeepIt() {
        Dialog dialog = open();
        controller.pause().stop().restart().start().resume();
        EditMode.resumed(screen);
        EditMode.resumed(Robolectric.buildActivity(ScreenRecordConsentActivity.class).get());
        EditModeTestScreen.idle(0);
        assertSame(dialog, EditModeWindow.shown().getDialog());
        assertTrue(dialog.isShowing());
    }

    @Test public void aRebuiltScreenComesBackWithoutIt() {
        Dialog dialog = open();
        controller.recreate();
        EditModeTestScreen.idle(0);
        assertFalse(EditMode.isOpen());
        assertFalse(dialog.isShowing());
        assertNotSame(screen, controller.get());
        assertNull(controller.get().getFragmentManager().findFragmentByTag(EditModeWindow.TAG));
    }

    @Test public void aScreenThatCantBeReadClosesIt() {
        screen.addContentView(new View(screen) {
            @Override public boolean getGlobalVisibleRect(Rect rect, Point offset) {
                throw new IllegalStateException("unreadable");
            }
        }, new ViewGroup.LayoutParams(200, 200));
        EditModeTestScreen.idle(50);
        EditModeTestScreen.open(screen);
        assertFalse("it would take every touch and show nothing", EditMode.isOpen());
        assertNull(screen.getFragmentManager().findFragmentByTag(EditModeWindow.TAG));
        assertFalse(screen.isFinishing());
    }

    /** A TikTok screen that's in the way of building edit mode's window. */
    public static final class Refusing extends Activity {
        private boolean refuses;

        @Override public Window getWindow() {
            for (StackTraceElement call : new Throwable().getStackTrace()) {
                if (refuses && call.getMethodName().equals("onCreateView")) throw new IllegalStateException("refused");
            }
            return super.getWindow();
        }
    }

    @Test public void aWindowThatCantBeBuiltLeavesNothingBehind() {
        ActivityController<Refusing> controller = EditModeTestScreen.show(Refusing.class);
        Refusing screen = controller.get();
        screen.refuses = true;
        EditModeTestScreen.open(screen);
        assertFalse(EditMode.isOpen());
        assertNull(screen.getFragmentManager().findFragmentByTag(EditModeWindow.TAG));
        controller.pause().stop().restart().start().resume();
        screen.refuses = false;
        assertTrue("TikTok's fragments still work", EditModeTestScreen.open(screen));
        assertTrue(EditModeWindow.shown().getDialog().isShowing());
    }

    @Test public void anErrorBehindATapDoesntReachTikTok() {
        Runnable fails = () -> {
            throw new IllegalStateException("broken");
        };
        assertTrue(new ElementTile(screen, "Like", fails).performClick());
        assertTrue(TitleRow.action(screen, "Save", true, fails).performClick());
        EditModeBar bar = new EditModeBar(screen, fails, fails, fails);
        assertTrue(bar.finger.performClick());
        assertTrue(withText(bar, "More settings").performClick());
        assertTrue(withText(bar, "Done").performClick());
    }

    @Test public void theSettingsRowClosesTheSettingsAndOpensItOnTheScreenBehind() {
        Activity settings = Robolectric.buildActivity(MainActivity.class, new Intent().putExtra("morphe", true)).setup().get();
        assertTrue(tap(new OpenEditModePreference(settings)));
        assertTrue(settings.isFinishing());
        EditMode.resumed(settings);
        EditModeTestScreen.idle(0);
        assertFalse("not over the settings themselves", EditMode.isOpen());
        EditMode.resumed(screen);
        EditModeTestScreen.idle(0);
        assertNotNull(EditModeWindow.shown());
        assertSame(screen, EditModeWindow.shown().getActivity());

        EditMode.close();
        EditMode.resumed(screen);
        EditModeTestScreen.idle(0);
        assertFalse("only once", EditMode.isOpen());
    }

    @Test public void theSettingsRowsAskRunsOut() {
        Activity settings = Robolectric.buildActivity(MainActivity.class, new Intent().putExtra("morphe", true)).setup().get();
        tap(new OpenEditModePreference(settings));
        EditModeTestScreen.idle(10_000);
        EditMode.resumed(screen);
        EditModeTestScreen.idle(0);
        assertFalse(EditMode.isOpen());
    }

    @Test public void theSettingsRowSaysWhyItCantOpen() {
        OpenEditModePreference row = new OpenEditModePreference(screen);
        Settings.EDIT_MODE.save(false);
        tap(row);
        assertEquals("Turn on Edit mode first", ShadowToast.getTextOfLatestToast());
        Settings.EDIT_MODE.save(true);
        PausedProcess.set(true);
        tap(row);
        assertEquals("Hushfeed is paused", ShadowToast.getTextOfLatestToast());
        assertFalse(screen.isFinishing());
    }

    @SuppressWarnings("deprecation")
    private static boolean tap(Preference row) {
        return row.getOnPreferenceClickListener().onPreferenceClick(row);
    }
}
