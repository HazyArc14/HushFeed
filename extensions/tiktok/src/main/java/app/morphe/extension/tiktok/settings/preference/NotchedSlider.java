/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.widget.SeekBar;

/** A slider that rests only on its stops, each a notch on the line. The default's notch is taller. */
@SuppressLint("ViewConstructor")
final class NotchedSlider extends SeekBar {
    private static final int NOTCH_DP = 6, DEFAULT_NOTCH_DP = 10;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int usual;

    NotchedSlider(Context context, int stops, int usual) {
        super(context);
        this.usual = usual;
        setMax(stops - 1);
        // The filled part would say Normal is half of something.
        setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));
        setSplitTrack(false);
        setThumbTintList(ColorStateList.valueOf(SettingsUi.accent()));
        line.setColor(SettingsUi.textSecondary());
        line.setStrokeWidth(SettingsUi.dp(context, 2));
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    /** Where the knob's middle is at {@code stop}. The stops are even, so right-to-left has them in the same places. */
    float stopX(int stop) {
        Drawable knob = getThumb();
        float inset = knob == null ? 0f : knob.getIntrinsicWidth() / 2f - getThumbOffset();
        float from = getPaddingLeft() + inset;
        float to = getWidth() - getPaddingRight() - inset;
        return from + (to - from) * stop / Math.max(1, getMax());
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        float middle = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) / 2f;
        canvas.drawLine(stopX(0), middle, stopX(getMax()), middle, line);
        for (int stop = 0; stop <= getMax(); stop++) {
            float half = SettingsUi.dp(getContext(), stop == usual ? DEFAULT_NOTCH_DP : NOTCH_DP);
            canvas.drawLine(stopX(stop), middle - half, stopX(stop), middle + half, line);
        }
        super.onDraw(canvas);
    }
}
