/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** One element in the sheet's strip: its picture off the screen, and its name. */
final class ElementTile extends LinearLayout {
    static final int WIDTH_DP = 88;
    private static final int PICTURE_DP = 56;

    private final ImageView picture;
    private final TextView label;

    ElementTile(Context context, String name, Runnable onTap) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        int side = SettingsUi.dp(context, 8);
        setPadding(side, side, side, side);
        picture = picture(context);
        LayoutParams above = new LayoutParams(LayoutParams.MATCH_PARENT, SettingsUi.dp(context, PICTURE_DP));
        above.bottomMargin = SettingsUi.dp(context, 6);
        addView(picture, above);
        label = SettingsUi.text(context, name, SettingsUi.TEXT_CAPTION, SettingsUi.textPrimary(), Typeface.NORMAL);
        label.setGravity(Gravity.CENTER);
        label.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL);
        addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        setFocusable(true);
        setOnClickListener(tapped -> EditMode.guard(onTap));
        SettingsUi.markAsButton(this);
        setPicked(false);
        setGray(false);
    }

    /** A box for a picture off the screen, dark because TikTok draws in white over the video. */
    static ImageView picture(Context context) {
        ImageView picture = new ImageView(context);
        GradientDrawable box = SettingsUi.roundedSurface(context, SettingsUi.RADIUS_FIELD, false);
        box.setColor(SettingsUi.DARK_SURFACE_LIFTED);
        picture.setBackground(box);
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
    }

    /** Wears the same gray as the element does on the screen. */
    void setGray(boolean gray) {
        picture.setForeground(gray ? ElementMarks.gray(getContext()) : null);
        label.setTextColor(gray ? SettingsUi.textSecondary() : SettingsUi.textPrimary());
        setContentDescription(gray ? L10n.f(getContext(), "%1$s. %2$s", label.getText(),
                L10n.t(getContext(), "Hidden when you save")) : label.getText());
    }
}
