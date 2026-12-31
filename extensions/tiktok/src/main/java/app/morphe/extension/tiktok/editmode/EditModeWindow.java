/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.Dialog;
import android.app.DialogFragment;
import android.app.FragmentManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.lang.ref.WeakReference;

/**
 * The see-through window edit mode draws in, over the TikTok screen it was opened on. TikTok
 * goes on running underneath, and its touches come here instead.
 */
@SuppressWarnings("deprecation")
public final class EditModeWindow extends DialogFragment {
    static final String TAG = "hushfeed_edit_mode";
    /** Light enough to judge a change by, and still dark enough for the outlines to read. */
    private static final float DIM = 0.35f;

    private static volatile WeakReference<EditModeWindow> shown = new WeakReference<>(null);

    @Nullable
    static EditModeWindow shown() {
        return shown.get();
    }

    static boolean show(Activity activity) {
        FragmentManager fragments = activity.getFragmentManager();
        EditModeWindow window = new EditModeWindow();
        fragments.beginTransaction().add(window, TAG).commitAllowingStateLoss();
        fragments.executePendingTransactions();
        if (!window.isAdded()) return false;
        shown = new WeakReference<>(window);
        return true;
    }

    void close() {
        if (shown.get() == this) shown = new WeakReference<>(null);
        dismissAllowingStateLoss();
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        setStyle(STYLE_NO_FRAME, android.R.style.Theme_Translucent_NoTitleBar);
        if (state == null) return;
        // Android brought it back with a new screen, and what it was editing went with the old one.
        setShowsDialog(false);
        dismissAllowingStateLoss();
    }

    @Override
    public Dialog onCreateDialog(Bundle state) {
        Dialog dialog = super.onCreateDialog(state);
        dialog.setTitle(L10n.t(getActivity(), "Edit mode"));
        return dialog;
    }

    /** Lays the window out over the whole screen, bars included, so both share one set of positions. */
    private static void cover(Window window, Window screen) {
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                | WindowManager.LayoutParams.FLAG_DIM_BEHIND
                | screen.getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setDimAmount(DIM);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        // A bar TikTok hid stays hidden, or its screen would move under the outlines.
        window.getDecorView().setSystemUiVisibility(screen.getDecorView().getSystemUiVisibility()
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        window.setAttributes(attributes);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        if (!getShowsDialog()) return null;
        // Android 6 refuses a window that was touched any earlier.
        cover(getDialog().getWindow(), getActivity().getWindow());
        Context context = getDialog().getContext();
        FrameLayout screen = new FrameLayout(context);
        FrameLayout controls = new FrameLayout(context);
        SystemBarInsets.applyTo(controls);
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        int margin = SettingsUi.dp(context, 8);
        top.setMargins(margin, margin, margin, 0);
        controls.addView(bar(context), top);
        screen.addView(controls);
        return screen;
    }

    private View bar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(SettingsUi.overlayBanner(context));
        bar.setPaddingRelative(SettingsUi.dp(context, 16), 0, SettingsUi.dp(context, 4), 0);
        TextView title = SettingsUi.text(context, L10n.t(context, "Edit mode"),
                SettingsUi.TEXT_TITLE, SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        SettingsUi.markHeading(title);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(action(context, L10n.t(context, "Done"), this::close));
        return bar;
    }

    private static TextView action(Context context, String label, Runnable onTap) {
        TextView action = SettingsUi.text(context, label, SettingsUi.TEXT_BODY,
                SettingsUi.OVERLAY_TEXT, Typeface.BOLD);
        action.setGravity(Gravity.CENTER);
        action.setMinimumWidth(SettingsUi.dp(context, 48));
        action.setMinimumHeight(SettingsUi.dp(context, 48));
        int side = SettingsUi.dp(context, 12);
        action.setPadding(side, 0, side, 0);
        action.setBackground(SettingsUi.overlayAction(context, SettingsUi.RADIUS_OVERLAY));
        action.setFocusable(true);
        action.setOnClickListener(tapped -> onTap.run());
        SettingsUi.markAsButton(action);
        return action;
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inWindow, Configuration configuration) {
        super.onPictureInPictureModeChanged(inWindow, configuration);
        if (inWindow) close();
    }

    @Override
    public void onDestroy() {
        if (shown.get() == this) shown = new WeakReference<>(null);
        super.onDestroy();
    }
}
