/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.content.Context;
import android.preference.DialogPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceGroup;
import android.preference.PreferenceManager;
import android.preference.PreferenceScreen;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.settings.L10n;

import java.util.ArrayList;
import java.util.List;

/** The rows of the settings pages as edit mode places them: by page, heading and English title. */
@SuppressWarnings("deprecation")
public final class SettingsPageRows {
    /** A row that changes something, or one box of a checklist. */
    public static final class Row {
        public final TikTokPreferenceFragment.Section page;
        /** Empty above the page's first heading. */
        public final String heading;
        public final String title;
        /** The row's key on its page. A box has its checklist's. */
        public final String key;
        /** The title of the checklist a box is in, or null for a whole row. */
        public final String checklist;
        /** The key of the setting behind a box, or null for a whole row. */
        public final String box;

        public Row(TikTokPreferenceFragment.Section page, String heading, String title, String key,
                String checklist, String box) {
            this.page = page;
            this.heading = heading;
            this.title = title;
            this.key = key;
            this.checklist = checklist;
            this.box = box;
        }
    }

    private SettingsPageRows() {
    }

    public static List<Row> read(PreferenceManager manager, Context context) {
        List<Row> rows = new ArrayList<>();
        Context english = L10n.inEnglish(context);
        PreferenceScreen scratch = manager.createPreferenceScreen(context);
        for (TikTokPreferenceFragment.Section page : TikTokPreferenceFragment.Section.values()) {
            // Colors and language builds its rows itself, and none of them is about a TikTok screen.
            if (page == TikTokPreferenceFragment.Section.LOOK) continue;
            try {
                PreferenceCategory category = SettingsPageIndex.createCategory(english, scratch, page);
                if (category == null) continue;
                collect(category, page, rows);
                scratch.removePreference(category);
            } catch (RuntimeException unreadable) {
                Logger.printException(() -> "Couldn't read the rows on " + page + " for edit mode", unreadable);
            }
        }
        return rows;
    }

    static void collect(PreferenceGroup page, TikTokPreferenceFragment.Section section, List<Row> rows) {
        String heading = "";
        for (Preference row : SettingsPageIndex.allRows(page)) {
            if (row instanceof SectionHeadingPreference) {
                heading = String.valueOf(row.getTitle());
            } else if (row instanceof SwitchListPreference) {
                for (SwitchListPreference.Item box : ((SwitchListPreference) row).items()) {
                    rows.add(new Row(section, heading, box.label, row.getKey(),
                            String.valueOf(row.getTitle()), box.setting.key));
                }
            } else if (Setting.getSettingFromPath(row.getKey()) != null || row instanceof DialogPreference) {
                // The other checklists save under keys of their own. What's left only acts or links.
                rows.add(new Row(section, heading, String.valueOf(row.getTitle()), row.getKey(), null, null));
            }
        }
    }
}
