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
import android.os.SystemClock;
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
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.TikTokActivityHook;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.SettingsActionBanner;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The see-through window edit mode draws in, over the TikTok screen it was opened on. TikTok
 * goes on running underneath, and its touches come here instead.
 */
@SuppressWarnings("deprecation")
public final class EditModeWindow extends DialogFragment {
    static final String TAG = "hushfeed_edit_mode";
    /** Light enough to judge a change by, and still dark enough for the outlines to read. */
    private static final float DIM = 0.35f;

    /** By then TalkBack has read what changed, and doesn't look for a place of its own any more. */
    private static final int READER_MS = 500;
    /** A wait that's over sooner isn't worth telling. */
    private static final int WAIT_MS = 150;
    private static final String ROWS = "rows";
    static final String HINT_SEEN = "hushfeed_edit_mode_hint_seen";

    private static volatile WeakReference<EditModeWindow> shown = new WeakReference<>(null);

    private final GlobalLayoutHook layouts = new GlobalLayoutHook();
    private final TikTokLabels labels = new TikTokLabels();
    private final EditModePlayback playback = new EditModePlayback();
    private EditModeRows rows;
    /** Holds what's drawn at the places it has in TikTok's window. */
    private TapLayer layer;
    private SectionOutlines outlines;
    private ElementMarks marks;
    private EditModeBar bar;
    Picker picker;
    private boolean placing;
    private boolean closed;
    ElementFinder found;
    /** The sections with room for an outline. */
    Map<EditScreens.Section, Rect> placed = Collections.emptyMap();
    /** The section in the sheet, and the sheet, while one is open. */
    private EditScreens.Section editing;
    private SectionSheet sheet;
    @Nullable private AlertDialog moreSettings;
    /** Null until the rows are read. */
    @Nullable private SettingCounts counts;
    /** The rows are read, or can't be. */
    private boolean read;
    /** What the last tap asked for, if that needs rows that aren't read yet. */
    @Nullable private Runnable waiting;
    /** The longest that one page held up TikTok's main thread. */
    private long longest;
    /** How much of the window an open keyboard covers. */
    private int keyboard;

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
                EditMode.guard(() -> {
                    if (sheet != null) sheet.back();
                    else if (picker == null || !picker.back()) close();
                });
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
        // Its size stays, but it's told about the keyboard.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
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
            setShowsDialog(false);
            close();
            EditMode.couldNotOpen(getActivity(), ex);
            return null;
        }
    }

    private View build() {
        // Android 6 refuses a window that was touched any earlier.
        cover(getDialog().getWindow(), getActivity().getWindow());
        Context context = getDialog().getContext();
        picker = new Picker(this, context, labels);
        layer = new TapLayer(context, (x, y) -> {
            tapped();
            picker.tap(x, y);
        });
        bar = new EditModeBar(context, this::tapped, picker::turnOn, () -> whenRead(this::showMore), this::close);
        outlines = new SectionOutlines(context, bar, section -> {
            tapped();
            open(section, null);
        });
        layer.addView(outlines);
        marks = new ElementMarks(context);
        layer.addView(marks);
        layer.addView(picker.control);
        FrameLayout screen = new FrameLayout(context);
        screen.addView(layer);
        screen.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left == oldRight - oldLeft && bottom - top == oldBottom - oldTop) return;
            picker.closeList();
            placeSoon();
        });
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            keyboard = SystemBarInsets.openKeyboard(insets);
            EditMode.guard(this::fit);
            return SystemBarInsets.aboveKeyboard(insets);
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
        // So that the first tap doesn't wait for it.
        found.elements.name(getActivity(), layer.getContext(), labels, () -> {});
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

    /** Reads the screen again, and moves everything to where it is there now. */
    void place() {
        placing = false;
        arrange(true);
    }

    /** With {@code read} from the screen as it is now, and without it as it last was. */
    void arrange(boolean read) {
        Activity activity = getActivity();
        if (activity == null || getView() == null || closed) return;
        try {
            if (getView().isLaidOut()) {
                // A cutout can move TikTok's window and not this one, which covers it.
                int[] theirs = new int[2], ours = new int[2];
                activity.getWindow().getDecorView().getLocationOnScreen(theirs);
                getView().getLocationOnScreen(ours);
                layer.setTranslationX(theirs[0] - ours[0]);
                layer.setTranslationY(theirs[1] - ours[1]);
            }
            if (read) found = new ElementFinder(activity);
            boolean nothing = counts != null;
            for (SectionBounds.Part part : found.all()) nothing = nothing && !counts.sections.containsKey(part.section);
            Context context = layer.getContext();
            bar.showNotice(waiting != null ? L10n.t(context, "Loading settings")
                    : nothing ? L10n.t(context, "Nothing here has a Hushfeed setting yet")
                    : isHintSeen() ? null : L10n.t(context, "Tap a section, or use the finger to pick anything"));
            SectionBounds bounds = new SectionBounds(found.edges, found.rest, found.elements.drawn(), outlines,
                    activity.getResources().getDisplayMetrics().density,
                    layer.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
            placed = bounds.bar.isEmpty() ? Collections.emptyMap() : bounds.outlines;
            if (placed.containsKey(editing)) {
                // Alone on the screen now, it makes room for the line around the picked element.
                Rect open = placed.get(editing);
                int line = SettingsUi.dp(activity, ElementMarks.WIDTH_DP);
                open.inset(-line, -line);
                open.intersect(found.panes.get(editing));
            }
            outlines.place(placed, bounds.names, editing);
            outlines.placeBar(bounds.bar, found.area);
            bar.setVisibility(sheet == null ? View.VISIBLE : View.GONE);
            outlines.setVisibility(sheet == null && picker.isUp() ? View.GONE : View.VISIBLE);
            picker.place(sheet != null);
            if (sheet != null) {
                sheet.update(found, placed);
                fit();
            }
            mark();
        } catch (Throwable ex) {
            if (sheet != null) {
                Logger.printException(() -> "Could not outline the screen for edit mode", ex);
                return;
            }
            // There may be nothing to see and tap now, and the window still takes every touch.
            close();
            EditMode.couldNotOpen(activity, ex);
        }
    }

    private void fit() {
        if (sheet != null && getView() != null) sheet.fit(getView(), placed.get(editing), keyboard);
    }

    /** A page at a time, since all of them take longer than a frame and the outlines don't need them. */
    private void readRows() {
        if (getActivity() == null || closed) return;
        try {
            long start = SystemClock.uptimeMillis();
            boolean more = rows.readNext();
            longest = Math.max(longest, SystemClock.uptimeMillis() - start);
            if (more) {
                layer.post(this::readRows);
                return;
            }
            counts();
            placeSoon();
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not read the settings for edit mode", ex);
        }
        read = true;
        Runnable asked = waiting;
        waiting = null;
        if (asked != null) EditMode.guard(asked);
        layer.post(this::makeRows);
    }

    /** Runs {@code step} as soon as the rows are read, which takes a moment the first time. Only the last tap counts. */
    void whenRead(Runnable step) {
        if (read) {
            step.run();
            return;
        }
        waiting = step;
        layer.postDelayed(() -> {
            if (waiting != null) arrange(false);
        }, WAIT_MS);
    }

    /** The user has gone on to something else. */
    void forgetTap() {
        waiting = null;
    }

    /** Has the rows of the sections on the screen ready before one of them is tapped. Also a page at a time. */
    private void makeRows() {
        if (getActivity() == null || closed || sheet != null) return;
        EditMode.guard(() -> {
            for (EditScreens.Section section : found.panes.keySet()) {
                if (!counts().pages.containsKey(section)) continue;
                for (TikTokPreferenceFragment.Section page : counts().pages.get(section)) {
                    long start = SystemClock.uptimeMillis();
                    if (!rows.make(page)) continue;
                    longest = Math.max(longest, SystemClock.uptimeMillis() - start);
                    layer.post(this::makeRows);
                    return;
                }
            }
            if (longest == 0) return;
            long held = longest;
            longest = 0;
            Logger.printDebug(() -> "Reading the settings held up TikTok for " + held + " ms at a time at most");
        });
    }

    private static boolean isHintSeen() {
        return Setting.preferences.preferences.getBoolean(HINT_SEEN, false);
    }

    /** The first tap of all shows that the hint isn't needed any more. */
    private void tapped() {
        forgetTap();
        if (isHintSeen()) return;
        Setting.preferences.preferences.edit().putBoolean(HINT_SEEN, true).apply();
        placeSoon();
    }

    SettingCounts counts() {
        if (counts == null) counts = new SettingCounts(rows.all());
        return counts;
    }

    /** Whether there's nothing over the screen but what the picker put there. */
    boolean takesPicks() {
        return !closed && getView() != null && sheet == null;
    }

    boolean isTouched() {
        return layer.isInTouchMode();
    }

    /** What has no outline to tap: sections there's no room for, or nothing in sight of, and whole pages. */
    private void showMore() {
        if (moreSettings != null && moreSettings.isShowing()) return;
        Activity activity = getActivity();
        List<EditScreens.Section> sections = new ArrayList<>();
        List<CharSequence> titles = new ArrayList<>();
        for (EditScreens.Section section : found.panes.keySet()) {
            if (placed.containsKey(section) || !counts().sections.containsKey(section)) continue;
            sections.add(section);
            titles.add(EditScreens.title(activity, section));
        }
        List<TikTokPreferenceFragment.Section> pages = EditScreens.pagesOffScreen(rows.all());
        for (TikTokPreferenceFragment.Section page : pages) titles.add(SettingsPageRows.title(activity, page));
        SettingsUi.syncDarkMode(activity);
        moreSettings = new AlertDialog.Builder(activity)
                .setTitle(L10n.t(activity, "More settings"))
                .setItems(titles.toArray(new CharSequence[0]), (ignored, which) -> EditMode.guard(() -> {
                    if (which < sections.size()) open(sections.get(which), null);
                    else TikTokActivityHook.openSettingsPage(pages.get(which - sections.size()).name());
                }))
                .setNegativeButton(L10n.t(activity, "Cancel"), null)
                .show();
        SettingsUi.styleStandardAlertDialog(moreSettings);
    }

    /** All of {@code section}, or what was picked in it. */
    void open(EditScreens.Section section, @Nullable Pick pick) {
        long since = SystemClock.uptimeMillis();
        whenRead(() -> open(section, pick, since));
    }

    void open(EditScreens.Section section, @Nullable Pick pick, long since) {
        Activity activity = getActivity();
        if (activity == null || sheet != null) return;
        try {
            SettingsUi.syncDarkMode(activity);
            sheet = new SectionSheet(activity, getDialog().getContext(), section, pick, found, placed, labels, rows,
                    this::mark, this::closeSheet);
            editing = section;
            ((ViewGroup) getView()).addView(sheet);
            reach(false);
            arrange(false);
            moveFocus(sheet, sheet.title());
            EditMode.logTime("Opening the sheet for " + section, since, sheet);
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not open " + section + " in edit mode", ex);
            closeSheet();
            SettingsActionBanner.showNotice(activity, L10n.t(activity, "Settings couldn't open"));
        }
    }

    private void closeSheet() {
        View opened = picker.isUp() ? picker.control.finger : outlines.views.get(editing);
        if (sheet != null) sheet.release();
        // A lock can close edit mode while Save is still writing.
        if (getView() == null) return;
        if (sheet != null) ((ViewGroup) getView()).removeView(sheet);
        sheet = null;
        editing = null;
        reach(true);
        place();
        if (opened != null) moveFocus(opened, opened);
        layer.post(this::makeRows);
    }

    /** Keeps the keyboard and TalkBack out of the outlines while a sheet is over them. */
    private void reach(boolean outlines) {
        layer.setDescendantFocusability(outlines ? ViewGroup.FOCUS_BEFORE_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        layer.setImportantForAccessibility(outlines ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    /** To the button that turns the picker on, or off again. */
    void moveFocus() {
        View finger = picker.isUp() ? picker.control.finger : bar.finger;
        moveFocus(finger, finger);
    }

    /** Takes a keyboard and a screen reader along when what they were on is covered or gone. */
    static void moveFocus(View keyboard, View reader) {
        keyboard.requestFocus();
        reader.postDelayed(() -> EditMode.guard(() -> reader.performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)), READER_MS);
    }

    void mark() {
        if (sheet == null) marks.show(Collections.emptyList(), picker.marks());
        else marks.show(sheet.going(), sheet.picked(placed.get(editing)));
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
