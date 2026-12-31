/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.app.FragmentManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.GlobalLayoutHook;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.TikTokActivityHook;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The see-through window edit mode draws in, over the TikTok screen it was opened on. TikTok
 * goes on running underneath, and its touches come here instead.
 */
@SuppressWarnings("deprecation")
public final class EditModeWindow extends DialogFragment {
    static final String TAG = "hushfeed_edit_mode";
    /** Light enough to judge a change by, and still dark enough for the outlines to read. */
    private static final float DIM = 0.35f;

    private static final int BAR_SIDE_DP = 8;
    private static final String ROWS = "rows";

    private static volatile WeakReference<EditModeWindow> shown = new WeakReference<>(null);

    private final GlobalLayoutHook layouts = new GlobalLayoutHook();
    private EditModeRows rows;
    /** Holds what's drawn at the places it has in TikTok's window. */
    private FrameLayout layer;
    private SectionOutlines outlines;
    private EditModeBar bar;
    private boolean placing;
    /** The sections some setting belongs to, or null until the rows are read. */
    private Set<EditScreens.Section> withSettings;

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
        if (state == null) {
            rows = new EditModeRows();
            getChildFragmentManager().beginTransaction().add(rows, ROWS).commit();
            return;
        }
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
        layer = new FrameLayout(context);
        outlines = new SectionOutlines(context);
        layer.addView(outlines);
        bar = new EditModeBar(context, this::showMore, this::close);
        layer.addView(bar, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
        FrameLayout screen = new FrameLayout(context);
        screen.addView(layer);
        screen.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) placeSoon();
        });
        return screen;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (layer == null) return;
        layouts.install((ViewGroup) getActivity().getWindow().getDecorView(), this::placeSoon);
        place();
        layer.post(this::readRows);
    }

    @Override
    public void onStop() {
        layouts.detach();
        super.onStop();
    }

    /** Once the frame TikTok is laying out has settled, so what it moves as it draws counts too. */
    private void placeSoon() {
        if (placing) return;
        placing = true;
        layer.postOnAnimation(this::place);
    }

    private void place() {
        placing = false;
        Activity activity = getActivity();
        if (activity == null || getView() == null) return;
        try {
            if (getView().isLaidOut()) {
                // A cutout can move TikTok's window and not this one, which covers it.
                int[] theirs = new int[2], ours = new int[2];
                activity.getWindow().getDecorView().getLocationOnScreen(theirs);
                getView().getLocationOnScreen(ours);
                layer.setTranslationX(theirs[0] - ours[0]);
                layer.setTranslationY(theirs[1] - ours[1]);
            }
            ElementFinder found = new ElementFinder(activity);
            boolean nothing = withSettings != null;
            int width = found.area.width();
            for (SectionBounds.Part part : found.rest) width = Math.min(width, part.pane.width());
            for (SectionBounds.Part part : found.all()) nothing = nothing && !withSettings.contains(part.section);
            bar.showNotice(nothing);
            int side = SettingsUi.dp(activity, BAR_SIDE_DP), height = bar.heightFor(width - 2 * side);
            SectionBounds bounds = new SectionBounds(found.edges, found.rest, height,
                    SettingsUi.dp(activity, SectionBounds.GAP_DP), SettingsUi.dp(activity, SectionBounds.LEAST_DP));
            boolean room = !bounds.bar.isEmpty();
            outlines.place(room ? bounds.outlines : Collections.emptyMap());
            Rect at = room ? bounds.bar : found.area;
            SectionOutlines.move(bar, new Rect(at.left + side, at.top, at.right - side, at.top + height));
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not outline the screen for edit mode", ex);
        }
    }

    /** A page at a time, since all of them take longer than a frame and the outlines don't need them. */
    private void readRows() {
        if (getActivity() == null) return;
        try {
            if (rows.readNext()) {
                layer.post(this::readRows);
                return;
            }
            Set<EditScreens.Section> sections = EnumSet.noneOf(EditScreens.Section.class);
            for (SettingsPageRows.Row row : rows.all()) {
                EditScreens.Section section = EditScreens.place(row);
                if (section != null) sections.add(section);
            }
            withSettings = sections;
            placeSoon();
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not read the settings for edit mode", ex);
        }
    }

    private void showMore() {
        Activity activity = getActivity();
        List<TikTokPreferenceFragment.Section> pages = EditScreens.pagesOffScreen(rows.all());
        CharSequence[] titles = new CharSequence[pages.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = SettingsPageRows.title(activity, pages.get(i));
        SettingsUi.syncDarkMode(activity);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(L10n.t(activity, "More settings"))
                .setItems(titles, (ignored, which) -> TikTokActivityHook.openSettingsPage(pages.get(which).name()))
                .setNegativeButton(L10n.t(activity, "Cancel"), null)
                .show();
        SettingsUi.styleStandardAlertDialog(dialog);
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
