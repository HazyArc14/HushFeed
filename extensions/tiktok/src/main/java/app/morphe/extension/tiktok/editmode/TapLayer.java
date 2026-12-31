/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Lies where TikTok's window does and takes the taps that hit nothing of edit mode's own. */
final class TapLayer extends FrameLayout {
    interface OnTap {
        void tap(int x, int y);
    }

    private final OnTap onTap;
    private final int slop;
    private float downX, downY;
    private boolean tapping;

    TapLayer(Context context, OnTap onTap) {
        super(context);
        this.onTap = onTap;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @SuppressLint("ClickableViewAccessibility") // A screen reader gets all of it as a list, from the picker's button.
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            tapping = true;
            downX = event.getX();
            downY = event.getY();
        } else if (action != MotionEvent.ACTION_MOVE && action != MotionEvent.ACTION_UP
                || Math.hypot(event.getX() - downX, event.getY() - downY) > slop) {
            tapping = false;
        } else if (action == MotionEvent.ACTION_UP && tapping) {
            EditMode.guard(() -> onTap.tap((int) downX, (int) downY));
        }
        return true;
    }
}
