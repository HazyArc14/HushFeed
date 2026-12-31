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
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import app.morphe.extension.shared.GlobalLayoutHook;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.TikTokActivityHook;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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
    /** By then TalkBack has read what changed, and doesn't look for a place of its own any more. */
    private static final int READER_MS = 500;
    private static final String ROWS = "rows";

    private static volatile WeakReference<EditModeWindow> shown = new WeakReference<>(null);

    private final GlobalLayoutHook layouts = new GlobalLayoutHook();
    private final TikTokLabels labels = new TikTokLabels();
    private final EditModePlayback playback = new EditModePlayback();
    private EditModeRows rows;
    /** Holds what's drawn at the places it has in TikTok's window. */
    private FrameLayout layer;
    private SectionOutlines outlines;
    private ElementMarks marks;
    private EditModeBar bar;
    private boolean placing;
    private boolean closed;
    private ElementFinder found;
    /** The sections with room for an outline. */
    private Map<EditScreens.Section, Rect> placed = Collections.emptyMap();
    /** The section in the sheet, and the sheet, while one is open. */
    private EditScreens.Section editing;
    private SectionSheet sheet;
    @Nullable private AlertDialog moreSettings;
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
        close(true);
    }

    /** With {@code resume} what edit mode paused plays on. */
    void close(boolean resume) {
        closed = true;
        if (shown.get() == this) shown = new WeakReference<>(null);
        playback.end(resume);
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
        Dialog dialog = new Dialog(getActivity(), getTheme()) {
            @Override
            public void onBackPressed() {
                EditMode.guard(sheet == null ? EditModeWindow.this::close : sheet::back);
            }

            /** From Android 15 on a text with the focus keeps Escape, and a dialog cancels on it without asking. */
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getKeyCode() != KeyEvent.KEYCODE_ESCAPE) return super.dispatchKeyEvent(event);
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) onBackPressed();
                return true;
            }
        };
        dialog.setTitle(L10n.t(getActivity(), "Edit mode"));
        return dialog;
    }

    /** Lays the window out over the whole screen, bars included, so both share one set of positions. */
    private static void cover(Window window, Window screen) {
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                | WindowManager.LayoutParams.FLAG_DIM_BEHIND
                // The sheet has pictures of the screen, so what's kept out of screenshots stays out.
                | screen.getAttributes().flags & (WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_SECURE));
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) hideBars(window, screen);
    }

    /** What the flags don't know: a bar that was hidden through its controller. */
    @RequiresApi(Build.VERSION_CODES.R)
    private static void hideBars(Window window, Window screen) {
        WindowInsets theirs = screen.getDecorView().getRootWindowInsets();
        WindowInsetsController ours = window.getInsetsController();
        if (theirs == null || ours == null) return;
        ours.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        for (int bar : new int[] {WindowInsets.Type.statusBars(), WindowInsets.Type.navigationBars()}) {
            if (!theirs.isVisible(bar)) ours.hide(bar);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        if (!getShowsDialog()) return null;
        try {
            return build();
        } catch (Throwable ex) {
            // On Android 7 and older an error in here would keep TikTok from using its fragments again.
            Logger.printException(() -> "Could not build edit mode's window", ex);
            setShowsDialog(false);
            close();
            return null;
        }
    }

    private View build() {
        // Android 6 refuses a window that was touched any earlier.
        cover(getDialog().getWindow(), getActivity().getWindow());
        Context context = getDialog().getContext();
        layer = new FrameLayout(context);
        outlines = new SectionOutlines(context, this::open);
        layer.addView(outlines);
        marks = new ElementMarks(context);
        layer.addView(marks);
        bar = new EditModeBar(context, this::showMore, this::close);
        // Among the outlines, so a screen reader gets to it where it is on the screen.
        outlines.addView(bar, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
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
        if (closed) return;
        playback.start();
        layer.post(this::readRows);
    }

    @Override
    public void onStop() {
        layouts.detach();
        playback.stop();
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
            found = new ElementFinder(activity);
            boolean nothing = withSettings != null;
            int width = found.area.width();
            for (SectionBounds.Part part : found.rest) width = Math.min(width, part.pane.width());
            for (SectionBounds.Part part : found.all()) nothing = nothing && !withSettings.contains(part.section);
            bar.showNotice(nothing);
            int side = SettingsUi.dp(activity, BAR_SIDE_DP), height = bar.heightFor(width - 2 * side);
            SectionBounds bounds = new SectionBounds(found.edges, found.rest, height,
                    SettingsUi.dp(activity, SectionBounds.GAP_DP), SettingsUi.dp(activity, SectionBounds.LEAST_DP));
            boolean room = !bounds.bar.isEmpty();
            placed = room ? bounds.outlines : Collections.emptyMap();
            if (placed.containsKey(editing)) {
                // Alone on the screen now, it makes room for the line around the picked element.
                Rect open = placed.get(editing);
                int line = SettingsUi.dp(activity, ElementMarks.WIDTH_DP);
                open.inset(-line, -line);
                open.intersect(found.panes.get(editing));
            }
            outlines.place(placed, editing);
            Rect at = room ? bounds.bar : found.area;
            SectionOutlines.move(bar, new Rect(at.left + side, at.top, at.right - side, at.top + height));
            bar.setVisibility(sheet == null ? View.VISIBLE : View.GONE);
            if (sheet == null) return;
            sheet.update(found, placed);
            sheet.fit(getView(), placed.get(editing));
            mark();
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not outline the screen for edit mode", ex);
            // There may be nothing to see and tap now, and the window still takes every touch.
            if (sheet == null) close();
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
            findSettings();
            placeSoon();
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not read the settings for edit mode", ex);
        }
    }

    private void findSettings() {
        Set<EditScreens.Section> sections = EnumSet.noneOf(EditScreens.Section.class);
        for (SettingsPageRows.Row row : rows.all()) {
            EditScreens.Section section = EditScreens.place(row);
            if (section != null) sections.add(section);
        }
        withSettings = sections;
    }

    /** What has no outline to tap: sections there's no room for, or nothing in sight of, and whole pages. */
    private void showMore() {
        if (moreSettings != null && moreSettings.isShowing()) return;
        Activity activity = getActivity();
        if (withSettings == null) findSettings();
        List<EditScreens.Section> sections = new ArrayList<>();
        List<CharSequence> titles = new ArrayList<>();
        for (EditScreens.Section section : found.panes.keySet()) {
            if (placed.containsKey(section) || !withSettings.contains(section)) continue;
            sections.add(section);
            titles.add(EditScreens.title(activity, section));
        }
        List<TikTokPreferenceFragment.Section> pages = EditScreens.pagesOffScreen(rows.all());
        for (TikTokPreferenceFragment.Section page : pages) titles.add(SettingsPageRows.title(activity, page));
        SettingsUi.syncDarkMode(activity);
        moreSettings = new AlertDialog.Builder(activity)
                .setTitle(L10n.t(activity, "More settings"))
                .setItems(titles.toArray(new CharSequence[0]), (ignored, which) -> EditMode.guard(() -> {
                    if (which < sections.size()) open(sections.get(which));
                    else TikTokActivityHook.openSettingsPage(pages.get(which - sections.size()).name());
                }))
                .setNegativeButton(L10n.t(activity, "Cancel"), null)
                .show();
        SettingsUi.styleStandardAlertDialog(moreSettings);
    }

    private void open(EditScreens.Section section) {
        Activity activity = getActivity();
        if (activity == null || sheet != null) return;
        try {
            SettingsUi.syncDarkMode(activity);
            sheet = new SectionSheet(activity, getDialog().getContext(), section, found, placed, labels, rows,
                    this::mark, this::closeSheet);
            editing = section;
            ((ViewGroup) getView()).addView(sheet);
            reach(false);
            place();
            moveFocus(sheet, sheet.title());
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not open " + section + " in edit mode", ex);
            closeSheet();
        }
    }

    private void closeSheet() {
        View opened = outlines.views.get(editing);
        if (sheet != null) sheet.release();
        // A lock can close edit mode while Save is still writing.
        if (getView() == null) return;
        if (sheet != null) ((ViewGroup) getView()).removeView(sheet);
        sheet = null;
        editing = null;
        marks.show(Collections.emptyList(), Collections.emptyList());
        reach(true);
        place();
        if (opened != null) moveFocus(opened, opened);
    }

    /** Keeps the keyboard and TalkBack out of the outlines while a sheet is over them. */
    private void reach(boolean outlines) {
        layer.setDescendantFocusability(outlines ? ViewGroup.FOCUS_BEFORE_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        layer.setImportantForAccessibility(outlines ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    /** Takes a keyboard and a screen reader along when what they were on is covered or gone. */
    static void moveFocus(View keyboard, View reader) {
        keyboard.requestFocus();
        reader.postDelayed(() -> EditMode.guard(() -> reader.performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)), READER_MS);
    }

    private void mark() {
        if (sheet == null) return;
        Rect outline = placed.get(editing);
        marks.show(sheet.going(), sheet.picked(outline));
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inWindow, Configuration configuration) {
        super.onPictureInPictureModeChanged(inWindow, configuration);
        if (inWindow) close();
    }

    @Override
    public void onDestroy() {
        if (shown.get() == this) shown = new WeakReference<>(null);
        if (moreSettings != null) moreSettings.dismiss();
        if (sheet != null) EditMode.guard(sheet::drop);
        playback.end(false);
        super.onDestroy();
    }
}
