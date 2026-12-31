/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;

import java.util.List;

/** The settings rows edit mode shows, on a preference screen of their own. */
@SuppressWarnings("deprecation")
public final class EditModeRows extends TikTokPreferenceBinding {
    @Override
    protected void initialize() {
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(getActivity()));
    }

    /** Built here, since the layout Android has for this would go through TikTok's own inflater. */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        ListView list = new ListView(getActivity());
        list.setId(android.R.id.list);
        return list;
    }

    public List<SettingsPageRows.Row> all() {
        return SettingsPageRows.all(getPreferenceManager(), getActivity());
    }

    public boolean readNext() {
        return SettingsPageRows.readNext(getPreferenceManager(), getActivity());
    }
}
