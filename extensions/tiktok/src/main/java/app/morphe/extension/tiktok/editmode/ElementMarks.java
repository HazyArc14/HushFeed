/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.util.Collections;
import java.util.List;

/** Drawn over the elements of the section that's open: where Save hides one, and a line around the picked one. */
final class ElementMarks extends View {
    private static final int LINE_DP = 3;
    static final int WIDTH_DP = LINE_DP + 2 * SectionOutlines.EDGE_DP;

    private final Drawable goes, frame;
    List<Rect> hidden = Collections.emptyList(), picked = Collections.emptyList();

    ElementMarks(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        goes = new HiddenMark(context);
        frame = SectionOutlines.frame(context, LINE_DP);
    }

    void show(List<Rect> hidden, List<Rect> picked) {
        this.hidden = hidden;
        this.picked = picked;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        draw(canvas, goes, hidden);
        draw(canvas, frame, picked);
    }

    private static void draw(Canvas canvas, Drawable mark, List<Rect> places) {
        for (Rect at : places) {
            mark.setBounds(at);
            mark.draw(canvas);
        }
    }
}
