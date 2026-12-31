/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsMenuPreference;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** A row that opens and closes what's under it, as the settings' folded headings do. */
final class FoldRow extends LinearLayout {
    private final String title, summary;
    private final View folded;
    private final ImageView chevron;
    private boolean open;

    /** {@code folded} starts closed, and isn't added to anything here. */
    FoldRow(Context context, String title, String summary, View folded) {
        super(context);
        this.title = title;
        this.summary = summary;
        this.folded = folded;
        int side = SettingsUi.dp(context, 16), gap = SettingsUi.dp(context, 8);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(SettingsUi.dp(context, 48));
        setPadding(side, gap, side, gap);
        setBackground(SettingsUi.listRow(context, Color.TRANSPARENT));
        setForeground(SettingsUi.focusRing(context, SettingsUi.RADIUS_CONTROL));
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);
        texts.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        texts.addView(SettingsUi.text(context, title, SettingsUi.TEXT_BODY, SettingsUi.textPrimary(), Typeface.NORMAL));
        texts.addView(SettingsUi.text(context, summary, SettingsUi.TEXT_BODY_SMALL, SettingsUi.textSecondary(), Typeface.NORMAL));
        addView(texts, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        chevron = new ImageView(context);
        chevron.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int size = SettingsUi.dp(context, 24);
        addView(chevron, new LayoutParams(size, size));
        setFocusable(true);
        setOnClickListener(tapped -> EditMode.guard(() -> setOpen(!open)));
        setAccessibilityDelegate(new Reader());
        setOpen(false);
    }

    private void setOpen(boolean open) {
        this.open = open;
        folded.setVisibility(open ? VISIBLE : GONE);
        chevron.setImageDrawable(new SettingsMenuPreference.ChevronDrawable(getContext(), open ? -1 : 1));
        String state = L10n.t(getContext(), open ? "Expanded" : "Collapsed");
        String name = title;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setStateDescription(state);
        else name = L10n.f(getContext(), "%1$s. %2$s", title, state);
        setContentDescription(L10n.f(getContext(), "%1$s. %2$s", name, summary));
    }

    private final class Reader extends AccessibilityDelegate {
        @Override
        public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(Button.class.getName());
            info.addAction(open ? AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE
                    : AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
        }

        @Override
        public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
            boolean toggles = action == (open ? AccessibilityNodeInfo.ACTION_COLLAPSE : AccessibilityNodeInfo.ACTION_EXPAND);
            return toggles ? host.performClick() : super.performAccessibilityAction(host, action, arguments);
        }
    }
}
