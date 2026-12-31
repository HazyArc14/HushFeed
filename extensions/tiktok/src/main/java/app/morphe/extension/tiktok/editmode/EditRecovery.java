/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.settings.FeedPresets;
import app.morphe.extension.tiktok.settings.Settings;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Undoes what edit mode saved at once when TikTok ends before Save or Discard. The values from
 * before wait in Hushfeed's preferences, and the next start puts them back.
 */
final class EditRecovery {
    static final String KEY = "hushfeed_edit_mode_before";

    private EditRecovery() {
    }

    /** Committed, since TikTok can end right after the change this comes before. */
    @SuppressLint("ApplySharedPref")
    static void note(Map<Setting<?>, Object> before) {
        try {
            JSONObject values = new JSONObject();
            for (Map.Entry<Setting<?>, Object> each : before.entrySet()) values.put(each.getKey().key, each.getValue());
            if (Setting.preferences.preferences.edit().putString(KEY, values.toString()).commit()) return;
            Logger.printException(() -> "Could not note the settings edit mode changes");
        } catch (JSONException | RuntimeException ex) {
            Logger.printException(() -> "Could not note the settings edit mode changes", ex);
        }
    }

    /** @return false when the next start would still put the values back */
    @SuppressLint("ApplySharedPref")
    static boolean forget() {
        SharedPreferences preferences = Setting.preferences.preferences;
        return !preferences.contains(KEY) || preferences.edit().remove(KEY).commit();
    }

    /** Only while no section can be open, or it would undo what's being tried out there. */
    static void restore() {
        try {
            String noted = Setting.preferences.preferences.getString(KEY, null);
            if (noted == null) return;
            boolean forgotten = forget();
            Map<Setting<?>, Object> changed = new HashMap<>();
            for (Map.Entry<Setting<?>, Object> each : read(noted).entrySet()) {
                if (!each.getKey().savedValue().equals(each.getValue())) changed.put(each.getKey(), each.getValue());
            }
            if (changed.isEmpty()) return;
            // It would undo the user's later changes on every start.
            if (!forgotten) throw new IOException("The note is still there");
            Setting.saveAll(changed, true);
            UnsavedNotice.owe(UnsavedNotice.Outcome.RECOVERED);
        } catch (IOException | JSONException | RuntimeException ex) {
            Logger.printException(() -> "Could not put back what edit mode changed", ex);
            UnsavedNotice.owe(UnsavedNotice.Outcome.KEPT);
        }
    }

    /**
     * Puts the values from before in {@code copy}, if it was made of the settings with the changes that
     * aren't saved yet. Those stay an edit of the settings in use, and of no others.
     */
    @SuppressLint("ApplySharedPref")
    static void leaveOutOf(SharedPreferences copy) {
        String noted = Setting.preferences.preferences.getString(KEY, null);
        if (noted == null || !noted.equals(copy.getString(KEY, null))) return;
        try {
            SharedPreferences.Editor editor = copy.edit().remove(KEY);
            for (Map.Entry<Setting<?>, Object> each : read(noted).entrySet()) {
                Setting.put(editor, each.getKey(), each.getValue());
            }
            // With the note still in it, the start that loads it puts them back.
            if (!editor.commit()) Logger.printException(() -> "Could not take edit mode's changes out of a copy");
        } catch (JSONException | RuntimeException ex) {
            Logger.printException(() -> "Could not take edit mode's changes out of a copy", ex);
        }
    }

    private static Map<Setting<?>, Object> read(String noted) throws JSONException {
        Settings.EDIT_MODE.get(); // Loads every setting.
        JSONObject values = new JSONObject(noted);
        Map<Setting<?>, Object> before = new HashMap<>();
        for (Iterator<String> keys = values.keys(); keys.hasNext(); ) {
            String key = keys.next();
            Setting<?> setting = Setting.getSettingFromPath(key);
            Object value = setting == null ? null : FeedPresets.typed(setting, values.opt(key));
            if (value != null) before.put(setting, value);
        }
        return before;
    }
}
