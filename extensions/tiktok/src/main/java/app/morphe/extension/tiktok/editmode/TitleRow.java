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

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** A heading with its actions beside it, or under it where they don't fit. */
final class TitleRow extends LinearLayout {
    private static final int HEIGHT_DP = 48;
    /** What {@link #setInstead} leaves of the row's width before the actions go under it. */
    private static final int LEAST_INSTEAD_DP = 96;
    /** Around an action's word, and the room between two actions in a sheet. */
    static final int ACTION_SIDE_DP = 8, ACTION_GAP_DP = 8;

    final TextView title;
    private final ViewGroup actions;
    /** The room between two actions. */
    private final int gap;
    /** Where the title is otherwise. */
    @Nullable private View instead;
    /** The actions don't fit beside something else in the title's place. */
    private boolean breaksInstead;

    /** On top of the sheet, or of a page in it. */
    static TitleRow inSheet(Context context, String title, TextView... actions) {
        TitleRow row = new TitleRow(context, ACTION_GAP_DP, SettingsUi.text(context, title,
                SettingsUi.TEXT_TITLE_LARGE, SettingsUi.textPrimary(), Typeface.BOLD), actions);
        int edge = SettingsUi.dp(context, 4);
        row.setPaddingRelative(SettingsUi.dp(context, 16), edge, SettingsUi.dp(context, ACTION_SIDE_DP), edge);
        return row;
    }

    static TextView action(Context context, String label, boolean primary, Runnable onTap) {
        TextView action = SettingsUi.text(context, label, SettingsUi.TEXT_BODY, 0, Typeface.NORMAL);
        int side = SettingsUi.dp(context, ACTION_SIDE_DP);
        action.setPadding(side, 0, side, 0);
        action.setOnClickListener(tapped -> EditMode.guard(onTap));
        SettingsUi.styleTextAction(action, primary);
        action.setForeground(SettingsUi.focusRing(context, SettingsUi.RADIUS_CONTROL));
        return action;
    }

    TitleRow(Context context, int gapDp, TextView title, View... actions) {
        super(context);
        gap = SettingsUi.dp(context, gapDp);
        this.title = title;
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        title.setMinimumHeight(SettingsUi.dp(context, HEIGHT_DP));
        SettingsUi.markHeading(title);
        this.actions = SettingsUi.actionRow(context, gapDp);
        for (View action : actions) this.actions.addView(action);
        setGravity(Gravity.CENTER_VERTICAL);
        addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT));
        addView(this.actions, new LayoutParams(0, LayoutParams.WRAP_CONTENT));
    }

    /** Puts {@code view} in the title's place, or with null the title back. */
    void setInstead(@Nullable View view) {
        if (instead != null) removeView(instead);
        instead = view;
        title.setVisibility(view == null ? VISIBLE : GONE);
        if (view != null) addView(view, 0, new LayoutParams(0, LayoutParams.WRAP_CONTENT));
    }

    /** How high the row is with something in the title's place. */
    int heightInstead() {
        return getPaddingTop() + SettingsUi.dp(getContext(), HEIGHT_DP) + (breaksInstead ? actions.getHeight() : 0) + getPaddingBottom();
    }

    /** What it takes for no line to break, with the actions {@code beside} the title or in a row under it. */
    int widthOf(boolean beside) {
        int any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        title.measure(any, any);
        return widthOf(beside, instead == null ? title.getMeasuredWidth() : SettingsUi.dp(getContext(), LEAST_INSTEAD_DP));
    }

    private int widthOf(boolean beside, int first) {
        int any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), row = 0;
        for (int i = 0; i < actions.getChildCount(); i++) {
            actions.getChildAt(i).measure(any, any);
            row += (i > 0 ? gap : 0) + actions.getChildAt(i).getMeasuredWidth();
        }
        return getPaddingLeft() + getPaddingRight() + (beside ? first + row : Math.max(first, row));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        breaksInstead = widthOf(true, SettingsUi.dp(getContext(), LEAST_INSTEAD_DP)) > width;
        boolean beside = widthOf(true) <= width;
        setOrientation(beside ? HORIZONTAL : VERTICAL);
        LayoutParams first = (LayoutParams) (instead == null ? title : instead).getLayoutParams();
        first.width = beside ? 0 : LayoutParams.MATCH_PARENT;
        first.weight = beside ? 1 : 0;
        actions.getLayoutParams().width = beside ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT;
        super.onMeasure(widthSpec, heightSpec);
    }
}
