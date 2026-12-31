/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** A heading with its actions beside it, or under it where they don't fit. */
final class TitleRow extends LinearLayout {
    final TextView title;
    private final ViewGroup actions;

    /** On top of the sheet, or of a page in it. */
    static TitleRow inSheet(Context context, String title, TextView... actions) {
        TitleRow row = new TitleRow(context, SettingsUi.text(context, title,
                SettingsUi.TEXT_TITLE_LARGE, SettingsUi.textPrimary(), Typeface.BOLD), actions);
        int edge = SettingsUi.dp(context, 4);
        row.setPaddingRelative(SettingsUi.dp(context, 16), edge, edge, edge);
        return row;
    }

    static TextView action(Context context, String label, boolean primary, Runnable onTap) {
        TextView action = SettingsUi.text(context, label, SettingsUi.TEXT_BODY, 0, Typeface.NORMAL);
        int side = SettingsUi.dp(context, 12);
        action.setPadding(side, 0, side, 0);
        action.setOnClickListener(tapped -> EditMode.guard(onTap));
        SettingsUi.styleTextAction(action, primary);
        action.setForeground(SettingsUi.focusRing(context, SettingsUi.RADIUS_CONTROL));
        return action;
    }

    TitleRow(Context context, TextView title, View... actions) {
        super(context);
        this.title = title;
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        title.setMinimumHeight(SettingsUi.dp(context, 48));
        SettingsUi.markHeading(title);
        this.actions = SettingsUi.actionRow(context);
        for (View action : actions) this.actions.addView(action);
        setGravity(Gravity.CENTER_VERTICAL);
        addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT));
        addView(this.actions, new LayoutParams(0, LayoutParams.WRAP_CONTENT));
    }

    /** What it takes for no line to break, with the actions {@code beside} the title or in a row under it. */
    int widthOf(boolean beside) {
        int any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), row = 0;
        title.measure(any, any);
        for (int i = 0; i < actions.getChildCount(); i++) {
            actions.getChildAt(i).measure(any, any);
            row += actions.getChildAt(i).getMeasuredWidth();
        }
        return getPaddingLeft() + getPaddingRight()
                + (beside ? title.getMeasuredWidth() + row : Math.max(title.getMeasuredWidth(), row));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        boolean beside = widthOf(true) <= MeasureSpec.getSize(widthSpec);
        setOrientation(beside ? HORIZONTAL : VERTICAL);
        LayoutParams first = (LayoutParams) title.getLayoutParams();
        first.width = beside ? 0 : LayoutParams.MATCH_PARENT;
        first.weight = beside ? 1 : 0;
        actions.getLayoutParams().width = beside ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT;
        super.onMeasure(widthSpec, heightSpec);
    }
}
