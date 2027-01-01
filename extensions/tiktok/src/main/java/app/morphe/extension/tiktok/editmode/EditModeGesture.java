/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.Window;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.interaction.Haptics;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Two fingers held still on a TikTok screen for a second open edit mode. Fingers that land together
 * are kept from TikTok until one moves, because its long press carries on under a second finger.
 */
final class EditModeGesture {
    static final long HOLD_MS = 1_000L;
    /** Fingers that land this close together are one press. */
    static final long TOGETHER_MS = 150L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Window, Boolean> WRAPPED = new WeakHashMap<>();

    private EditModeGesture() {
    }

    /** Wraps {@code activity}'s window callback once, as the swipe for brightness does. */
    static void sync(Activity activity) {
        try {
            Window window = activity.getWindow();
            if (window == null || WRAPPED.containsKey(window)) return;
            Window.Callback inner = window.getCallback();
            if (inner == null) return;
            window.setCallback(wrap(activity, inner));
            WRAPPED.put(window, Boolean.TRUE);
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not set up the hold for edit mode", ex);
        }
    }

    private static Window.Callback wrap(Activity activity, Window.Callback inner) {
        Touch touch = new Touch(activity, inner);
        InvocationHandler handler = (proxy, method, args) -> {
            try {
                if (args != null && args.length == 1 && args[0] instanceof MotionEvent
                        && "dispatchTouchEvent".equals(method.getName())) {
                    return touch.dispatch((MotionEvent) args[0]);
                }
                return method.invoke(inner, args);
            } catch (InvocationTargetException ex) {
                throw ex.getCause() != null ? ex.getCause() : ex;
            }
        };
        return (Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class}, handler);
    }

    /** One window's touch. Everything here runs on the main thread. */
    static final class Touch {
        private enum State {
            /** Not edit mode's touch. */
            PASSING,
            /** One finger is down and hasn't moved. */
            ONE,
            /** A second finger joined late, so TikTok still gets the touch. */
            JOINED,
            /** Both landed together. TikTok was sent a cancel and waits for a move. */
            KEPT,
            /** The rest of the touch goes nowhere. */
            TAKEN
        }

        private final Activity activity;
        private final Window.Callback inner;
        private final int slop;
        private final Runnable held = this::held;
        private State state = State.PASSING;
        /** Each finger as it landed, to measure moves from and to give the touch back with. */
        private MotionEvent first, second;

        Touch(Activity activity, Window.Callback inner) {
            this.activity = activity;
            this.inner = inner;
            slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        }

        boolean dispatch(MotionEvent event) {
            boolean kept = false;
            try {
                kept = keeps(event);
            } catch (Throwable ex) {
                reset();
                Logger.printException(() -> "Could not follow a touch for edit mode", ex);
            }
            return kept || inner.dispatchTouchEvent(event);
        }

        /** Whether the event stays here instead of going on to TikTok. */
        private boolean keeps(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                reset();
                if (EditMode.enabled()) {
                    first = MotionEvent.obtain(event);
                    state = State.ONE;
                }
                return false;
            }
            switch (state) {
                case ONE:
                    if (action == MotionEvent.ACTION_MOVE && still(event)) return false;
                    if (action != MotionEvent.ACTION_POINTER_DOWN || !still(event)) {
                        reset();
                        return false;
                    }
                    second = MotionEvent.obtain(event);
                    MAIN.postAtTime(held, event.getEventTime() + HOLD_MS);
                    if (event.getEventTime() - event.getDownTime() > TOGETHER_MS) {
                        state = State.JOINED;
                        return false;
                    }
                    state = State.KEPT;
                    cancel(first);
                    return true;
                case JOINED:
                    if (action != MotionEvent.ACTION_MOVE || !still(event)) reset();
                    return false;
                case KEPT:
                    if (action == MotionEvent.ACTION_MOVE && still(event)) return true;
                    if (action == MotionEvent.ACTION_CANCEL) {
                        reset();
                        return true;
                    }
                    if (action == MotionEvent.ACTION_POINTER_UP && still(event)
                            && event.getEventTime() - second.getEventTime() >= ViewConfiguration.getLongPressTimeout()) {
                        // Given back this late it would count as a tap.
                        reset();
                        state = State.TAKEN;
                        return true;
                    }
                    inner.dispatchTouchEvent(first);
                    inner.dispatchTouchEvent(second);
                    reset();
                    return false;
                case TAKEN:
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) reset();
                    return true;
                default:
                    return false;
            }
        }

        private void held() {
            try {
                boolean kept = state == State.KEPT;
                long due = second.getEventTime() + HOLD_MS;
                // A menu of TikTok's own opened for the first finger.
                boolean covered = !activity.hasWindowFocus();
                MotionEvent landed = covered || kept ? null : MotionEvent.obtain(second);
                reset();
                if (covered && !kept) return;
                state = State.TAKEN;
                if (landed != null) {
                    cancel(landed);
                    landed.recycle();
                }
                if (!covered && EditMode.open(activity, due)) {
                    Haptics.performHapticFeedback(activity.getWindow().getDecorView(), HapticFeedbackConstants.LONG_PRESS);
                }
            } catch (Throwable ex) {
                Logger.printException(() -> "Could not open edit mode from a hold", ex);
            }
        }

        /** Whether each finger is still where it landed. */
        private boolean still(MotionEvent event) {
            return still(event, first) && (second == null || still(event, second));
        }

        private boolean still(MotionEvent event, MotionEvent landed) {
            int then = landed.getActionIndex();
            int now = event.findPointerIndex(landed.getPointerId(then));
            return now >= 0 && Math.hypot(event.getX(now) - landed.getX(then),
                    event.getY(now) - landed.getY(then)) <= slop;
        }

        private void cancel(MotionEvent touch) {
            MotionEvent cancel = MotionEvent.obtain(touch);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            try {
                inner.dispatchTouchEvent(cancel);
            } finally {
                cancel.recycle();
            }
        }

        private void reset() {
            MAIN.removeCallbacks(held);
            state = State.PASSING;
            if (first != null) first.recycle();
            if (second != null) second.recycle();
            first = second = null;
        }
    }
}
