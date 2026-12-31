/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import app.morphe.extension.shared.settings.Setting;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** What was changed since a section was opened: the values from before, and the ones that wait for Save. */
public final class EditSession {
    private final Map<Setting<?>, Object> before = new LinkedHashMap<>();
    private final Map<Setting<?>, Object> held = new LinkedHashMap<>();
    /** The held ones that take something off the screen. */
    private final Set<Setting<?>> hiding = new HashSet<>();

    /** Has to come before the setting's first change, or closing without saving can't undo it. */
    public void remember(Setting<?> setting, Object value) {
        if (before.containsKey(setting)) return;
        before.put(setting, value);
        EditRecovery.note(before);
    }

    /** Call it when every change is saved or undone. False when the next start would still undo them. */
    public boolean end() {
        return EditRecovery.forget();
    }

    /**
     * Takes the new value of a row, where {@code hides} means it takes something off the screen.
     * True when the row has to leave it unsaved: it waits for Save, or it's the saved value again.
     */
    public boolean hold(Setting<?> setting, Object value, boolean hides) {
        held.remove(setting);
        hiding.remove(setting);
        if (value.equals(setting.savedValue())) return true;
        remember(setting, setting.savedValue());
        // One that isn't available is only open because the switch it depends on waits too.
        if (!setting.rebootApp && !hides && setting.isAvailable()) return false;
        held.put(setting, value);
        if (hides) hiding.add(setting);
        return true;
    }

    /** What Save has to write. */
    public Map<Setting<?>, Object> unsaved() {
        return new LinkedHashMap<>(held);
    }

    /** The values that saved changes replaced, which closing without saving puts back. */
    public Map<Setting<?>, Object> replaced() {
        Map<Setting<?>, Object> replaced = new LinkedHashMap<>();
        for (Map.Entry<Setting<?>, Object> each : before.entrySet()) {
            if (!each.getKey().savedValue().equals(each.getValue())) replaced.put(each.getKey(), each.getValue());
        }
        return replaced;
    }

    public boolean waits(Setting<?> setting) {
        return held.containsKey(setting);
    }

    /** Whether {@code setting} is on its way to hide something, and Save does it. */
    public boolean hides(Setting<?> setting) {
        return hiding.contains(setting);
    }

    /** The value the user picked, saved or not. */
    public Object valueOf(Setting<?> setting) {
        return held.containsKey(setting) ? held.get(setting) : setting.savedValue();
    }

    /** Whether there was a change, even if everything is as it was again. */
    public boolean isTouched() {
        return !before.isEmpty();
    }

    public boolean isChanged() {
        for (Setting<?> setting : before.keySet()) if (isChanged(setting)) return true;
        return false;
    }

    /** Whether {@code setting} is at another value than it was. */
    public boolean isChanged(Setting<?> setting) {
        return before.containsKey(setting) && !valueOf(setting).equals(before.get(setting));
    }

    /** Whether a change that's still there needs TikTok to start again. */
    public boolean needsRestart() {
        for (Setting<?> setting : before.keySet()) if (setting.rebootApp && isChanged(setting)) return true;
        return false;
    }

    /** Has a changed {@code setting} stop waiting, and answers the value it goes back to. */
    public Object undo(Setting<?> setting) {
        held.remove(setting);
        hiding.remove(setting);
        return before.get(setting);
    }
}
