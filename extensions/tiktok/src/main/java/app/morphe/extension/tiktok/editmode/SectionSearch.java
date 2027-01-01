/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsSearchInputPreference;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** The box that filters the settings of a long section, and the way on when it finds none of them. */
final class SectionSearch extends LinearLayout {
    interface Settings {
        /** Lists what {@code query} finds, or everything for an empty one, and answers how many that is. */
        int find(String query);

        /** The same search in all of Hushfeed's settings. */
        void findInAll(String query);
    }

    /** The number of results starts there too. */
    private static final int SIDE_DP = 20;

    private final SettingsSearchInputPreference box;
    private final Settings settings;
    private final LinearLayout none;

    SectionSearch(Context context, Settings settings) {
        super(context);
        this.settings = settings;
        setOrientation(VERTICAL);
        setPadding(0, 0, 0, SettingsUi.dp(context, 8));
        // Like the tiles, it's what's in it that a screen reader goes to.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        box = new SettingsSearchInputPreference(context, L10n.t(context, "Search this section"),
                typed -> EditMode.guard(() -> search(typed.trim())));
        View row = box.getView(null, this);
        row.findViewWithTag("settings_search_clear").setForeground(SettingsUi.focusRing(context, SettingsUi.RADIUS_FIELD));
        addView(row);

        none = new LinearLayout(context);
        none.setOrientation(VERTICAL);
        TextView text = SettingsUi.text(context, L10n.t(context, "No matching settings"),
                SettingsUi.TEXT_BODY, SettingsUi.textPrimary(), Typeface.NORMAL);
        int side = SettingsUi.dp(context, SIDE_DP);
        text.setPaddingRelative(side, SettingsUi.dp(context, 8), side, 0);
        none.addView(text);
        TextView all = TitleRow.action(context, L10n.t(context, "Search all settings"), true,
                () -> settings.findInAll(query()));
        all.setGravity(Gravity.CENTER_VERTICAL);
        all.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        LayoutParams place = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        place.setMarginStart(side - all.getPaddingLeft());
        none.addView(all, place);
        none.setVisibility(GONE);
        addView(none);
    }

    private String query() {
        return box.getQuery().trim();
    }

    boolean isEmpty() {
        return query().isEmpty();
    }

    void clear() {
        box.setQuery("");
    }

    private void search(String query) {
        int found = settings.find(query);
        if (query.isEmpty()) box.hideResultCount();
        else box.showResultCount(found);
        none.setVisibility(query.isEmpty() || found > 0 ? GONE : VISIBLE);
    }
}
