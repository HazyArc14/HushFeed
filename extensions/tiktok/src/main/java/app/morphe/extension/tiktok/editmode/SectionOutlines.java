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
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.text.BreakIterator;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The outlines over a TikTok screen: a button for each section, with its name in it or on its edge, and the bar. */
final class SectionOutlines extends FrameLayout implements SectionBounds.Sizes {
    interface OnOpen {
        void open(Section section);
    }

    private static final int LINE_DP = 2;
    /** Dark on both sides of the line, so it shows on a red or white video too. */
    static final int EDGE_DP = 1;
    static final int WIDTH_DP = LINE_DP + 2 * EDGE_DP;
    /** The column of buttons is narrower than some words. */
    private static final int LEAST_TEXT_DP = 10;

    final Map<Section, View> views = new EnumMap<>(Section.class);
    final Map<Section, TextView> names = new EnumMap<>(Section.class);
    private final EditModeBar bar;
    private final OnOpen onOpen;

    SectionOutlines(Context context, EditModeBar bar, OnOpen onOpen) {
        super(context);
        this.bar = bar;
        this.onOpen = onOpen;
        // Among the outlines, so a screen reader gets to it where it is on the screen.
        addView(bar, new LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
    }

    /**
     * Moves each outline and its name to where they belong now, and takes away those with no place on
     * the screen. While a sheet is {@code open}, its section has the only outline, and a tap on that
     * does nothing.
     */
    void place(Map<Section, Rect> outlines, Map<Section, Rect> places, @Nullable Section open) {
        for (Section section : Section.values()) {
            Rect at = open == null || open == section ? outlines.get(section) : null;
            if (at == null && !views.containsKey(section)) continue;
            if (!views.containsKey(section)) {
                views.put(section, outline(section));
                // Under the names and the bar.
                addView(views.get(section), 0);
            }
            View view = views.get(section);
            TextView name = name(section);
            view.setVisibility(at == null ? GONE : VISIBLE);
            name.setVisibility(at == null || open != null ? GONE : VISIBLE);
            if (at == null) continue;
            view.setEnabled(open == null);
            move(view, at);
            if (open != null) continue;
            Rect spot = places.get(section);
            fit(name, spot.width(), spot.height());
            int lines = (spot.height() - name.getPaddingTop() - name.getPaddingBottom()) / name.getLineHeight();
            name.setMaxLines(Math.max(1, lines));
            move(name, spot);
        }
    }

    /** Where there's no place for it, it's along the top of the {@code area}. */
    void placeBar(Rect place, Rect area) {
        Rect at = new Rect(place);
        if (at.isEmpty()) at.set(area.left, area.top, area.right, area.top + bar.sizes(area.width()).get(0).getHeight());
        move(bar, at);
    }

    @Override
    public List<Size> ofBar(int most) {
        return bar.sizes(most);
    }

    /** On as few lines as {@code most} allows, then as narrow as its longest word. */
    @Override
    public List<Size> ofName(Section section, int most) {
        TextView name = name(section);
        Size wide = fit(name, most, Integer.MAX_VALUE);
        BreakIterator breaks = BreakIterator.getLineInstance();
        String text = name.getText().toString();
        breaks.setText(text);
        float longest = 0;
        for (int from = 0, to = breaks.next(); to != BreakIterator.DONE; from = to, to = breaks.next()) {
            longest = Math.max(longest, name.getPaint().measureText(text.substring(from, to).trim()));
        }
        Size narrow = fit(name, (int) Math.ceil(longest) + name.getPaddingLeft() + name.getPaddingRight(), Integer.MAX_VALUE);
        return narrow.getWidth() < wide.getWidth() ? Arrays.asList(wide, narrow) : Collections.singletonList(wide);
    }

    /** Takes the text size down from the reader's own until no word breaks and no line is cut off. */
    private static Size fit(TextView name, int width, int height) {
        float dp = name.getResources().getDisplayMetrics().density;
        name.setMaxLines(Integer.MAX_VALUE);
        name.setTextSize(SettingsUi.TEXT_CAPTION);
        for (float size = name.getTextSize(); !fits(name, width) || name.getMeasuredHeight() > height; size -= dp) {
            // A word that fits at no size gets its hyphen at the usual one.
            boolean fitsNever = size - dp < LEAST_TEXT_DP * dp;
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, fitsNever ? SettingsUi.TEXT_CAPTION * dp : size - dp);
            if (!fitsNever) continue;
            fits(name, width);
            break;
        }
        float longest = 0;
        for (int i = 0; i < name.getLayout().getLineCount(); i++) longest = Math.max(longest, name.getLayout().getLineWidth(i));
        return new Size(Math.min(width, (int) Math.ceil(longest) + name.getPaddingLeft() + name.getPaddingRight()),
                name.getMeasuredHeight());
    }

    private static boolean fits(TextView name, int width) {
        name.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
        Layout lines = name.getLayout();
        BreakIterator breaks = BreakIterator.getLineInstance();
        breaks.setText(name.getText().toString());
        for (int i = 0; i < lines.getLineCount(); i++) if (!breaks.isBoundary(lines.getLineEnd(i))) return false;
        return true;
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

    private View outline(Section section) {
        Context context = getContext();
        View view = new View(context);
        view.setLayoutParams(new LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
        view.setBackground(frame(context, LINE_DP));
        view.setForeground(SettingsUi.overlayAction(context, SettingsUi.RADIUS_OVERLAY));
        view.setContentDescription(EditScreens.title(context, section));
        view.setFocusable(true);
        view.setOnClickListener(tapped -> EditMode.guard(() -> onOpen.open(section)));
        SettingsUi.markAsButton(view);
        return view;
    }

    private TextView name(Section section) {
        if (names.containsKey(section)) return names.get(section);
        Context context = getContext();
        TextView name = SettingsUi.text(context, EditScreens.title(context, section),
                SettingsUi.TEXT_CAPTION, SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        GradientDrawable chip = SettingsUi.overlayChip(context, SettingsUi.RADIUS_CONTROL);
        chip.setColor(SettingsUi.OVERLAY_BANNER_SCRIM);
        name.setBackground(chip);
        int side = SettingsUi.dp(context, 4), end = SettingsUi.dp(context, 2);
        name.setPadding(side, end, side, end);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        name.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL);
        name.setLayoutParams(new LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
        // The outline says it, and it may be outside of that.
        name.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        name.setOnClickListener(tapped -> EditMode.guard(() -> onOpen.open(section)));
        name.setFocusable(false);
        names.put(section, name);
        addView(name);
        return name;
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
