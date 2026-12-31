/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.Collections;
import java.util.List;

/**
 * What the settings below are about, as the TikTok screen shows it now. It never scrolls with them.
 * Held, or at a press of its button, it shows what was there before the changes.
 */
final class PinnedPreview extends FrameLayout {
    static final int HEIGHT_DP = 120;
    /** With less room than this there's nothing to make out, and none for a finger on the button. */
    private static final int LEAST_DP = 40;
    private static final int SIDE_DP = 16, GAP_DP = 8, STRIP_DP = 48;

    private final Picture picture;
    private final TextView name, compare;
    private int most = Integer.MAX_VALUE;
    /** What a tap does while it's in the strip, where there's no room for the button. */
    @Nullable private Runnable inStrip;
    /** What the picture is of, and what a screen reader says about it. */
    private String what = "", now = "";

    PinnedPreview(Context context) {
        super(context);
        int gap = SettingsUi.dp(context, GAP_DP);
        picture = new Picture(context);
        addView(picture);
        name = SettingsUi.text(context, "", SettingsUi.TEXT_BODY, SettingsUi.textPrimary(), Typeface.BOLD);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMinimumHeight(SettingsUi.dp(context, LEAST_DP));
        name.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        addView(name, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        compare = SettingsUi.text(context, "", SettingsUi.TEXT_LABEL, SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        compare.setBackground(new InsetDrawable(SettingsUi.overlayControl(context, SettingsUi.RADIUS_CONTROL),
                gap, gap / 2, gap, gap + gap / 2));
        compare.setPadding(2 * gap, gap / 2, 2 * gap, gap + gap / 2);
        compare.setGravity(Gravity.CENTER);
        compare.setMinimumHeight(SettingsUi.dp(context, 48));
        compare.setMinimumWidth(SettingsUi.dp(context, 48));
        compare.setFocusable(true);
        compare.setOnClickListener(tapped -> {
            showBefore(!picture.before);
            announceForAccessibility(picture.getContentDescription());
        });
        SettingsUi.markAsButton(compare);
        LayoutParams corner = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        // The room under the picture is its own too.
        corner.bottomMargin = -gap;
        addView(compare, corner);
        setClipToPadding(false);
        setInStrip(null);
        showName("", false);
    }

    /** In the row beside the buttons, where a tap does {@code onTap}, or with null over the settings again. */
    void setInStrip(@Nullable Runnable onTap) {
        inStrip = onTap;
        int side = SettingsUi.dp(getContext(), SIDE_DP), gap = SettingsUi.dp(getContext(), GAP_DP);
        if (onTap == null) setPadding(side, 0, side, gap);
        else setPadding(0, gap / 2, 0, gap / 2);
        setMost(onTap == null ? Integer.MAX_VALUE : SettingsUi.dp(getContext(), STRIP_DP));
        showButton();
    }

    boolean isEmpty() {
        return picture.getVisibility() == GONE && name.getVisibility() == GONE;
    }

    /** {@code what} has no place on the screen, or the screen can't be read. */
    void showName(String what, boolean goes) {
        name.setText(goes ? hidden(what) : what);
        picture.show(null, null, new Rect(), Collections.emptyList());
        show(false);
    }

    /**
     * {@code frame} of the screen, which is null until it's read, with {@code hidden} marked in it.
     * {@code unchanged} is the screen from before the changes, or null when there's nothing to compare.
     */
    void showPart(String what, boolean goes, @Nullable ElementPictures screen, @Nullable ElementPictures unchanged,
            Rect frame, List<Rect> hidden) {
        this.what = what;
        now = goes ? hidden(what) : what;
        picture.show(screen, unchanged, frame, hidden);
        show(true);
        if (unchanged == null) showNow();
        else showBefore(picture.before);
    }

    void showNow() {
        showBefore(false);
    }

    private void showBefore(boolean before) {
        String was = L10n.t(getContext(), "Before");
        picture.before = before;
        picture.setContentDescription(before ? L10n.f(getContext(), "%1$s: %2$s", was, what) : now);
        picture.invalidate();
        SettingsUi.setTextIfChanged(compare, before ? was : L10n.t(getContext(), "Compare"));
    }

    private String hidden(String what) {
        return L10n.f(getContext(), "%1$s. %2$s", what, L10n.t(getContext(), "Hidden when you save"));
    }

    private void show(boolean hasPicture) {
        picture.setVisibility(hasPicture ? VISIBLE : GONE);
        name.setVisibility(hasPicture || name.length() == 0 ? GONE : VISIBLE);
        showButton();
    }

    private void showButton() {
        compare.setVisibility(picture.unchanged != null && inStrip == null ? VISIBLE : GONE);
    }

    /** The settings come first when there isn't room for the whole height. */
    void setMost(int most) {
        if (this.most == most) return;
        this.most = most;
        forceLayout();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int padding = getPaddingTop() + getPaddingBottom(), height = SettingsUi.dp(getContext(), HEIGHT_DP) + padding;
        int most = this.most;
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) most = Math.min(most, MeasureSpec.getSize(heightSpec));
        if (picture.getVisibility() == VISIBLE) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(Math.min(height, Math.max(0, most)), MeasureSpec.EXACTLY));
        } else {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        boolean fits = getMeasuredHeight() <= most && getMeasuredHeight() >= SettingsUi.dp(getContext(), LEAST_DP) + padding;
        if (!fits) setMeasuredDimension(getMeasuredWidth(), 0);
    }

    /** Draws its part of the screen as large as it fits, whatever size that part has now. */
    private final class Picture extends View {
        private final HiddenMark mark;
        private ElementPictures screen, unchanged;
        private boolean before;
        private Rect frame = new Rect();
        private List<Rect> hidden = Collections.emptyList();

        Picture(Context context) {
            super(context);
            setBackground(ElementTile.box(context));
            setClipToOutline(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            mark = new HiddenMark(context);
        }

        void show(@Nullable ElementPictures screen, @Nullable ElementPictures unchanged, Rect frame, List<Rect> hidden) {
            this.screen = screen;
            this.unchanged = unchanged;
            this.frame = frame;
            this.hidden = hidden;
            invalidate();
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return ImageView.class.getName();
        }

        @SuppressLint("ClickableViewAccessibility") // The button is there for everyone who can't hold it.
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (unchanged == null) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) showBefore(true);
            else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) showNow();
            boolean tapped = action == MotionEvent.ACTION_UP
                    && event.getEventTime() - event.getDownTime() < ViewConfiguration.getLongPressTimeout();
            if (tapped && inStrip != null) inStrip.run();
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            ElementPictures screen = before ? unchanged : this.screen;
            if (screen == null || frame.isEmpty()) return;
            float scale = Math.min((float) getWidth() / frame.width(), (float) getHeight() / frame.height());
            Rect to = new Rect(0, 0, Math.round(frame.width() * scale), Math.round(frame.height() * scale));
            to.offset((getWidth() - to.width()) / 2, (getHeight() - to.height()) / 2);
            canvas.clipRect(to);
            screen.draw(canvas, frame, to);
            if (before) return;
            for (Rect each : hidden) {
                Rect at = new Rect(each);
                if (!at.intersect(frame)) continue;
                mark.setBounds(to.left + Math.round((at.left - frame.left) * scale), to.top + Math.round((at.top - frame.top) * scale),
                        to.left + Math.round((at.right - frame.left) * scale), to.top + Math.round((at.bottom - frame.top) * scale));
                mark.draw(canvas);
            }
        }
    }
}
