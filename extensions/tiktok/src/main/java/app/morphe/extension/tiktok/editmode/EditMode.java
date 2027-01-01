/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.AccountProfiles;
import app.morphe.extension.shared.settings.BaseSettings;
import app.morphe.extension.shared.settings.HushfeedPause;
import app.morphe.extension.tiktok.cleardisplay.RememberClearDisplayPatch;
import app.morphe.extension.tiktok.privacy.AppLock;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.SettingsStatus;
import app.morphe.extension.tiktok.settings.TikTokActivityHook;
import app.morphe.extension.tiktok.wellbeing.SessionLockOverlay;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Edit mode: changing Hushfeed's settings on the TikTok screen they belong to. Two fingers held
 * on the screen open it ({@link EditModeGesture}), and so does its row in the settings.
 */
public final class EditMode {
    /** Room for Android to rebuild the screen behind the settings. */
    private static final long BEHIND_SETTINGS_MS = 5_000L;

    private static WeakReference<Application> followed = new WeakReference<>(null);
    /** The next TikTok screen in front before this opens in edit mode. Uptime clock. */
    private static long openBefore;
    /** What waits for a lock over TikTok's screen to go. */
    private static final List<Runnable> owed = new ArrayList<>();

    private EditMode() {
    }

    static boolean enabled() {
        return SettingsStatus.editModeEnabled && Settings.EDIT_MODE.get() && !HushfeedPause.isPaused();
    }

    /** While this holds, auto-advance, automatic Clear display and the idle wait stand still. */
    public static boolean isOpen() {
        return EditModeWindow.shown() != null;
    }

    /** Called on each start of the main activity, with the extension's context set. */
    public static void onMainActivityCreate(Activity activity) {
        try {
            Application application = activity == null ? null : activity.getApplication();
            if (application == null || followed.get() == application) return;
            followed = new WeakReference<>(application);
            EditRecovery.restore();
            application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityResumed(Activity resumed) { resumed(resumed); }
                @Override public void onActivityPaused(Activity paused) { UnsavedNotice.onPaused(paused); }
                @Override public void onActivityCreated(Activity created, Bundle state) { }
                @Override public void onActivityStarted(Activity started) { }
                @Override public void onActivityStopped(Activity stopped) { }
                @Override public void onActivitySaveInstanceState(Activity saved, Bundle state) { }
                @Override public void onActivityDestroyed(Activity destroyed) { }
            });
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not follow TikTok's screens for edit mode", ex);
        }
    }

    static void resumed(Activity activity) {
        try {
            if (activity.getClass().getName().startsWith("app.morphe.extension.")) return;
            UnsavedNotice.onResumed(activity);
            // Hushfeed's settings run in one of TikTok's own activities, and aren't a screen to edit.
            if (TikTokActivityHook.isSettingsScreen(activity)) return;
            EditModeWindow window = EditModeWindow.shown();
            // Another TikTok screen came up over the one being edited, from a link say.
            if (window != null && window.getActivity() != activity) close();
            if (!enabled()) return;
            EditModeGesture.sync(activity);
            if (SystemClock.uptimeMillis() >= openBefore) return;
            openBefore = 0;
            activity.getWindow().getDecorView().post(() -> open(activity));
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not watch a screen for edit mode", ex);
        }
    }

    /** Closes the settings and opens edit mode on the TikTok screen behind them. */
    public static void openBehind(Activity settings) {
        openBefore = SystemClock.uptimeMillis() + BEHIND_SETTINGS_MS;
        settings.finish();
    }

    static boolean open(Activity activity) {
        return open(activity, SystemClock.uptimeMillis());
    }

    /**
     * Opens edit mode over {@code activity}, unless something has to stay in front of it. The user
     * has been waiting for it {@code since} then, on the uptime clock.
     */
    static boolean open(Activity activity, long since) {
        try {
            if (!enabled() || isOpen() || activity.isFinishing() || activity.isDestroyed()) return false;
            View decor = activity.getWindow().getDecorView();
            if (SessionLockOverlay.isShowing() || AppLock.coverIn((ViewGroup) decor) != null) return false;
            // Controls that Clear display hid can't be outlined.
            if (RememberClearDisplayPatch.isClearDisplayNow()) RememberClearDisplayPatch.leaveForHold();
            if (!EditModeWindow.show(activity)) return false;
            logTime("Opening edit mode", since, EditModeWindow.shown().getView());
            return true;
        } catch (Throwable ex) {
            couldNotOpen(activity, ex);
            return false;
        }
    }

    /** The user asked for it, so they hear that it won't come. The log names classes, and nothing they see or type. */
    static void couldNotOpen(Activity activity, Throwable ex) {
        Logger.printException(() -> "Could not open edit mode on " + activity.getClass().getName()
                + ", with the pages " + Pages.names(activity), ex);
        Utils.showToastLong(L10n.t(activity, "Edit mode couldn't open here. Use Hushfeed settings."));
    }

    /** Closes edit mode without saving, for a lock or a screen that takes over. */
    public static void close() {
        try {
            EditModeWindow window = EditModeWindow.shown();
            if (window != null) window.close(false);
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not close edit mode", ex);
        }
    }

    /** An account got its own settings, and they started as a copy of the ones in use. */
    public static void onAccountSettingsCopied(Context context, String uid) {
        for (String copy : new String[] {AccountProfiles.GLOBAL_COPY_NAME, AccountProfiles.COPY_PREFIX + uid}) {
            guard(() -> EditRecovery.leaveOutOf(context.getSharedPreferences(copy, Context.MODE_PRIVATE)));
        }
    }

    /** Runs {@code step} now, or as soon as neither the app lock nor the daily panel covers TikTok. */
    static void whenUncovered(Runnable step) {
        owed.add(step);
        uncovered();
    }

    /** Called as either of them goes. */
    public static void uncovered() {
        guard(UnsavedNotice::show);
        if (owed.isEmpty() || SessionLockOverlay.isShowing() || AppLock.isLocked()) return;
        List<Runnable> steps = new ArrayList<>(owed);
        owed.clear();
        for (Runnable step : steps) guard(step);
    }

    /** Writes how long {@code what} took to the debug log, as soon as {@code view} is drawn with it. */
    static void logTime(String what, long since, @Nullable View view) {
        if (view == null || !BaseSettings.DEBUG.get()) return;
        afterFrame(view, () -> {
            long took = SystemClock.uptimeMillis() - since;
            Logger.printDebug(() -> what + " took " + took + " ms");
        });
    }

    /** Runs {@code step} right after the next frame {@code view} can be in. */
    static void afterFrame(View view, Runnable step) {
        view.postOnAnimation(() -> view.post(() -> guard(step)));
    }

    /** Every tap and delayed step runs on TikTok's main thread, where nothing may escape. */
    public static void guard(Runnable step) {
        try {
            step.run();
        } catch (Throwable ex) {
            Logger.printException(() -> "Edit mode failed", ex);
        }
    }

    static void resetForTests() {
        openBefore = 0;
        close();
        owed.clear();
        EditModePlayback.resetForTests();
        UnsavedNotice.resetForTests();
    }
}
