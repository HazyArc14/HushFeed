/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.settings.HushfeedPause;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.SettingsStatus;

import java.lang.ref.WeakReference;

/**
 * Edit mode: changing Hushfeed's settings on the TikTok screen they belong to. It opens over the
 * screen in front, from a two-finger hold on it.
 */
public final class EditMode {
    private static WeakReference<Application> followed = new WeakReference<>(null);
    private static WeakReference<Activity> front = new WeakReference<>(null);

    private EditMode() {
    }

    /** Whether the patch is in, its switch is on and Hushfeed isn't paused. */
    static boolean enabled() {
        return SettingsStatus.editModeEnabled && Settings.EDIT_MODE.get() && !HushfeedPause.isPaused();
    }

    /** Called on each start of the main activity, with the extension's context set. */
    public static void onMainActivityCreate(Activity activity) {
        try {
            Application application = activity == null ? null : activity.getApplication();
            if (application == null || followed.get() == application) return;
            followed = new WeakReference<>(application);
            application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityResumed(Activity resumed) { front = new WeakReference<>(resumed); }
                @Override public void onActivityPaused(Activity paused) {
                    if (front.get() == paused) front = new WeakReference<>(null);
                }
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
}
