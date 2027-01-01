/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** How many settings each section has, and each element of one. The ones without any aren't in here. */
final class SettingCounts {
    final Map<Section, Integer> sections = new EnumMap<>(Section.class);
    final Map<Element, Integer> elements = new EnumMap<>(Element.class);
    /** The settings pages each section's come from. */
    final Map<Section, Set<TikTokPreferenceFragment.Section>> pages = new EnumMap<>(Section.class);

    SettingCounts(List<SettingsPageRows.Row> rows) {
        for (SettingsPageRows.Row row : rows) {
            Section section = EditScreens.place(row);
            if (section == null) continue;
            sections.put(section, of(sections, section) + 1);
            if (!pages.containsKey(section)) pages.put(section, EnumSet.noneOf(TikTokPreferenceFragment.Section.class));
            pages.get(section).add(row.page);
            for (Element element : Element.values()) {
                if (element.section == section && element.isNamedBy(row)) elements.put(element, of(elements, element) + 1);
            }
        }
    }

    static <T> int of(Map<T, Integer> counts, T key) {
        Integer count = counts.get(key);
        return count == null ? 0 : count;
    }
}
