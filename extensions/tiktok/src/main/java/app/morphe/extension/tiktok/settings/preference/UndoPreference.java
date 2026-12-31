/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.content.Context;
import android.graphics.Typeface;
import android.preference.Preference;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.editmode.EditMode;
import app.morphe.extension.tiktok.settings.L10n;

/** Right under a row that was changed in edit mode. Says so, and a tap puts only that row back. */
@SuppressWarnings("deprecation")
final class UndoPreference extends Preference {
    UndoPreference(Preference row, Runnable undo) {
        super(row.getContext());
        setTitle(L10n.f(getContext(), "%1$s: %2$s", L10n.t(getContext(), "Undo"), row.getTitle()));
        setPersistent(false);
        setOrder(row.getOrder() + 1);
        setOnPreferenceClickListener(tapped -> {
            EditMode.guard(undo);
            return true;
        });
    }

    @Override
    protected View onCreateView(ViewGroup parent) {
        Context context = getContext();
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView changed = SettingsUi.text(context, L10n.t(context, "Changed"),
                SettingsUi.TEXT_LABEL, SettingsUi.textSecondary(), Typeface.NORMAL);
        changed.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        line.addView(changed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView undo = SettingsUi.text(context, L10n.t(context, "Undo"),
                SettingsUi.TEXT_BODY, SettingsUi.accent(), Typeface.BOLD);
        undo.setId(android.R.id.button1);
        line.addView(undo);
        return line;
    }

    @Override
    protected void onBindView(View view) {
        super.onBindView(view);
        // The list can hand over the line of another row.
        view.findViewById(android.R.id.button1).setContentDescription(getTitle());
    }
}
