/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;

/** Tells a screen reader that a button opens and closes something, and which it is now. */
final class FoldState extends View.AccessibilityDelegate {
    private boolean open;

    /** {@code more} is read last, after the state. */
    void set(View button, boolean open, String name, @Nullable String more) {
        this.open = open;
        Context context = button.getContext();
        String state = L10n.t(context, open ? "Expanded" : "Collapsed"), all = name;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) button.setStateDescription(state);
        else all = L10n.f(context, "%1$s. %2$s", name, state);
        button.setContentDescription(more == null ? all : L10n.f(context, "%1$s. %2$s", all, more));
    }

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
