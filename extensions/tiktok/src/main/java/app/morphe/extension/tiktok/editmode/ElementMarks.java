/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.Collections;
import java.util.List;

/** Drawn over the elements of the section that's open: gray where Save hides one, a line around the picked one. */
final class ElementMarks extends View {
    private static final int LINE_DP = 3;
    static final int WIDTH_DP = LINE_DP + 2 * SectionOutlines.EDGE_DP;
    /** Lets just enough through to see what's under it. */
    private static final int GRAY_ALPHA = 225;

    private final Drawable gray, frame;
    List<Rect> hidden = Collections.emptyList(), picked = Collections.emptyList();

    ElementMarks(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        gray = gray(context);
        frame = SectionOutlines.frame(context, LINE_DP);
    }

    void show(List<Rect> hidden, List<Rect> picked) {
        this.hidden = hidden;
        this.picked = picked;
        invalidate();
    }

    static Drawable gray(Context context) {
        GradientDrawable gray = SettingsUi.roundedSurface(context, SettingsUi.RADIUS_FIELD, false);
        gray.setColor(SettingsUi.DARK_TEXT_DISABLED);
        gray.setAlpha(GRAY_ALPHA);
        return gray;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        draw(canvas, gray, hidden);
        draw(canvas, frame, picked);
    }

    private static void draw(Canvas canvas, Drawable mark, List<Rect> places) {
        for (Rect at : places) {
            mark.setBounds(at);
            mark.draw(canvas);
        }
    }
}
