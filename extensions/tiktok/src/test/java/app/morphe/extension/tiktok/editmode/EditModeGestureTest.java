/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.widget.FrameLayout;

import app.morphe.extension.shared.settings.PausedProcess;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.live.ScreenRecordConsentActivity;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.SettingsStatus;

import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** The two-finger hold: when it opens edit mode, and what TikTok gets of the touch around it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28, 35})
public class EditModeGestureTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();

    private static final int DOWN = MotionEvent.ACTION_DOWN, JOIN = MotionEvent.ACTION_POINTER_DOWN,
            MOVE = MotionEvent.ACTION_MOVE, LEAVE = MotionEvent.ACTION_POINTER_UP, UP = MotionEvent.ACTION_UP,
            CANCEL = MotionEvent.ACTION_CANCEL;

    private final List<Integer> got = new ArrayList<>();
    private ActivityController<MainActivity> controller;
    private Activity screen;
    private EditModeTestScreen.Fingers fingers;

    @Before public void setUp() {
        controller = EditModeTestScreen.show(MainActivity.class);
        screen = controller.get();
        screen.getWindow().setCallback(writingDown(screen));
        EditMode.resumed(screen);
        fingers = new EditModeTestScreen.Fingers(screen);
    }

    @After public void tearDown() {
        EditModeTestScreen.reset();
        Settings.EDIT_MODE.resetToDefault();
        PausedProcess.set(false);
    }

    /** TikTok's screen, with each touch event that reaches it written down. */
    private Window.Callback writingDown(Window.Callback tikTok) {
        return (Window.Callback) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                    if ("dispatchTouchEvent".equals(method.getName())) got.add(((MotionEvent) args[0]).getActionMasked());
                    return method.invoke(tikTok, args);
                });
    }

    private void land(long apart) {
        fingers.down(100, 300);
        EditModeTestScreen.idle(apart);
        fingers.join(100, 300, 200, 300);
    }

    private void assertGot(Integer... actions) {
        assertEquals(List.of(actions), got);
    }

    @Test public void opensAtOneSecondWithATickAndOneCancelAndSwallowsTheRest() {
        land(40);
        EditModeTestScreen.idle(999);
        assertFalse("a second isn't up", EditMode.isOpen());
        EditModeTestScreen.idle(1);
        assertTrue(EditMode.isOpen());
        assertEquals(HapticFeedbackConstants.LONG_PRESS,
                Shadows.shadowOf(screen.getWindow().getDecorView()).lastHapticFeedbackPerformed());

        fingers.move(130, 400, 230, 400);
        fingers.lift(1, 130, 400, 230, 400);
        fingers.up(130, 400);
        assertGot(DOWN, CANCEL);

        EditModeTestScreen.reset();
        SettingsStatus.editModeEnabled = true;
        fingers.down(100, 300);
        fingers.up(100, 300);
        assertGot(DOWN, CANCEL, DOWN, UP);
    }

    @Test public void aSecondFingerThatJoinsLaterOpensItTooAndTikTokGetsOneCancel() {
        land(300);
        EditModeTestScreen.idle(999);
        fingers.move(102, 301, 201, 299);
        assertFalse(EditMode.isOpen());
        EditModeTestScreen.idle(1);
        assertTrue(EditMode.isOpen());
        fingers.lift(0, 100, 300, 200, 300);
        fingers.up(200, 300);
        assertGot(DOWN, JOIN, MOVE, CANCEL);
    }

    @Test public void oneFingerAThirdOneAMoveOrALiftNeverOpenIt() {
        fingers.down(100, 300);
        EditModeTestScreen.idle(3_000);
        fingers.up(100, 300);
        assertGot(DOWN, UP);
        for (long apart : new long[]{40, 300}) {
            got.clear();
            land(apart);
            EditModeTestScreen.idle(500);
            fingers.join(100, 300, 200, 300, 300, 300);
            EditModeTestScreen.idle(3_000);
            assertFalse("a third finger", EditMode.isOpen());
            assertEquals("TikTok has all three fingers", JOIN, (int) got.get(got.size() - 1));
            assertEquals(JOIN, (int) got.get(got.size() - 2));

            int far = ViewConfiguration.get(screen).getScaledTouchSlop() + 1;
            land(apart);
            fingers.move(100, 300, 200, 300 + far);
            EditModeTestScreen.idle(3_000);
            assertFalse("a move", EditMode.isOpen());

            land(apart);
            EditModeTestScreen.idle(900);
            fingers.lift(1, 100, 300, 200, 300);
            EditModeTestScreen.idle(3_000);
            assertFalse("a lift", EditMode.isOpen());
        }
    }

    @Test public void aFirstFingerThatSlidBeforeTheSecondLandedIsNoHold() {
        fingers.down(100, 300);
        fingers.move(100, 200);
        fingers.join(100, 200, 200, 300);
        EditModeTestScreen.idle(3_000);
        assertFalse(EditMode.isOpen());
        assertGot(DOWN, MOVE, JOIN);
    }

    @Test public void aTwoFingerTapGoesBackToTikTokAndAnAbandonedHoldDoesNot() {
        land(40);
        EditModeTestScreen.idle(80);
        fingers.lift(1, 100, 300, 200, 300);
        fingers.up(100, 300);
        assertGot(DOWN, CANCEL, DOWN, JOIN, LEAVE, UP);

        got.clear();
        land(40);
        EditModeTestScreen.idle(700);
        fingers.lift(1, 100, 300, 200, 300);
        fingers.up(100, 300);
        assertGot(DOWN, CANCEL);
    }

    /** A plain view's own hold, as on a comment, an inbox row or one of the buttons beside a video. */
    @Test public void aViewsOwnHoldStaysQuietUnderATwoFingerHoldAndWorksUnderOneFinger() {
        List<View> held = new ArrayList<>();
        View row = new View(screen);
        row.setOnLongClickListener(held::add);
        screen.setContentView(row, new FrameLayout.LayoutParams(400, 800));
        EditModeTestScreen.idle(50);

        Settings.EDIT_MODE.save(false);
        land(40);
        EditModeTestScreen.idle(999);
        assertEquals("Android lets the hold go on under a second finger", 1, held.size());
        fingers.up(100, 300);

        Settings.EDIT_MODE.save(true);
        held.clear();
        land(40);
        EditModeTestScreen.idle(1_000);
        assertTrue(EditMode.isOpen());
        assertTrue("the row's hold came through", held.isEmpty());
        fingers.up(100, 300);
        EditMode.close();

        fingers.down(100, 300);
        EditModeTestScreen.idle(1_000);
        assertEquals(1, held.size());
    }

    @Test public void aPinchThatStartsWithStillFingersStillZooms() {
        float[] zoom = {1f};
        ScaleGestureDetector scale = new ScaleGestureDetector(screen, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                zoom[0] *= detector.getScaleFactor();
                return true;
            }
        });
        int[] held = {0};
        GestureDetector hold = new GestureDetector(screen, new GestureDetector.SimpleOnGestureListener() {
            @Override public void onLongPress(MotionEvent event) { held[0]++; }
        });
        View video = new View(screen) {
            @Override public boolean onTouchEvent(MotionEvent event) {
                scale.onTouchEvent(event);
                hold.onTouchEvent(event);
                return true;
            }
        };
        screen.setContentView(video, new FrameLayout.LayoutParams(1_000, 1_000));
        EditModeTestScreen.idle(50);

        fingers.down(200, 300);
        EditModeTestScreen.idle(30);
        fingers.join(200, 300, 300, 300);
        EditModeTestScreen.idle(120);
        for (int step = 1; step <= 10; step++) {
            fingers.move(200 - 15 * step, 300, 300 + 15 * step, 300);
            EditModeTestScreen.idle(16);
        }
        assertTrue("zoomed " + zoom[0], zoom[0] > 2f);
        EditModeTestScreen.idle(2_000);
        assertFalse(EditMode.isOpen());
        assertEquals("the video's hold", 0, held[0]);
    }

    /** TikTok's own menu opens for the first finger at 300 ms and takes the focus. */
    @Test public void aMenuThatOpenedForTheFirstFingerKeepsEditModeShut() {
        land(300);
        controller.windowFocusChanged(false);
        EditModeTestScreen.idle(2_000);
        assertFalse(EditMode.isOpen());
        fingers.lift(1, 100, 300, 200, 300);
        fingers.up(100, 300);
        assertGot(DOWN, JOIN, LEAVE, UP);
    }

    @Test public void switchedOffOrPausedNothingOpensAndEveryTouchPasses() {
        Settings.EDIT_MODE.save(false);
        assertPassesUntouched();
        Settings.EDIT_MODE.save(true);
        PausedProcess.set(true);
        assertPassesUntouched();
        PausedProcess.set(false);
        SettingsStatus.editModeEnabled = false;
        assertPassesUntouched();
    }

    private void assertPassesUntouched() {
        got.clear();
        land(40);
        EditModeTestScreen.idle(2_000);
        fingers.move(100, 300, 200, 300);
        fingers.lift(1, 100, 300, 200, 300);
        fingers.up(100, 300);
        assertFalse(EditMode.isOpen());
        assertGot(DOWN, JOIN, MOVE, LEAVE, UP);
    }

    @Test public void eachScreenIsWrappedOnceAndHushfeedsOwnPagesNever() {
        Window.Callback wrapped = screen.getWindow().getCallback();
        EditMode.resumed(screen);
        assertSame(wrapped, screen.getWindow().getCallback());

        Activity settings = Robolectric.buildActivity(MainActivity.class, new Intent().putExtra("morphe", true)).setup().get();
        EditMode.resumed(settings);
        assertSame(settings, settings.getWindow().getCallback());
        Activity helper = Robolectric.buildActivity(ScreenRecordConsentActivity.class).get();
        EditMode.resumed(helper);
        assertSame(helper, helper.getWindow().getCallback());
    }

    @Test public void aScreenOpenedWhileItWasOffIsLeftAlone() {
        Settings.EDIT_MODE.save(false);
        Activity other = EditModeTestScreen.show(MainActivity.class).get();
        EditMode.resumed(other);
        assertSame(other, other.getWindow().getCallback());
    }
}
