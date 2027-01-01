/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.blockauthor.OverlayGlyphDrawable;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.List;

/** The bar along the top of edit mode: its name, the picker, the settings with no place on the screen, and Done. */
final class EditModeBar extends LinearLayout {
    private static final int ICON_INSET_DP = 4;

    /** Where the keyboard goes when the picker is turned off. */
    final View finger;
    private final TitleRow row;
    /** A line under the buttons, when there's something to say. */
    private final TextView notice;
    private final Runnable onTap;

    /** {@code onTap} comes first, whatever on the bar was tapped. */
    EditModeBar(Context context, Runnable onTap, Runnable onPick, Runnable onMore, Runnable onDone) {
        super(context);
        this.onTap = onTap;
        setOrientation(VERTICAL);
        setBackground(SettingsUi.overlayBanner(context));
        setPaddingRelative(SettingsUi.dp(context, 16), 0, SettingsUi.dp(context, 4), 0);
        finger = finger(context, false, first(onPick));
        row = new TitleRow(context, 0, SettingsUi.text(context, L10n.t(context, "Edit mode"),
                SettingsUi.TEXT_TITLE, SettingsUi.OVERLAY_TEXT, Typeface.BOLD), finger,
                action(context, L10n.t(context, "More settings"), first(onMore)),
                action(context, L10n.t(context, "Done"), first(onDone)));
        addView(row);
        notice = SettingsUi.text(context, "", SettingsUi.TEXT_BODY_SMALL, SettingsUi.OVERLAY_TEXT, Typeface.NORMAL);
        notice.setPaddingRelative(0, 0, SettingsUi.dp(context, 12), SettingsUi.dp(context, 12));
        notice.setVisibility(GONE);
        // It comes up once the settings are read, when a screen reader is past here.
        notice.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(notice);
    }

    private Runnable first(Runnable then) {
        return () -> {
            onTap.run();
            then.run();
        };
    }

    void showNotice(@Nullable String text) {
        if (text != null) SettingsUi.setTextIfChanged(notice, text);
        notice.setVisibility(text == null ? GONE : VISIBLE);
    }

    /** A tap beside its buttons isn't one on what's under it. */
    @SuppressLint("ClickableViewAccessibility") // There's nothing to do here but on the buttons.
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) EditMode.guard(onTap);
        return true;
    }

    /** All in one row if that fits, then with its name on top, each no wider than the words take. */
    List<Size> sizes(int most) {
        List<Size> sizes = new ArrayList<>();
        for (boolean beside : new boolean[] {true, false}) {
            int width = row.widthOf(beside) + getPaddingLeft() + getPaddingRight();
            if (beside && width > most) continue;
            width = Math.min(width, most);
            measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            sizes.add(new Size(width, getMeasuredHeight()));
        }
        return sizes;
    }

    /** The picker's button, in a light box while it's on. */
    static ImageView finger(Context context, boolean on, Runnable onTap) {
        ImageView finger = icon(context, OverlayGlyphDrawable.Shape.FINGER, on ? SettingsUi.DARK_SURFACE : SettingsUi.OVERLAY_TEXT,
                L10n.t(context, "Pick something on the screen"), onTap);
        if (!on) return finger;
        GradientDrawable box = SettingsUi.roundedSurface(context, SettingsUi.RADIUS_CONTROL, false);
        box.setColor(SettingsUi.OVERLAY_TEXT);
        finger.setBackground(new InsetDrawable(box, SettingsUi.dp(context, ICON_INSET_DP)));
        finger.setSelected(true);
        return finger;
    }

    /** A button that's only a drawing. Its name is read out, and shows when it's held. */
    static ImageView icon(Context context, OverlayGlyphDrawable.Shape shape, int color, String name, Runnable onTap) {
        ImageView icon = new ImageView(context);
        int size = SettingsUi.dp(context, 48), around = SettingsUi.dp(context, ICON_INSET_DP);
        icon.setPadding(around, around, around, around);
        icon.setLayoutParams(new ViewGroup.LayoutParams(size, size));
        icon.setMinimumWidth(size);
        icon.setMinimumHeight(size);
        icon.setImageDrawable(new OverlayGlyphDrawable(shape, color, SettingsUi.strokePx(context, 2)));
        icon.setForeground(SettingsUi.overlayAction(context, SettingsUi.RADIUS_OVERLAY));
        icon.setContentDescription(name);
        icon.setFocusable(true);
        icon.setOnClickListener(tapped -> EditMode.guard(onTap));
        SettingsUi.markAsButton(icon);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            icon.setTooltipText(name);
        } else {
            icon.setOnLongClickListener(held -> {
                Utils.showToastShort(name);
                return true;
            });
        }
        return icon;
    }

    private static TextView action(Context context, String label, Runnable onTap) {
        TextView action = SettingsUi.text(context, label, SettingsUi.TEXT_BODY,
                SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        action.setGravity(Gravity.CENTER);
        action.setMinimumWidth(SettingsUi.dp(context, 48));
        action.setMinimumHeight(SettingsUi.dp(context, 48));
        int side = SettingsUi.dp(context, 12);
        action.setPadding(side, 0, side, 0);
        action.setBackground(SettingsUi.overlayAction(context, SettingsUi.RADIUS_OVERLAY));
        action.setFocusable(true);
        action.setOnClickListener(tapped -> EditMode.guard(onTap));
        SettingsUi.markAsButton(action);
        return action;
    }
}
