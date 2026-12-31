/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.settings.SettingsStatus;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;

import org.junit.Assert;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** A TikTok screen in front, fingers for it, and edit mode over it, for the tests of every package. */
public final class EditModeTestScreen {
    private static final Map<Field, Boolean> PATCHES = new LinkedHashMap<>();

    private EditModeTestScreen() {
    }

    /** As if every patch in the bundle were picked, so every settings page has its rows. */
    public static void withEveryPatch() throws ReflectiveOperationException {
        for (Field field : SettingsStatus.class.getDeclaredFields()) {
            if (field.getType() != boolean.class || !Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            PATCHES.putIfAbsent(field, field.getBoolean(null));
            field.setBoolean(null, true);
        }
    }

    /** A screen that's shown and has the window focus, with the Edit mode patch in. */
    public static <T extends Activity> ActivityController<T> show(Class<T> type) {
        SettingsStatus.editModeEnabled = true;
        return Robolectric.buildActivity(type).setup().visible().windowFocusChanged(true);
    }

    /** The way it opens after the first time, without its hint. */
    public static boolean open(Activity activity) {
        Setting.preferences.preferences.edit().putBoolean(EditModeWindow.HINT_SEEN, true).commit();
        return openAsItIs(activity);
    }

    static boolean openAsItIs(Activity activity) {
        SettingsStatus.editModeEnabled = true;
        boolean opened = EditMode.open(activity);
        idle(0);
        return opened;
    }

    /** Its button in the bar. */
    public static void done() {
        EditModeWindowTest.withText(EditModeWindow.shown().getView(), "Done").performClick();
        idle(0);
    }

    /** What a test that opened edit mode leaves behind goes with this. */
    public static void reset() {
        EditMode.resetForTests();
        idle(0);
        SettingsPageRows.resetForTests();
        ReflectionHelpers.setStaticField(Utils.class, "isDarkModeEnabled", null);
        SettingsStatus.editModeEnabled = false;
        try {
            for (Map.Entry<Field, Boolean> patch : PATCHES.entrySet()) patch.getKey().setBoolean(null, patch.getValue());
        } catch (IllegalAccessException ex) {
            throw new AssertionError(ex);
        }
        PATCHES.clear();
    }

    static void idle(long millis) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    /** A key goes to the view with the focus, and one it has no use for moves the focus. */
    static void press(int key) {
        Dialog window = EditModeWindow.shown().getDialog();
        View on = window.getCurrentFocus();
        if (!window.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key))) {
            int direction = key == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP
                    : key == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                    : key == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : View.FOCUS_FORWARD;
            View next = on.focusSearch(direction);
            if (next != null) next.requestFocus(direction);
        }
        window.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        idle(50);
    }

    /** Fails unless some of {@code button} changes by 3 to 1 or more with the focus on it. */
    static void assertShowsFocus(View button) {
        Assert.assertTrue(button.requestFocus());
        Bitmap with = picture(button);
        button.setFocusable(false);
        Bitmap without = picture(button);
        button.setFocusable(true);
        double most = 1;
        for (int x = 0; x < with.getWidth(); x++) {
            for (int y = 0; y < with.getHeight(); y++) {
                double one = Color.luminance(with.getPixel(x, y)), other = Color.luminance(without.getPixel(x, y));
                most = Math.max(most, (Math.max(one, other) + 0.05) / (Math.min(one, other) + 0.05));
            }
        }
        Assert.assertTrue(button + " changes by " + most, most >= 3);
    }

    /** With what's behind it in its window. */
    private static Bitmap picture(View button) {
        int[] at = new int[2];
        button.getLocationInWindow(at);
        Bitmap picture = Bitmap.createBitmap(button.getWidth(), button.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.translate(-at[0], -at[1]);
        button.getRootView().draw(canvas);
        return picture;
    }

    /** A touch of up to three fingers on a window, given as x, y pairs. */
    static final class Fingers {
        private final Window window;
        private long downAt;

        Fingers(Activity activity) {
            window = activity.getWindow();
        }

        /** On edit mode's own window, which is over TikTok's. */
        Fingers() {
            window = EditModeWindow.shown().getDialog().getWindow();
        }

        /** Android 6 counts any time at all as a long press here. */
        void tap(float x, float y) {
            down(x, y);
            up(x, y);
            idle(50);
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
            window.getCallback().dispatchTouchEvent(event);
            event.recycle();
        }
    }
}
