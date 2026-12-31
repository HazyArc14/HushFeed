/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.text.BreakIterator;
import java.util.EnumMap;
import java.util.Map;

/** The outlines over a TikTok screen: a button for each section, with its name in the corner. */
final class SectionOutlines extends FrameLayout {
    interface OnOpen {
        void open(EditScreens.Section section);
    }

    private static final int LINE_DP = 2;
    /** Dark on both sides of the line, so it shows on a red or white video too. */
    static final int EDGE_DP = 1;
    static final int WIDTH_DP = LINE_DP + 2 * EDGE_DP;
    /** The column of buttons is narrower than some words. */
    private static final int LEAST_TEXT_DP = 10;

    final Map<EditScreens.Section, FrameLayout> views = new EnumMap<>(EditScreens.Section.class);
    private final OnOpen onOpen;

    SectionOutlines(Context context, OnOpen onOpen) {
        super(context);
        this.onOpen = onOpen;
    }

    /**
     * Moves each outline to where its section is now, and takes away those with no place on the screen.
     *
     * @param open the section in the sheet, whose outline is the only one then and only marks it
     */
    void place(Map<EditScreens.Section, Rect> outlines, @Nullable EditScreens.Section open) {
        for (EditScreens.Section section : EditScreens.Section.values()) {
            Rect at = open == null || open == section ? outlines.get(section) : null;
            FrameLayout view = views.get(section);
            if (at == null) {
                if (view != null) view.setVisibility(GONE);
                continue;
            }
            if (view == null) {
                view = outline(section);
                views.put(section, view);
                addView(view);
            }
            view.setVisibility(VISIBLE);
            view.setEnabled(open == null);
            boolean resized = view.getLayoutParams().width != at.width() || view.getLayoutParams().height != at.height();
            move(view, at);
            TextView name = (TextView) view.getChildAt(0);
            name.setVisibility(open == null ? VISIBLE : GONE);
            int margins = 2 * ((LayoutParams) name.getLayoutParams()).topMargin;
            if (resized) fit(name, at.width() - margins, at.height() - margins);
        }
    }

    /** Takes the text size down from the reader's own until no word breaks and no line is cut. */
    private static void fit(TextView name, int width, int height) {
        float dp = name.getResources().getDisplayMetrics().density;
        name.setMaxLines(Integer.MAX_VALUE);
        name.setTextSize(SettingsUi.TEXT_CAPTION);
        for (float size = name.getTextSize(); !fits(name, width, height); size -= dp) {
            // A word that fits at no size gets its hyphen at the usual one.
            boolean fitsNever = size - dp < LEAST_TEXT_DP * dp;
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, fitsNever ? SettingsUi.TEXT_CAPTION * dp : size - dp);
            if (fitsNever) break;
        }
        int lines = (height - name.getPaddingTop() - name.getPaddingBottom()) / name.getLineHeight();
        name.setMaxLines(Math.max(1, lines));
    }

    private static boolean fits(TextView name, int width, int height) {
        name.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
        Layout lines = name.getLayout();
        BreakIterator breaks = BreakIterator.getLineInstance();
        breaks.setText(name.getText().toString());
        for (int i = 0; i < lines.getLineCount(); i++) if (!breaks.isBoundary(lines.getLineEnd(i))) return false;
        return name.getMeasuredHeight() <= height;
    }

    static void move(View view, Rect at) {
        LayoutParams params = (LayoutParams) view.getLayoutParams();
        if (params.width == at.width() && params.height == at.height()
                && params.leftMargin == at.left && params.topMargin == at.top) return;
        params.width = at.width();
        params.height = at.height();
        params.leftMargin = at.left;
        params.topMargin = at.top;
        view.setLayoutParams(params);
    }

    private FrameLayout outline(EditScreens.Section section) {
        Context context = getContext();
        FrameLayout view = new FrameLayout(context);
        view.setLayoutParams(new LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
        view.setBackground(frame(context, LINE_DP));
        view.setForeground(SettingsUi.overlayAction(context, SettingsUi.RADIUS_OVERLAY));
        view.setFocusable(true);
        view.setOnClickListener(tapped -> EditMode.guard(() -> onOpen.open(section)));
        SettingsUi.markAsButton(view);
        TextView name = SettingsUi.text(context, EditScreens.title(context, section),
                SettingsUi.TEXT_CAPTION, SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        GradientDrawable chip = SettingsUi.overlayChip(context, SettingsUi.RADIUS_CONTROL);
        chip.setColor(SettingsUi.OVERLAY_BANNER_SCRIM);
        name.setBackground(chip);
        int side = SettingsUi.dp(context, 4), end = SettingsUi.dp(context, 2);
        name.setPadding(side, end, side, end);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL);
        LayoutParams corner = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        int margin = SettingsUi.dp(context, WIDTH_DP);
        corner.setMargins(margin, margin, margin, margin);
        view.addView(name, corner);
        return view;
    }

    static Drawable frame(Context context, int lineDp) {
        int edge = SettingsUi.dp(context, EDGE_DP), line = SettingsUi.dp(context, lineDp);
        LayerDrawable frame = new LayerDrawable(new Drawable[] {
                stroke(context, SettingsUi.OVERLAY_BANNER_SCRIM, line + 2 * edge, SettingsUi.RADIUS_OVERLAY),
                stroke(context, SettingsUi.OVERLAY_ACCENT, line, SettingsUi.RADIUS_OVERLAY - EDGE_DP)});
        frame.setLayerInset(1, edge, edge, edge, edge);
        return frame;
    }

    private static Drawable stroke(Context context, int color, int width, int radiusDp) {
        GradientDrawable stroke = new GradientDrawable();
        stroke.setColor(Color.TRANSPARENT);
        stroke.setCornerRadius(SettingsUi.dp(context, radiusDp));
        stroke.setStroke(width, color);
        return stroke;
    }
}
