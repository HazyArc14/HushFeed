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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.EnumMap;
import java.util.Map;

/** The outlines over a TikTok screen: a view for each section, with its name in the corner. */
final class SectionOutlines extends FrameLayout {
    private static final int LINE_DP = 2;
    /** Dark on both sides of the line, so it shows on a red or white video too. */
    private static final int EDGE_DP = 1;
    static final int WIDTH_DP = LINE_DP + 2 * EDGE_DP;

    final Map<EditScreens.Section, FrameLayout> views = new EnumMap<>(EditScreens.Section.class);

    SectionOutlines(Context context) {
        super(context);
    }

    /** Moves each outline to where its section is now, and takes away those with no place on the screen. */
    void place(Map<EditScreens.Section, Rect> outlines) {
        for (EditScreens.Section section : EditScreens.Section.values()) {
            Rect at = outlines.get(section);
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
            move(view, at);
            TextView name = (TextView) view.getChildAt(0);
            int room = at.height() - 2 * ((LayoutParams) name.getLayoutParams()).topMargin
                    - name.getPaddingTop() - name.getPaddingBottom();
            name.setMaxLines(Math.max(1, room / name.getLineHeight()));
        }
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
        view.setBackground(frame(context));
        TextView name = SettingsUi.text(context, EditScreens.title(context, section),
                SettingsUi.TEXT_CAPTION, SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        GradientDrawable chip = SettingsUi.overlayChip(context, SettingsUi.RADIUS_CONTROL);
        chip.setColor(SettingsUi.OVERLAY_BANNER_SCRIM);
        name.setBackground(chip);
        int side = SettingsUi.dp(context, 6), end = SettingsUi.dp(context, 2);
        name.setPadding(side, end, side, end);
        name.setEllipsize(TextUtils.TruncateAt.END);
        // The column of buttons is narrower than its name in some languages.
        name.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL);
        LayoutParams corner = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        int margin = SettingsUi.dp(context, WIDTH_DP + 2);
        corner.setMargins(margin, margin, margin, margin);
        view.addView(name, corner);
        return view;
    }

    private static Drawable frame(Context context) {
        int edge = SettingsUi.dp(context, EDGE_DP), line = SettingsUi.dp(context, LINE_DP);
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
