/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import app.morphe.extension.tiktok.blockauthor.OverlayGlyphDrawable;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.List;

/** What the bar shrinks to while the picker is on. It can be dragged off whatever it's over. */
final class PickerControl extends LinearLayout {
    private static final int EDGE_DP = 8;

    /** Where the keyboard goes when the picker is turned on. */
    final View finger;
    private final int slop;
    /** The share of the free room on its left and above it, so a turned phone keeps it where it was. */
    private float across, down;
    private boolean placed;
    private Rect area = new Rect();
    private float downX, downY, startX, startY;
    private boolean dragged;

    PickerControl(Context context, Runnable onList, Runnable onBack) {
        super(context);
        setBackground(SettingsUi.overlayBanner(context));
        setLayoutParams(new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));
        finger = EditModeBar.finger(context, true, onList);
        addView(finger);
        addView(EditModeBar.icon(context, OverlayGlyphDrawable.Shape.CROSS, SettingsUi.OVERLAY_TEXT,
                L10n.t(context, "Back to the outlines"), onBack));
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    /** Stays where it was put, within {@code area}. The first time that's low on a side, off what's {@code taken}. */
    void place(Rect area, List<Rect> taken) {
        this.area = area;
        if (!placed) {
            placed = true;
            measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            findPlace(taken);
        }
        move();
    }

    private void findPlace(List<Rect> taken) {
        int edge = SettingsUi.dp(getContext(), EDGE_DP), width = getMeasuredWidth(), height = getMeasuredHeight();
        long least = Long.MAX_VALUE;
        for (int top = area.bottom - edge - height; top >= area.top + edge; top -= edge) {
            for (int left : new int[] {area.right - edge - width, area.left + edge}) {
                Rect at = new Rect(left, top, left + width, top + height);
                long covered = 0;
                for (Rect each : taken) if (Rect.intersects(at, each)) covered += covered(at, each);
                if (covered >= least) continue;
                least = covered;
                keep(left, top);
            }
        }
    }

    private static long covered(Rect one, Rect other) {
        Rect both = new Rect(one);
        return both.intersect(other) ? ElementFinder.size(both) : 0;
    }

    private void keep(float left, float top) {
        across = share(left - area.left, area.width() - getMeasuredWidth());
        down = share(top - area.top, area.height() - getMeasuredHeight());
    }

    private static float share(float part, int all) {
        return all <= 0 ? 0 : Math.max(0, Math.min(1, part / all));
    }

    private void move() {
        setTranslationX(area.left + across * Math.max(0, area.width() - getMeasuredWidth()));
        setTranslationY(area.top + down * Math.max(0, area.height() - getMeasuredHeight()));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return drag(event);
    }

    @SuppressLint("ClickableViewAccessibility") // What it does with a touch is only for a finger. The rest is on its buttons.
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        drag(event);
        return true;
    }

    /** From where a finger has gone further than a tap does, it moves the control and taps nothing on it. */
    private boolean drag(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            dragged = false;
            downX = event.getRawX();
            downY = event.getRawY();
            startX = getTranslationX();
            startY = getTranslationY();
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float byX = event.getRawX() - downX, byY = event.getRawY() - downY;
            dragged |= Math.hypot(byX, byY) > slop;
            if (dragged) {
                keep(startX + byX, startY + byY);
                move();
            }
        }
        return dragged;
    }
}
