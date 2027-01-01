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

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SearchMatch;
import app.morphe.extension.tiktok.settings.SearchText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The rows of the settings pages as edit mode places them: by page, heading and English title. */
@SuppressWarnings("deprecation")
public final class SettingsPageRows {
    /** A row that changes something, or one box of a checklist. */
    public static final class Row implements SearchMatch.Row {
        public final TikTokPreferenceFragment.Section page;
        /** Empty above the page's first heading. */
        public final String heading;
        public final String title;
        /** What stands under the title, or an empty string. */
        public final String summary;
        /** The row's key on its page. A box has its checklist's. */
        public final String key;
        /** The title of the checklist a box is in, or null for a whole row. */
        public final String checklist;
        /** The key of the setting behind a box, or null for a whole row. */
        public final String box;
        /** Whether turning it on takes something off the screen. */
        public final boolean hides;

        public Row(TikTokPreferenceFragment.Section page, String heading, String title, String summary, String key,
                String checklist, String box, boolean hides) {
            this.page = page;
            this.heading = heading;
            this.title = title;
            this.summary = summary;
            this.key = key;
            this.checklist = checklist;
            this.box = box;
            this.hides = hides;
        }

        /** The setting behind the row, or null when the row saves under keys of its own. */
        public Setting<?> setting() {
            return Setting.getSettingFromPath(box == null ? key : box);
        }

        /** Its title in the user's language, after its checklist's. */
        public String name(Context context) {
            String name = L10n.t(context, title);
            return checklist == null ? name : L10n.f(context, "%1$s: %2$s", L10n.t(context, checklist), name);
        }

        @Override public String searchedText() {
            return SearchText.normalize(title + " " + summary + " " + heading);
        }

        @Override public String titleText() {
            return SearchText.normalize(title);
        }
    }

    private static final List<Row> READ = new ArrayList<>();
    private static int pagesRead;

    private SettingsPageRows() {
    }

    /** Every row. They stay the same until TikTok restarts, so each page is read once. */
    public static List<Row> all(PreferenceManager manager, Context context) {
        boolean more = true;
        while (more) more = readNext(manager, context);
        return Collections.unmodifiableList(READ);
    }

    /** Reads one more page, for a caller that can't hold up a frame. False when that was the last one. */
    public static boolean readNext(PreferenceManager manager, Context context) {
        TikTokPreferenceFragment.Section[] pages = TikTokPreferenceFragment.Section.values();
        if (pagesRead == pages.length) return false;
        TikTokPreferenceFragment.Section page = pages[pagesRead++];
        // Colors and language builds its rows itself, and none of them is about a TikTok screen.
        if (page != TikTokPreferenceFragment.Section.LOOK) {
            try {
                PreferenceCategory category = SettingsPageIndex.createCategory(
                        L10n.inEnglish(context), manager.createPreferenceScreen(context), page);
                if (category != null) collect(category, page, READ);
            } catch (RuntimeException unreadable) {
                Logger.printException(() -> "Couldn't read the rows on " + page + " for edit mode", unreadable);
            }
        }
        return pagesRead < pages.length;
    }

    /** What the settings search finds for {@code words}, best first, except inside a word, as "ok" is in "TikTok". */
    public static List<Row> matching(List<Row> rows, String words) {
        List<Row> matching = new ArrayList<>();
        String folded = SearchText.normalize(words);
        for (Row row : SearchMatch.rank(rows, words)) {
            if (SearchText.containsWord(row.searchedText(), folded)) matching.add(row);
        }
        return matching;
    }

    /** Whether the bundle carries the patches behind {@code page}. */
    public static boolean isAvailable(TikTokPreferenceFragment.Section page) {
        return SettingsPageIndex.isAvailable(page);
    }

    public static String title(Context context, TikTokPreferenceFragment.Section page) {
        return L10n.t(context, page.title);
    }

    public static void resetForTests() {
        READ.clear();
        pagesRead = 0;
    }

    static void collect(PreferenceGroup page, TikTokPreferenceFragment.Section section, List<Row> rows) {
        String heading = "";
        for (Preference row : SettingsPageIndex.allRows(page)) {
            if (row instanceof SectionHeadingPreference) {
                heading = String.valueOf(row.getTitle());
            } else if (row instanceof SwitchListPreference) {
                SwitchListPreference list = (SwitchListPreference) row;
                for (SwitchListPreference.Item box : list.items()) {
                    rows.add(new Row(section, heading, box.label, "", row.getKey(),
                            String.valueOf(row.getTitle()), box.setting.key, list.hides()));
                }
            } else if (Setting.getSettingFromPath(row.getKey()) != null || row instanceof DialogPreference) {
                // The other checklists save under keys of their own. What's left only acts or links.
                String title = String.valueOf(row.getTitle());
                String summary = row.getSummary() == null ? "" : row.getSummary().toString();
                rows.add(new Row(section, heading, title, summary, row.getKey(), null, null,
                        row instanceof TogglePreference && title.startsWith("Hide ")));
            }
        }
    }
}
