/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.content.Context;
import android.os.Build;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.privacy.AppLock;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsActionBanner;
import app.morphe.extension.tiktok.wellbeing.SessionLockOverlay;

import java.lang.ref.WeakReference;

/** Tells what became of unsaved changes, as soon as a TikTok screen is in front with no lock over it. */
final class UnsavedNotice {
    enum Outcome {
        /** Edit mode closed by itself and put the old values back. */
        DROPPED,
        /** TikTok ended during an edit, and its next start put them back. */
        RECOVERED,
        /** They couldn't be put back. */
        KEPT
    }

    @Nullable private static Outcome owed;
    private static WeakReference<Activity> front = new WeakReference<>(null);

    private UnsavedNotice() {
    }

    static void owe(Outcome outcome) {
        owed = outcome;
        show();
    }

    static void onResumed(Activity activity) {
        front = new WeakReference<>(activity);
        if (owed == null) return;
        // By then it has drawn something, and a lock that goes up as it comes back is up.
        activity.getWindow().getDecorView().post(() -> EditMode.guard(UnsavedNotice::show));
    }

    static void onPaused(Activity activity) {
        if (front.get() == activity) front = new WeakReference<>(null);
    }

    static void show() {
        Activity activity = front.get();
        if (owed == null || activity == null || SessionLockOverlay.isShowing() || AppLock.isLocked()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode()) return;
        String text = text(activity, owed);
        owed = null;
        if (SettingsActionBanner.isOpen(activity)) SettingsActionBanner.showNotice(activity, text);
        else Utils.showToastLong(text);
    }

    private static String text(Context context, Outcome outcome) {
        switch (outcome) {
            case DROPPED:
                return L10n.t(context, "Edit mode closed. Your changes weren't saved.");
            case RECOVERED:
                return L10n.t(context, "TikTok closed in edit mode. Unsaved changes were undone.");
            default:
                return L10n.t(context, "Couldn't undo your changes. Check Hushfeed settings.");
        }
    }

    static void resetForTests() {
        owed = null;
        front = new WeakReference<>(null);
    }
}
