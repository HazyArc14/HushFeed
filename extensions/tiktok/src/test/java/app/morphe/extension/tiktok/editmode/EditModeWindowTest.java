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
import android.app.FragmentManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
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
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.shared.settings.PausedProcess;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.live.ScreenRecordConsentActivity;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.OpenEditModePreference;
import app.morphe.extension.tiktok.wellbeing.SessionLockOverlay;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.profile.business.profile.tab.AwemeListFragmentImpl;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowToast;
import org.robolectric.util.ReflectionHelpers;

import java.lang.ref.WeakReference;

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
        assertSaysOnce("Edit mode couldn't open here. Use Hushfeed settings.");
    }

    @Test public void aScreenThatCantBeReadAnyMoreClosesItToo() {
        Dialog dialog = open();
        ShadowToast.reset();
        screen.addContentView(new View(screen) {
            @Override public boolean getGlobalVisibleRect(Rect rect, Point offset) {
                throw new IllegalStateException("unreadable");
            }
        }, new ViewGroup.LayoutParams(200, 200));
        EditModeTestScreen.idle(100);
        assertClosed(dialog);
        assertSaysOnce("Edit mode couldn't open here. Use Hushfeed settings.");
    }

    private static void assertSaysOnce(String notice) {
        assertEquals(notice, ShadowToast.getTextOfLatestToast());
        assertEquals(1, ShadowToast.shownToastCount());
    }

    /** A TikTok screen that doesn't give {@code what} to anything that runs in the method {@code asking}. */
    public static final class Refusing extends Activity {
        private String asking = "", what = "";

        private void check(String call) {
            if (!call.equals(what)) return;
            for (StackTraceElement each : new Throwable().getStackTrace()) {
                if (each.getMethodName().equals(asking)) throw new IllegalStateException("refused");
            }
        }

        @Override public Window getWindow() {
            check("getWindow");
            return super.getWindow();
        }

        @Override public FragmentManager getFragmentManager() {
            check("getFragmentManager");
            return super.getFragmentManager();
        }

        @Override public Resources getResources() {
            check("getResources");
            return super.getResources();
        }
    }

    @Test public void aWindowThatCantBeBuiltLeavesNothingBehind() {
        ActivityController<Refusing> controller = EditModeTestScreen.show(Refusing.class);
        Refusing screen = controller.get();
        for (String[] refused : new String[][] {{"onCreateView", "getWindow"}, {"show", "getFragmentManager"}}) {
            ShadowToast.reset();
            screen.asking = refused[0];
            screen.what = refused[1];
            EditModeTestScreen.open(screen);
            assertFalse(EditMode.isOpen());
            screen.what = "";
            assertNull(screen.getFragmentManager().findFragmentByTag(EditModeWindow.TAG));
            assertSaysOnce("Edit mode couldn't open here. Use Hushfeed settings.");
        }
        controller.pause().stop().restart().start().resume();
        assertTrue("TikTok's fragments still work", EditModeTestScreen.open(screen));
        assertTrue(EditModeWindow.shown().getDialog().isShowing());
    }

    @Test public void theLogSaysWhereItCouldntOpenAndNothingTheUserSees() {
        Refusing screen = EditModeTestScreen.show(Refusing.class).get();
        FrameLayout page = FakeTikTok.page(new FrameLayout(screen), new AwemeListFragmentImpl(screen));
        TextView caption = new TextView(screen);
        caption.setText("a private caption");
        page.addView(caption);
        screen.setContentView(page);
        ShadowLog.clear();
        screen.asking = "show";
        screen.what = "getFragmentManager";
        EditModeTestScreen.open(screen);
        StringBuilder log = new StringBuilder();
        for (ShadowLog.LogItem line : ShadowLog.getLogs()) if (line.tag.startsWith("morphe")) log.append(line.msg).append('\n');
        for (String said : new String[] {"refused", Refusing.class.getName(), AwemeListFragmentImpl.class.getName()}) {
            assertTrue(said + " in " + log, log.indexOf(said) >= 0);
        }
        assertFalse(log.indexOf("private caption") >= 0);
    }

    @Test public void nothingIsSaidWhereItStaysShutOnPurpose() {
        Settings.EDIT_MODE.save(false);
        assertFalse(EditModeTestScreen.open(screen));
        Settings.EDIT_MODE.save(true);
        PausedProcess.set(true);
        assertFalse(EditModeTestScreen.open(screen));
        PausedProcess.set(false);
        View panel = new View(screen);
        screen.addContentView(panel, new ViewGroup.LayoutParams(200, 200));
        ReflectionHelpers.setStaticField(SessionLockOverlay.class, "overlayReference", new WeakReference<>(panel));
        assertFalse(EditModeTestScreen.open(screen));
        ReflectionHelpers.setStaticField(SessionLockOverlay.class, "overlayReference", new WeakReference<>(null));
        open();
        assertFalse(EditModeTestScreen.open(screen));
        EditMode.close();
        screen.finish();
        assertFalse(EditModeTestScreen.open(screen));
        assertEquals(0, ShadowToast.shownToastCount());
    }

    @Test public void aSectionThatCantOpenSaysSoAndLeavesTheOutlines() {
        Refusing screen = EditModeTestScreen.show(Refusing.class).get();
        assertTrue(EditModeTestScreen.open(screen));
        ShadowToast.reset();
        screen.asking = "syncDarkMode";
        screen.what = "getResources";
        EditModeWindow.shown().open(EditScreens.Section.VIDEO, null);
        EditModeTestScreen.idle(50);
        assertSaysOnce("Settings couldn't open");
        assertTrue(EditMode.isOpen());
        assertTrue(EditModeWindow.shown().takesPicks());
    }

    @Test public void anErrorBehindATapDoesntReachTikTok() {
        Runnable fails = () -> {
            throw new IllegalStateException("broken");
        };
        assertTrue(new ElementTile(screen, "Like", fails).performClick());
        assertTrue(TitleRow.action(screen, "Save", true, fails).performClick());
        EditModeBar bar = new EditModeBar(screen, () -> { }, fails, fails, fails);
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
