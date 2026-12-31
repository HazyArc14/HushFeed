/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

/** Where a view has something drawn on it. A line of text or an icon often fills less than half of its view. */
final class DrawnPart {
    private DrawnPart() {
    }

    /** @param seen where {@code view} is in sight, which is the answer when it can't be told */
    static Rect of(View view, Rect seen) {
        RectF drawn = ScreenElements.paints(view) || !view.getMatrix().isIdentity() ? null
                : view instanceof TextView ? text((TextView) view)
                : view instanceof ImageView ? picture((ImageView) view) : null;
        if (drawn == null) return seen;
        int[] place = new int[2];
        view.getLocationInWindow(place);
        drawn.offset(place[0] - view.getScrollX(), place[1] - view.getScrollY());
        Rect part = new Rect();
        drawn.roundOut(part);
        return part.intersect(seen) ? part : seen;
    }

    @Nullable
    private static RectF text(TextView view) {
        Layout lines = view.getLayout();
        if (lines == null) return null;
        for (Drawable icon : view.getCompoundDrawables()) if (icon != null) return null;
        RectF drawn = new RectF();
        for (int i = 0; i < lines.getLineCount(); i++) {
            drawn.union(lines.getLineLeft(i), lines.getLineTop(i), lines.getLineRight(i), lines.getLineBottom(i));
        }
        drawn.offset(view.getTotalPaddingLeft(), view.getTotalPaddingTop());
        return drawn.isEmpty() ? null : drawn;
    }

    @Nullable
    private static RectF picture(ImageView view) {
        if (view.getDrawable() == null) return null;
        RectF drawn = new RectF(view.getDrawable().getBounds());
        view.getImageMatrix().mapRect(drawn);
        drawn.offset(view.getPaddingLeft(), view.getPaddingTop());
        return drawn.isEmpty() ? null : drawn;
    }
}
