/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** How many settings each section has, and each element of one. The ones without any aren't in here. */
final class SettingCounts {
    final Map<Section, Integer> sections = new EnumMap<>(Section.class);
    final Map<Element, Integer> elements = new EnumMap<>(Element.class);

    SettingCounts(List<SettingsPageRows.Row> rows) {
        for (SettingsPageRows.Row row : rows) {
            Section section = EditScreens.place(row);
            if (section == null) continue;
            sections.put(section, of(sections, section) + 1);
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
