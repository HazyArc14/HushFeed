/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** The pinned picture in a dialog that covers the sheet's own. It takes only what the rest leaves free. */
@SuppressLint("ViewConstructor") // Never inflated.
final class DialogPicture extends FrameLayout {
    private static final int ABOVE_DP = 14;

    private final PinnedPreview picture;

    DialogPicture(PinnedPreview picture) {
        super(picture.getContext());
        this.picture = picture;
        picture.setPadding(0, SettingsUi.dp(getContext(), ABOVE_DP), 0, 0);
        addView(picture);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
            picture.setMost(room(widthSpec, MeasureSpec.getSize(heightSpec)));
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    /** What the text that scrolls under it doesn't need, but half of what they have together at least. */
    private int room(int widthSpec, int height) {
        ViewGroup dialog = (ViewGroup) getParent();
        int text = 0;
        for (int i = dialog.indexOfChild(this) + 1; i < dialog.getChildCount(); i++) {
            View each = dialog.getChildAt(i);
            if (each.getVisibility() == GONE) continue;
            LinearLayout.LayoutParams place = (LinearLayout.LayoutParams) each.getLayoutParams();
            int any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            each.measure(getChildMeasureSpec(widthSpec, place.leftMargin + place.rightMargin, place.width),
                    place.height > 0 ? MeasureSpec.makeMeasureSpec(place.height, MeasureSpec.EXACTLY) : any);
            int takes = place.topMargin + each.getMeasuredHeight() + place.bottomMargin;
            if (place.weight > 0) text += takes;
            else height -= takes;
        }
        return Math.max(height - text, height / 2);
    }
}
