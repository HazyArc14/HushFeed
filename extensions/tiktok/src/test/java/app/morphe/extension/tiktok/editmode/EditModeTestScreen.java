/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;

import app.morphe.extension.tiktok.settings.SettingsStatus;

import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

import java.time.Duration;

/** A TikTok screen in front, fingers for it, and edit mode over it, for the tests of every package. */
public final class EditModeTestScreen {
    private EditModeTestScreen() {
    }

    /** A screen that's shown and has the window focus, with the Edit mode patch in. */
    public static <T extends Activity> ActivityController<T> show(Class<T> type) {
        SettingsStatus.editModeEnabled = true;
        return Robolectric.buildActivity(type).setup().visible().windowFocusChanged(true);
    }

    public static boolean open(Activity activity) {
        SettingsStatus.editModeEnabled = true;
        boolean opened = EditMode.open(activity);
        idle(0);
        return opened;
    }

    /** What a test that opened edit mode leaves behind goes with this. */
    public static void reset() {
        EditMode.resetForTests();
        idle(0);
        SettingsStatus.editModeEnabled = false;
    }

    static void idle(long millis) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    /** A touch of up to three fingers on a window, given as x, y pairs. */
    static final class Fingers {
        private final Activity activity;
        private long downAt;

        Fingers(Activity activity) {
            this.activity = activity;
        }

        void down(float... at) {
            downAt = SystemClock.uptimeMillis();
            send(MotionEvent.ACTION_DOWN, at);
        }

        void join(float... at) {
            send(MotionEvent.ACTION_POINTER_DOWN | (at.length / 2 - 1) << MotionEvent.ACTION_POINTER_INDEX_SHIFT, at);
        }

        void move(float... at) {
            send(MotionEvent.ACTION_MOVE, at);
        }

        void lift(int finger, float... at) {
            send(MotionEvent.ACTION_POINTER_UP | finger << MotionEvent.ACTION_POINTER_INDEX_SHIFT, at);
        }

        void up(float... at) {
            send(MotionEvent.ACTION_UP, at);
        }

        private void send(int action, float... at) {
            int count = at.length / 2;
            MotionEvent.PointerProperties[] fingers = new MotionEvent.PointerProperties[count];
            MotionEvent.PointerCoords[] places = new MotionEvent.PointerCoords[count];
            for (int i = 0; i < count; i++) {
                fingers[i] = new MotionEvent.PointerProperties();
                fingers[i].id = i;
                fingers[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
                places[i] = new MotionEvent.PointerCoords();
                places[i].x = at[2 * i];
                places[i].y = at[2 * i + 1];
                places[i].pressure = places[i].size = 1f;
            }
            MotionEvent event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, count, fingers, places,
                    0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
            activity.getWindow().getCallback().dispatchTouchEvent(event);
            event.recycle();
        }
    }
}
