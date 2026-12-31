/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.SettingsMenuPreference;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.Collections;
import java.util.List;

/** The report on one element, exactly as its file will hold it, with settings that may do already. */
final class ReportPage extends LinearLayout {
    private static final int MOST_ROWS = 3;

    private final TitleRow top;
    private final LinearLayout column;
    private final int side, gap;

    ReportPage(Activity activity, Context context, LooseElement element, @Nullable Bitmap bitmap, String report,
            EditModeRows rows, Runnable onBack) {
        super(context);
        side = SettingsUi.dp(context, 16);
        gap = SettingsUi.dp(context, 8);
        setOrientation(VERTICAL);
        top = TitleRow.inSheet(context, element.title(context),
                TitleRow.action(context, L10n.t(context, "Back"), false, onBack));
        addView(top);
        String file = ElementReport.fileName(element.englishTitle(context));
        ViewGroup actions = SettingsUi.actionRow(context);
        actions.setPaddingRelative(0, 0, SettingsUi.dp(context, 4), 0);
        actions.addView(TitleRow.action(context, L10n.t(context, "Save report"), true, () -> ReportFile.save(activity, file, report)));
        actions.addView(TitleRow.action(context, L10n.t(context, "Copy details"), false, () -> copy(report)));
        addView(actions, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        column = new LinearLayout(context);
        column.setOrientation(VERTICAL);
        SystemBarInsets.padUnderBottomBar(column, side);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(column);
        addView(scroll);

        if (bitmap != null) {
            ImageView picture = ElementTile.picture(context);
            picture.setImageBitmap(bitmap);
            picture.setVisibility(VISIBLE);
            add(picture, SettingsUi.dp(context, SectionSheet.PICTURE_DP), side);
        }
        addMatches(element.meaning(context), rows);
        add(SettingsUi.text(context, L10n.t(context, "This is exactly what the file will hold. Nothing is sent."),
                SettingsUi.TEXT_BODY_SMALL, SettingsUi.textSecondary(), Typeface.NORMAL), LayoutParams.WRAP_CONTENT, side);
        TextView text = SettingsUi.text(context, report, SettingsUi.TEXT_LABEL, SettingsUi.textPrimary(), Typeface.NORMAL);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextIsSelectable(true);
        // It's in English, whichever way the reader's language runs.
        text.setTextDirection(TEXT_DIRECTION_LTR);
        text.setPadding(gap, gap, gap, gap);
        text.setBackground(SettingsUi.borderedSurface(context, SettingsUi.RADIUS_CARD, false));
        add(text, LayoutParams.WRAP_CONTENT, side);
    }

    View title() {
        return top.title;
    }

    private void add(View view, int height, int side) {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, height);
        params.setMargins(side, 0, side, gap);
        column.addView(view, params);
    }

    /** The settings the search finds for what the element is, each opening its row. */
    private void addMatches(@Nullable String meaning, EditModeRows rows) {
        List<SettingsPageRows.Row> matches = meaning == null ? Collections.emptyList()
                : SettingsPageRows.matching(rows.all(), meaning);
        if (matches.isEmpty()) return;
        Context context = getContext();
        add(SettingsUi.sectionTitle(context, L10n.t(context, "Hushfeed may already have this")), LayoutParams.WRAP_CONTENT, side);
        for (SettingsPageRows.Row row : matches.subList(0, Math.min(MOST_ROWS, matches.size()))) {
            String title = L10n.t(context, row.title);
            if (row.checklist != null) title = L10n.f(context, "%1$s: %2$s", L10n.t(context, row.checklist), title);
            TextView link = SettingsUi.text(context, L10n.f(context, "%1$s (%2$s)", title, SettingsPageRows.title(context, row.page)),
                    SettingsUi.TEXT_BODY, SettingsUi.textPrimary(), Typeface.NORMAL);
            link.setMinimumHeight(SettingsUi.dp(context, 48));
            link.setGravity(Gravity.CENTER_VERTICAL);
            link.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
            link.setPadding(side, gap, side, gap);
            Drawable chevron = new SettingsMenuPreference.ChevronDrawable(context);
            chevron.setBounds(0, 0, SettingsUi.dp(context, 24), SettingsUi.dp(context, 24));
            link.setCompoundDrawablesRelative(null, null, chevron, null);
            link.setBackground(SettingsUi.listRow(context, Color.TRANSPARENT));
            link.setForeground(SettingsUi.focusRing(context, SettingsUi.RADIUS_CONTROL));
            link.setFocusable(true);
            link.setOnClickListener(tapped -> EditMode.guard(() -> rows.openPage(row.page, row.key)));
            SettingsUi.markAsButton(link);
            add(link, LayoutParams.WRAP_CONTENT, 0);
        }
    }

    private void copy(String report) {
        try {
            Utils.setClipboard(getContext(), "Hushfeed element report", report);
            Utils.showToastShort(L10n.t(getContext(), "Copied to the clipboard"));
        } catch (RuntimeException refused) {
            Logger.printException(() -> "Could not copy a report", refused);
            Utils.showToastShort(L10n.t(getContext(), "Couldn't copy the report. Use Save report instead."));
        }
    }
}
