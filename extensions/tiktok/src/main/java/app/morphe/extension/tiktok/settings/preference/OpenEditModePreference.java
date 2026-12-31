/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.app.Activity;
import android.content.Context;
import android.preference.Preference;
import android.view.View;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.HushfeedPause;
import app.morphe.extension.shared.settings.preference.ImmediateAction;
import app.morphe.extension.tiktok.editmode.EditMode;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;

/** The way into edit mode without a two-finger hold, which TalkBack keeps for itself. */
@SuppressWarnings("deprecation")
public final class OpenEditModePreference extends Preference implements ImmediateAction {
    /** The row's key, so the settings search can index it; no Setting has it. */
    static final String KEY = "action_open_edit_mode";

    @Override public boolean actsOnTap() {
        return true;
    }

    public OpenEditModePreference(Context context) {
        super(context);
        setKey(KEY);
        setTitle(L10n.t(context, "Open edit mode"));
        setSummary(L10n.t(context, "Closes the settings and edits the TikTok screen behind them."));
        setOnPreferenceClickListener(preference -> {
            if (HushfeedPause.isPaused()) {
                Utils.showToastShort(L10n.t(context, "Hushfeed is paused"));
            } else if (!Settings.EDIT_MODE.get()) {
                Utils.showToastShort(L10n.t(context, "Turn on Edit mode first"));
            } else {
                EditMode.openBehind((Activity) context);
            }
            return true;
        });
    }

    @Override protected void onBindView(View view) {
        super.onBindView(view);
        SettingsUi.styleTitleAndSummary(view);
    }
}
