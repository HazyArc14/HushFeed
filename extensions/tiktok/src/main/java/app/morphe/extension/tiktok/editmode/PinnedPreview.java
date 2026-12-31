/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.Collections;
import java.util.List;

/** What the settings below are about, as the TikTok screen shows it now. It never scrolls with them. */
final class PinnedPreview extends FrameLayout {
    static final int HEIGHT_DP = 120;
    /** With less room than this there's nothing to make out. */
    private static final int LEAST_DP = 32;

    private final Picture picture;
    private final TextView name;
    private int most = Integer.MAX_VALUE;

    PinnedPreview(Context context) {
        super(context);
        int side = SettingsUi.dp(context, 16), gap = SettingsUi.dp(context, 8);
        setPadding(side, 0, side, gap);
        picture = new Picture(context);
        addView(picture);
        name = SettingsUi.text(context, "", SettingsUi.TEXT_BODY, SettingsUi.textPrimary(), Typeface.BOLD);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMinimumHeight(SettingsUi.dp(context, LEAST_DP));
        name.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        addView(name, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        showName("", false);
    }

    /** {@code what} has no place on the screen, or the screen can't be read. */
    void showName(String what, boolean goes) {
        name.setText(goes ? hidden(what) : what);
        picture.show(null, new Rect(), Collections.emptyList());
        show(false);
    }

    /** {@code frame} of the screen, which is null until it's read, with {@code hidden} marked in it. */
    void showPart(String what, boolean goes, @Nullable ElementPictures screen, Rect frame, List<Rect> hidden) {
        picture.setContentDescription(goes ? hidden(what) : what);
        picture.show(screen, frame, hidden);
        show(true);
    }

    private String hidden(String what) {
        return L10n.f(getContext(), "%1$s. %2$s", what, L10n.t(getContext(), "Hidden when you save"));
    }

    private void show(boolean hasPicture) {
        picture.setVisibility(hasPicture ? VISIBLE : GONE);
        name.setVisibility(hasPicture || name.length() == 0 ? GONE : VISIBLE);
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
        if (picture.getVisibility() == VISIBLE) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(Math.min(height, Math.max(0, most)), MeasureSpec.EXACTLY));
        } else {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        boolean fits = getMeasuredHeight() <= most && getMeasuredHeight() >= SettingsUi.dp(getContext(), LEAST_DP) + padding;
        if (!fits) setMeasuredDimension(getMeasuredWidth(), 0);
    }

    /** Draws its part of the screen as large as it fits, whatever size that part has now. */
    private static final class Picture extends View {
        private final HiddenMark mark;
        private ElementPictures screen;
        private Rect frame = new Rect();
        private List<Rect> hidden = Collections.emptyList();

        Picture(Context context) {
            super(context);
            setBackground(ElementTile.box(context));
            setClipToOutline(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            mark = new HiddenMark(context);
        }

        void show(@Nullable ElementPictures screen, Rect frame, List<Rect> hidden) {
            this.screen = screen;
            this.frame = frame;
            this.hidden = hidden;
            invalidate();
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return ImageView.class.getName();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (screen == null || frame.isEmpty()) return;
            float scale = Math.min((float) getWidth() / frame.width(), (float) getHeight() / frame.height());
            Rect to = new Rect(0, 0, Math.round(frame.width() * scale), Math.round(frame.height() * scale));
            to.offset((getWidth() - to.width()) / 2, (getHeight() - to.height()) / 2);
            canvas.clipRect(to);
            screen.draw(canvas, frame, to);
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
