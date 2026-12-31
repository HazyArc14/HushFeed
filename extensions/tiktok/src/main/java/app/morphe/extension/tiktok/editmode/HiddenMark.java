/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextPaint;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** Over something Save takes away: gray, with the word for it, or a line through it where no word fits. */
final class HiddenMark extends Drawable {
    /** Lets just enough through to see what's under it. */
    private static final int GRAY_ALPHA = 225;
    private static final int LEAST_TEXT_DP = 9, LINE_DP = 2;
    /** Of the shorter side, so a small one still covers its corners. */
    private static final float MOST_ROUND = 0.1f;

    private final GradientDrawable gray, chip;
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String word;
    private final float usual, least;
    private final int edge, radius;

    HiddenMark(Context context) {
        gray = SettingsUi.roundedSurface(context, SettingsUi.RADIUS_FIELD, false);
        gray.setColor(SettingsUi.DARK_TEXT_DISABLED);
        gray.setAlpha(GRAY_ALPHA);
        chip = SettingsUi.overlayChip(context, SettingsUi.RADIUS_BADGE);
        chip.setColor(SettingsUi.OVERLAY_BANNER_SCRIM);
        word = L10n.t(context, "Hidden");
        usual = SettingsUi.TEXT_CAPTION * context.getResources().getDisplayMetrics().scaledDensity;
        least = SettingsUi.dp(context, LEAST_TEXT_DP);
        edge = SettingsUi.dp(context, 3);
        radius = SettingsUi.dp(context, SettingsUi.RADIUS_FIELD);
        text.setColor(SettingsUi.OVERLAY_TEXT);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        line.setColor(SettingsUi.OVERLAY_TEXT);
        line.setStrokeWidth(SettingsUi.dp(context, LINE_DP));
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect at = getBounds();
        gray.setBounds(at);
        gray.setCornerRadius(Math.min(radius, Math.min(at.width(), at.height()) * MOST_ROUND));
        gray.draw(canvas);
        text.setTextSize(usual);
        float room = at.width() - 4 * edge, wanted = text.measureText(word);
        if (wanted > room) text.setTextSize(usual * room / wanted);
        float height = text.descent() - text.ascent();
        if (text.getTextSize() < least || height > at.height()) {
            int inset = Math.min(at.width(), at.height()) / 4;
            canvas.drawLine(at.left + inset, at.bottom - inset, at.right - inset, at.top + inset, line);
            return;
        }
        float half = text.measureText(word) / 2;
        chip.setBounds(Math.round(at.exactCenterX() - half) - edge, Math.round(at.exactCenterY() - height / 2),
                Math.round(at.exactCenterX() + half) + edge, Math.round(at.exactCenterY() + height / 2));
        chip.draw(canvas);
        canvas.drawText(word, at.exactCenterX() - half, at.exactCenterY() - (text.ascent() + text.descent()) / 2, text);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
