/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** The bar along the top of edit mode: its name, the settings with no place on the screen, and Done. */
final class EditModeBar extends LinearLayout {
    private final TextView notice;

    EditModeBar(Context context, Runnable onMore, Runnable onDone) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(SettingsUi.overlayBanner(context));
        setPaddingRelative(SettingsUi.dp(context, 16), 0, SettingsUi.dp(context, 4), 0);
        addView(new TitleRow(context, SettingsUi.text(context, L10n.t(context, "Edit mode"),
                SettingsUi.TEXT_TITLE, SettingsUi.OVERLAY_TEXT, Typeface.BOLD),
                action(context, L10n.t(context, "More settings"), onMore),
                action(context, L10n.t(context, "Done"), onDone)));
        notice = SettingsUi.text(context, L10n.t(context, "Nothing here has a Hushfeed setting yet"),
                SettingsUi.TEXT_BODY_SMALL, SettingsUi.OVERLAY_TEXT, Typeface.NORMAL);
        notice.setPaddingRelative(0, 0, SettingsUi.dp(context, 12), SettingsUi.dp(context, 12));
        notice.setVisibility(GONE);
        // It comes up once the settings are read, when a screen reader is past here.
        notice.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(notice);
    }

    void showNotice(boolean show) {
        notice.setVisibility(show ? VISIBLE : GONE);
    }

    int heightFor(int width) {
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        return getMeasuredHeight();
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
