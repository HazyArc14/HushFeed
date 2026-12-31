/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** One element in the sheet's strip: its picture off the screen, and its name. */
final class ElementTile extends LinearLayout {
    private static final int WIDTH_DP = 96, PICTURE_DP = 56;

    private final ImageView picture;
    private final TextView label;
    @Nullable private final String note;

    ElementTile(Context context, String name, Runnable onTap) {
        this(context, name, null, onTap);
    }

    /** @param note what else there is to say about it, under its name */
    ElementTile(Context context, String name, @Nullable String note, Runnable onTap) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        int side = SettingsUi.dp(context, 4), edge = 2 * side;
        setPadding(side, edge, side, edge);
        setMinimumHeight(SettingsUi.dp(context, 48));
        picture = picture(context);
        LayoutParams above = new LayoutParams(LayoutParams.MATCH_PARENT, SettingsUi.dp(context, PICTURE_DP));
        above.setMargins(side, 0, side, SettingsUi.dp(context, 6));
        addView(picture, above);
        label = SettingsUi.text(context, name, SettingsUi.TEXT_CAPTION, SettingsUi.textPrimary(), Typeface.NORMAL);
        label.setGravity(Gravity.CENTER);
        label.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL);
        addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        this.note = note;
        if (note != null) {
            TextView below = SettingsUi.text(context, note, SettingsUi.TEXT_CAPTION, SettingsUi.textSecondary(), Typeface.NORMAL);
            below.setGravity(Gravity.CENTER);
            addView(below, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        setFocusable(true);
        setOnClickListener(tapped -> EditMode.guard(onTap));
        SettingsUi.markAsButton(this);
        setForeground(focusRing(context, SettingsUi.RADIUS_CARD));
        setPicked(false);
        setGray(false);
    }

    /** The accent marks what's picked, so the ring of what has the focus can't be in it. */
    static Drawable focusRing(Context context, int radiusDp) {
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(SettingsUi.dp(context, radiusDp));
        ring.setStroke(SettingsUi.dp(context, 2), new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {SettingsUi.textPrimary(), Color.TRANSPARENT}));
        return ring;
    }

    /** Grows with the reader's text size, so the name breaks where it does at the usual one. */
    int width() {
        float usual = SettingsUi.TEXT_CAPTION * getResources().getDisplayMetrics().density;
        return Math.round(SettingsUi.dp(getContext(), WIDTH_DP) * Math.max(1, label.getTextSize() / usual));
    }

    /** What a picture off the screen lies in, dark because TikTok draws in white over the video. */
    static Drawable box(Context context) {
        GradientDrawable box = SettingsUi.roundedSurface(context, SettingsUi.RADIUS_FIELD, false);
        box.setColor(SettingsUi.DARK_SURFACE_LIFTED);
        return box;
    }

    static ImageView picture(Context context) {
        ImageView picture = new ImageView(context);
        picture.setBackground(box(context));
        picture.setClipToOutline(true);
        picture.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        picture.setVisibility(GONE);
        return picture;
    }

    void show(Bitmap bitmap) {
        picture.setImageBitmap(bitmap);
        picture.setVisibility(VISIBLE);
        // The pictures line up, however many lines the names take.
        setGravity(Gravity.TOP);
    }

    void setPicked(boolean picked) {
        GradientDrawable surface = SettingsUi.roundedSurface(getContext(), SettingsUi.RADIUS_CARD, false);
        surface.setStroke(SettingsUi.dp(getContext(), picked ? 2 : 1), picked ? SettingsUi.accent() : SettingsUi.border());
        setBackground(SettingsUi.pressAndFocusOver(getContext(), SettingsUi.RADIUS_CARD, surface));
        setSelected(picked);
        // A tap can land on one the strip shows half of.
        if (picked) requestRectangleOnScreen(new Rect(0, 0, getWidth(), getHeight()));
    }

    /** Wears the same gray as the element does on the screen. */
    void setGray(boolean gray) {
        picture.setForeground(gray ? new HiddenMark(getContext()) : null);
        label.setTextColor(gray ? SettingsUi.textSecondary() : SettingsUi.textPrimary());
        String more = gray ? L10n.t(getContext(), "Hidden when you save") : note;
        setContentDescription(more == null ? label.getText() : L10n.f(getContext(), "%1$s. %2$s", label.getText(), more));
    }
}
