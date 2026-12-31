/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** The bar along the top of edit mode: its name, the settings with no place on the screen, and Done. */
final class EditModeBar extends LinearLayout {
    private final LinearLayout head;
    private final TextView title;
    private final ViewGroup actions;
    private final TextView notice;

    EditModeBar(Context context, Runnable onMore, Runnable onDone) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(SettingsUi.overlayBanner(context));
        setPaddingRelative(SettingsUi.dp(context, 16), 0, SettingsUi.dp(context, 4), 0);
        title = SettingsUi.text(context, L10n.t(context, "Edit mode"),
                SettingsUi.TEXT_TITLE, SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        title.setMinimumHeight(SettingsUi.dp(context, 48));
        SettingsUi.markHeading(title);
        actions = SettingsUi.actionRow(context);
        actions.addView(action(context, L10n.t(context, "More settings"), onMore));
        actions.addView(action(context, L10n.t(context, "Done"), onDone));
        head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(title);
        head.addView(actions);
        addView(head);
        notice = SettingsUi.text(context, L10n.t(context, "Nothing here has a Hushfeed setting yet"),
                SettingsUi.TEXT_BODY_SMALL, SettingsUi.OVERLAY_TEXT, Typeface.NORMAL);
        notice.setPaddingRelative(0, 0, SettingsUi.dp(context, 12), SettingsUi.dp(context, 12));
        notice.setVisibility(GONE);
        addView(notice);
    }

    void showNotice(boolean show) {
        notice.setVisibility(show ? VISIBLE : GONE);
    }

    /** How tall the bar is at {@code width}. The actions go under the name where they don't fit beside it. */
    int heightFor(int width) {
        int any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        title.measure(any, any);
        int needed = title.getMeasuredWidth();
        for (int i = 0; i < actions.getChildCount(); i++) {
            actions.getChildAt(i).measure(any, any);
            needed += actions.getChildAt(i).getMeasuredWidth();
        }
        boolean beside = needed <= width - getPaddingLeft() - getPaddingRight();
        head.setOrientation(beside ? HORIZONTAL : VERTICAL);
        title.setLayoutParams(beside ? new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1)
                : new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        actions.setLayoutParams(new LayoutParams(beside ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT));
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), any);
        return getMeasuredHeight();
    }

    static TextView action(Context context, String label, Runnable onTap) {
        TextView action = SettingsUi.text(context, label, SettingsUi.TEXT_BODY,
                SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        action.setGravity(Gravity.CENTER);
        action.setMinimumWidth(SettingsUi.dp(context, 48));
        action.setMinimumHeight(SettingsUi.dp(context, 48));
        int side = SettingsUi.dp(context, 12);
        action.setPadding(side, 0, side, 0);
        action.setBackground(SettingsUi.overlayAction(context, SettingsUi.RADIUS_OVERLAY));
        action.setFocusable(true);
        action.setOnClickListener(tapped -> onTap.run());
        SettingsUi.markAsButton(action);
        return action;
    }
}
