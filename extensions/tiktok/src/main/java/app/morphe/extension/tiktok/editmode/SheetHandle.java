/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** The handle of a sheet. Pulled or pressed, it takes the sheet down to a strip and back up. */
@SuppressLint("ViewConstructor") // Never inflated.
final class SheetHandle extends View {
    interface Sheet {
        /** Leaves only the strip, or brings the rest back. */
        void setDown(boolean down);

        /** How far the sheet sinks until its top is where the strip has it. */
        int way();
    }

    /** The room for a finger, down to the end of the title's row, and what of it isn't under that row. */
    private static final int HEIGHT_DP = 56, ABOVE_DP = 8;
    private static final int MARK_WIDTH_DP = 28, MARK_HEIGHT_DP = 4, MARK_TOP_DP = 4;
    private static final int RING_WIDTH_DP = 64, RING_HEIGHT_DP = 12;
    /** After a shorter pull than this, the sheet goes back to where it was. */
    private static final int PULL_DP = 48;
    private static final int MOVE_MS = 150;

    private final View sheet;
    private final Sheet host;
    private final FoldState state = new FoldState();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop;
    /** Where the sheet is on its way: 0 at the strip's place, and 1 all the way up. */
    private float up = 1;
    /** Only the strip is there, and where the sheet ends up when nothing else happens. */
    private boolean down, goesDown;
    private boolean canPull, pulling;
    /** Where the finger was, and where the sheet was, when the pull began. */
    private float startX, startY, startUp;
    private float by;
    @Nullable private ValueAnimator moving;

    SheetHandle(View sheet, Sheet host) {
        super(sheet.getContext());
        this.sheet = sheet;
        this.host = host;
        Context context = getContext();
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        paint.setColor(SettingsUi.textSecondary());
        paint.setStrokeWidth(SettingsUi.strokePx(context, 3));
        paint.setStrokeCap(Paint.Cap.ROUND);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, SettingsUi.dp(context, HEIGHT_DP));
        place.bottomMargin = SettingsUi.dp(context, ABOVE_DP) - place.height;
        setLayoutParams(place);
        setFocusable(true);
        LayerDrawable ring = new LayerDrawable(new Drawable[] {SettingsUi.focusRing(context, SettingsUi.RADIUS_BADGE)});
        ring.setLayerSize(0, SettingsUi.dp(context, RING_WIDTH_DP), SettingsUi.dp(context, RING_HEIGHT_DP));
        ring.setLayerGravity(0, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        setForeground(ring);
        setOnClickListener(pressed -> move(!goesDown));
        setAccessibilityDelegate(state);
        show();
    }

    boolean isDown() {
        return down;
    }

    private void show() {
        state.set(this, !goesDown, L10n.t(getContext(), "Settings"), null);
        invalidate();
    }

    /** Follows a finger that came down where {@code canPull}, and answers whether the sheet moves with it. */
    boolean pull(MotionEvent event, boolean canPull) {
        int action = event.getActionMasked();
        by = event.getRawY() - startY;
        if (action == MotionEvent.ACTION_DOWN) {
            this.canPull = canPull;
            pulling = false;
            startX = event.getRawX();
            startY = event.getRawY();
        } else if (action == MotionEvent.ACTION_MOVE && this.canPull) {
            if (!pulling && Math.abs(by) > slop && Math.abs(by) > Math.abs(event.getRawX() - startX)) {
                pulling = true;
                // From here on, so that it doesn't jump to the finger.
                startY = event.getRawY();
                by = 0;
                if (moving != null) moving.cancel();
                startUp = up;
                if (down) setDown(false);
            }
            if (pulling) place();
        } else if (pulling && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            pulling = false;
            boolean far = action == MotionEvent.ACTION_UP && Math.abs(by) > SettingsUi.dp(getContext(), PULL_DP);
            move(far ? by > 0 : goesDown);
        }
        return pulling;
    }

    /** Puts the sheet where it is on its way, which is longer or shorter when its height changes. */
    void place() {
        int way = down ? 0 : Math.max(0, host.way());
        if (pulling && way > 0) up = Math.max(0, Math.min(1, startUp - by / way));
        sheet.setTranslationY((1 - up) * way);
    }

    private void move(boolean toDown) {
        goesDown = toDown;
        show();
        if (down && !toDown) setDown(false);
        if (moving != null) moving.cancel();
        moving = ValueAnimator.ofFloat(up, toDown ? 0 : 1).setDuration(MOVE_MS);
        moving.addUpdateListener(step -> {
            up = (Float) step.getAnimatedValue();
            place();
        });
        moving.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator ended) {
                if (goesDown && up == 0 && !down) setDown(true);
            }
        });
        moving.start();
    }

    private void setDown(boolean down) {
        this.down = down;
        EditMode.guard(() -> host.setDown(down));
        place();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (moving != null) moving.cancel();
    }

    /** Only the mark, or going up with a keyboard would skip the buttons beside the title. */
    @Override
    public void getFocusedRect(Rect r) {
        int middle = getWidth() / 2, side = SettingsUi.dp(getContext(), RING_WIDTH_DP) / 2;
        r.set(middle - side, 0, middle + side, SettingsUi.dp(getContext(), ABOVE_DP));
    }

    /** Flat, and pointing where a press takes the sheet. */
    @Override
    protected void onDraw(Canvas canvas) {
        Context context = getContext();
        float middle = getWidth() / 2f, side = SettingsUi.dp(context, MARK_WIDTH_DP) / 2f;
        float top = SettingsUi.dp(context, MARK_TOP_DP), bottom = top + SettingsUi.dp(context, MARK_HEIGHT_DP);
        float ends = goesDown ? bottom : top, tip = goesDown ? top : bottom;
        canvas.drawLine(middle - side, ends, middle, tip, paint);
        canvas.drawLine(middle, tip, middle + side, ends, paint);
    }
}
