/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceGroup;
import android.preference.PreferenceScreen;
import android.preference.TwoStatePreference;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BooleanSetting;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.editmode.EditMode;
import app.morphe.extension.tiktok.editmode.EditSession;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.TikTokActivityHook;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The settings rows edit mode shows, on a preference screen of their own. They're the rows of the
 * settings pages, except that a change that hides something or needs a restart waits for Save.
 */
@SuppressWarnings("deprecation")
public final class EditModeRows extends TikTokPreferenceBinding {
    /** The screen the rows change. */
    public interface Host {
        /** Comes before the change, while the screen still shows what was there. */
        void changing();

        /** {@code setting} has another value now, saved or waiting. */
        void changed(Setting<?> setting);

        /** Whether the last change to {@code setting} didn't show on the video that's playing. */
        boolean showsLater(Setting<?> setting);
    }

    public interface Written {
        /** @param all false when nothing was. On the main thread. */
        void done(boolean all);
    }

    /** Past this many rows, each heading folds its own. */
    static final int LONG_LIST = 20;

    private final Map<TikTokPreferenceFragment.Section, Map<String, Preference>> pages =
            new EnumMap<>(TikTokPreferenceFragment.Section.class);
    /** The listeners the rows came with, such as the one that sets the streak's alarm. */
    private final Map<Preference, Preference.OnPreferenceChangeListener> listeners = new HashMap<>();
    /** The rows that wear a card, which the list's adapter reads. */
    private final List<Preference> carded = new ArrayList<>();
    /** The headings the user folded open. */
    private final Set<String> opened = new HashSet<>();
    private List<SettingsPageRows.Row> wanted = Collections.emptyList();
    private SettingsListAdapter styled;
    private EditSession session;
    private Host host;
    /** A row's own listener is running, and may be saving other settings. */
    private boolean asking;
    /** One of the settings pages was opened from here and may have changed anything. */
    private boolean left;

    @Override
    protected void initialize() {
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(getActivity()));
    }

    /** Built here, since the layout Android has for this would go through TikTok's own inflater. */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        ListView list = new ListView(getActivity());
        list.setId(android.R.id.list);
        return list;
    }

    @Override
    public void onActivityCreated(Bundle state) {
        super.onActivityCreated(state);
        ListView list = (ListView) getView();
        styled = new SettingsListAdapter(list.getAdapter(), carded);
        styled.setNotes(this::noteFor);
        list.setAdapter(styled);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (!left) return;
        left = false;
        pages.clear();
        EditMode.guard(this::fill);
    }

    @Override
    public void onDestroyView() {
        if (styled != null) styled.dispose();
        styled = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        // A row's own dialog can outlast edit mode, when a lock closes it.
        session = null;
        host = null;
        super.onDestroy();
    }

    public List<SettingsPageRows.Row> all() {
        return SettingsPageRows.all(getPreferenceManager(), getActivity());
    }

    public boolean readNext() {
        return SettingsPageRows.readNext(getPreferenceManager(), getActivity());
    }

    /** Starts over for another section, whose changes go to {@code session}. */
    public void open(EditSession session, Host host) {
        this.session = session;
        this.host = host;
        pages.clear();
        listeners.clear();
        opened.clear();
        SettingsPageList.styleList(getActivity(), (ListView) getView());
    }

    /** Lets go of the rows, so what another page changes doesn't count as a change made here. */
    public void close() {
        session = null;
        host = null;
        fill();
    }

    public void save(Written then) {
        EditSession saving = session;
        write(saving, saving.unsaved(), all -> {
            if (all) {
                for (Map.Entry<Setting<?>, Object> each : saving.replaced().entrySet()) {
                    super.noteRestartPending(each.getKey(), each.getValue());
                }
            }
            then.done(all);
        });
    }

    /** Puts back every value {@code session} saved something over. */
    public void undo(EditSession session, Written then) {
        Map<Setting<?>, Object> replaced = session.replaced();
        write(session, replaced, all -> {
            then.done(all);
            if (!all) return;
            for (Map.Entry<Preference, Preference.OnPreferenceChangeListener> each : listeners.entrySet()) {
                Object value = replaced.get(settingOf(each.getKey()));
                if (value == null) continue;
                // The way a row hands it over, which is as text unless it's a switch.
                each.getValue().onPreferenceChange(each.getKey(), value instanceof Boolean ? value : value.toString());
            }
        });
    }

    private static void write(EditSession session, Map<Setting<?>, Object> values, Written then) {
        if (values.isEmpty()) {
            then.done(session.end());
            return;
        }
        settingImportInProgress = true;
        boolean accepted = Utils.runOnBackgroundThread(() -> {
            boolean saved = false;
            try {
                Setting.saveAll(values, true);
                saved = session.end();
            } catch (IOException | RuntimeException ex) {
                Logger.printException(() -> "Could not save the changes from edit mode", ex);
            } finally {
                boolean all = saved;
                Utils.runOnMainThread(() -> written(values, all, then));
            }
        });
        if (!accepted) written(values, false, then);
    }

    private static void written(Map<Setting<?>, Object> values, boolean all, Written then) {
        settingImportInProgress = false;
        if (all) for (Setting<?> setting : values.keySet()) EditMode.guard(() -> refreshScreen(setting));
        then.done(all);
    }

    /** Shows {@code rows}, each with the switches it depends on. */
    public void show(List<SettingsPageRows.Row> rows) {
        wanted = rows;
        fill();
    }

    /** Has the notes under the rows read again. */
    public void refreshNotes() {
        if (styled != null) styled.notifyDataSetChanged();
    }

    private void fill() {
        PreferenceScreen screen = getPreferenceScreen();
        for (Preference row : SettingsPageIndex.allRows(screen)) {
            // A row can't move to another group while it's still in this one.
            if (row instanceof PreferenceGroup) ((PreferenceGroup) row).removeAll();
        }
        screen.removeAll();
        carded.clear();
        if (session == null) return;

        Set<SettingsPageRows.Row> shown = new HashSet<>();
        for (SettingsPageRows.Row row : wanted) addWithParents(row, shown);
        Map<String, List<Preference>> groups = new LinkedHashMap<>();
        Map<String, SettingsPageRows.Row> firsts = new HashMap<>();
        int count = 0;
        for (SettingsPageRows.Row row : all()) {
            Preference preference = shown.contains(row) ? page(row.page).get(row.key) : null;
            if (preference == null) continue;
            String heading = row.page + row.heading;
            if (!groups.containsKey(heading)) {
                groups.put(heading, new ArrayList<>());
                firsts.put(heading, row);
            }
            // The boxes of a checklist share its row.
            if (groups.get(heading).contains(preference)) continue;
            groups.get(heading).add(preference);
            count++;
        }
        int order = 0;
        for (Map.Entry<String, List<Preference>> group : groups.entrySet()) {
            PreferenceGroup into = screen;
            SettingsPageRows.Row first = firsts.get(group.getKey());
            Preference heading = count > LONG_LIST ? folded(group.getKey(), first)
                    : new SectionHeadingPreference(screen.getContext(), titleOf(first));
            heading.setOrder(order++);
            screen.addPreference(heading);
            if (heading instanceof PreferenceGroup) into = (PreferenceGroup) heading;
            else carded.addAll(group.getValue());
            for (Preference row : group.getValue()) {
                row.setOrder(order++);
                into.addPreference(row);
            }
        }
        updateUIToSettingValues();
        for (Preference row : SettingsPageIndex.allRows(screen)) {
            Setting<?> setting = settingOf(row);
            if (setting != null && session.waits(setting)) showUnsaved(row, session.valueOf(setting));
        }
    }

    /** The heading {@code row} stands under, or its page above the first one. */
    private static String titleOf(SettingsPageRows.Row row) {
        return row.heading.isEmpty() ? row.page.title : row.heading;
    }

    private SettingsMenuPreference folded(String key, SettingsPageRows.Row first) {
        SettingsMenuPreference group = new SettingsMenuPreference(getPreferenceScreen().getContext(),
                titleOf(first), first.heading.isEmpty() ? null : first.page.title, first.page.icon, null);
        group.setCompact(true);
        group.setExpandable(true);
        group.setExpanded(opened.contains(key));
        group.setOnPreferenceClickListener(tapped -> {
            group.setExpanded(!group.isExpanded());
            if (group.isExpanded()) opened.add(key);
            else opened.remove(key);
            return true;
        });
        return group;
    }

    private void addWithParents(SettingsPageRows.Row row, Set<SettingsPageRows.Row> shown) {
        if (!shown.add(row) || row.setting() == null) return;
        for (Setting<?> parent : row.setting().getParentSettings()) {
            for (SettingsPageRows.Row each : all()) if (each.setting() == parent) addWithParents(each, shown);
        }
    }

    /** The rows of a settings page by key, taken off it so they can go on this screen. */
    private Map<String, Preference> page(TikTokPreferenceFragment.Section page) {
        Map<String, Preference> rows = pages.get(page);
        if (rows != null) return rows;
        rows = new HashMap<>();
        pages.put(page, rows);
        Context context = new RowContext(getActivity());
        PreferenceCategory category = SettingsPageIndex.createCategory(
                context, getPreferenceManager().createPreferenceScreen(context), page);
        if (category != null) take(category, page, rows);
        return rows;
    }

    private void take(PreferenceGroup group, TikTokPreferenceFragment.Section page, Map<String, Preference> rows) {
        while (group.getPreferenceCount() > 0) {
            Preference row = group.getPreference(0);
            group.removePreference(row);
            if (row instanceof PreferenceGroup) take((PreferenceGroup) row, page, rows);
            else if (row.getKey() != null) rows.put(row.getKey(), canHost(row) ? hosted(row) : link(row, page));
        }
    }

    /** Whether {@code row} hands its new value over before it saves, so the value can be held back. */
    private static boolean canHost(Preference row) {
        if (row instanceof SwitchListPreference) return true;
        Setting<?> setting = settingOf(row);
        return setting != null && (setting.defaultValue instanceof Boolean || setting.defaultValue instanceof Integer
                || setting.defaultValue instanceof String)
                && (row instanceof TogglePreference || row instanceof ChoicePreference
                || row instanceof InputTextPreference || row instanceof NumberInputPreference
                || row instanceof TabSelectionPreference);
    }

    private Preference hosted(Preference row) {
        if (row instanceof SwitchListPreference) {
            ((SwitchListPreference) row).setBoxes(boxes);
            return row;
        }
        Preference.OnPreferenceChangeListener own = row.getOnPreferenceChangeListener();
        if (own != null) listeners.put(row, own);
        row.setOnPreferenceChangeListener((changed, value) -> isTaken(() -> onRowChanged(row, value)));
        return row;
    }

    /** Leads to the row's own page. A picker or a list of its own needs more than this screen has. */
    private Preference link(Preference row, TikTokPreferenceFragment.Section page) {
        Preference link = new Preference(row.getContext());
        link.setPersistent(false);
        link.setTitle(row.getTitle());
        link.setSummary(row.getSummary());
        String key = row.getKey();
        link.setOnPreferenceClickListener(tapped -> {
            EditMode.guard(() -> openPage(page, key));
            return true;
        });
        return link;
    }

    /** Opens the settings at a row of {@code page}. The rows here are read again after it. */
    public void openPage(TikTokPreferenceFragment.Section page, String key) {
        TikTokActivityHook.openSettingsRow(page.name(), key);
        left = true;
    }

    private final SwitchListPreference.Boxes boxes = new SwitchListPreference.Boxes() {
        @Override
        public boolean isOn(BooleanSetting setting) {
            return session == null ? setting.savedValue() : (Boolean) session.valueOf(setting);
        }

        @Override
        public boolean change(Map<Setting<?>, Object> changes) {
            return isTaken(() -> onBoxesChanged(changes));
        }
    };

    private interface Change {
        boolean make();
    }

    /** A change that breaks off isn't taken, and TikTok goes on under it. */
    private static boolean isTaken(Change change) {
        try {
            return change.make();
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not change a setting in edit mode", ex);
            return false;
        }
    }

    private boolean onBoxesChanged(Map<Setting<?>, Object> changes) {
        if (session == null) return false;
        host.changing();
        boolean saved = true;
        for (Map.Entry<Setting<?>, Object> change : changes.entrySet()) {
            BooleanSetting setting = (BooleanSetting) change.getKey();
            boolean on = (Boolean) change.getValue();
            if (!session.hold(setting, on, on && hides(setting))) {
                if (!setting.save(on)) saved = false;
                refreshScreen(setting);
            }
            host.changed(setting);
        }
        updateUIAvailability();
        return saved;
    }

    private boolean onRowChanged(Preference row, Object given) {
        if (session == null) return false;
        host.changing();
        if (listeners.containsKey(row) && !ask(row, given)) return false;
        Setting<?> setting = settingOf(row);
        Object value = setting.savedFormOf(setting.defaultValue instanceof Integer
                ? Integer.valueOf(given.toString()) : given);
        boolean hides = row instanceof ChoicePreference ? "hidden".equals(value)
                : Boolean.TRUE.equals(value) && hides(setting);
        boolean unsaved = session.hold(setting, value, hides);
        row.setPersistent(!unsaved);
        if (unsaved) {
            updateUIAvailability();
            host.changed(setting);
        }
        return true;
    }

    /** Asks a row's own listener, which can save settings besides the row's. */
    private boolean ask(Preference row, Object given) {
        Map<Setting<?>, Object> before = new LinkedHashMap<>();
        for (SettingsPageRows.Row each : all()) {
            Setting<?> setting = each.setting();
            if (setting != null) before.put(setting, setting.savedValue());
        }
        asking = true;
        boolean accepted;
        try {
            accepted = listeners.get(row).onPreferenceChange(row, given);
        } finally {
            asking = false;
        }
        for (Map.Entry<Setting<?>, Object> each : before.entrySet()) {
            if (each.getKey().savedValue().equals(each.getValue())) continue;
            session.remember(each.getKey(), each.getValue());
            host.changed(each.getKey());
        }
        // It may also have turned off a switch that was still waiting.
        for (Map<String, Preference> page : pages.values()) for (Preference other : page.values()) {
            Setting<?> setting = settingOf(other);
            if (other == row || !(other instanceof TwoStatePreference) || setting == null || !session.waits(setting)) continue;
            boolean on = ((TwoStatePreference) other).isChecked();
            if (session.valueOf(setting).equals(on)) continue;
            session.hold(setting, on, on && hides(setting));
            host.changed(setting);
        }
        return accepted;
    }

    @Override
    protected void syncSettingWithPreference(@NonNull Preference pref, @NonNull Setting setting,
            boolean applySettingToPreference) {
        // A page opened from here saves what's changed on it for good.
        boolean saving = !applySettingToPreference && session != null && !left;
        // Only a row that skipped its change listener gets here with nothing remembered.
        if (saving && !asking) session.remember(setting, setting.savedValue());
        super.syncSettingWithPreference(pref, setting, applySettingToPreference);
        if (saving) host.changed(setting);
    }

    /** Edit mode restarts TikTok itself, on Save. */
    @Override
    protected boolean noteRestartPending(Setting<?> setting, Object valueBefore) {
        return false;
    }

    /** A switch that waits for Save already opens the rows under it. */
    @Override
    protected boolean canChange(Setting<?> setting) {
        if (setting.isAvailable()) return true;
        if (session == null) return false;
        for (Setting<?> parent : setting.getParentSettings()) if (session.waits(parent)) return true;
        return false;
    }

    private boolean hides(Setting<?> setting) {
        for (SettingsPageRows.Row row : all()) if (row.hides && row.setting() == setting) return true;
        return false;
    }

    /** Shows {@code value} on {@code row} without saving it. */
    private static void showUnsaved(Preference row, Object value) {
        row.setPersistent(false);
        String text = String.valueOf(value);
        if (row instanceof TwoStatePreference) ((TwoStatePreference) row).setChecked((Boolean) value);
        else if (row instanceof ChoicePreference) ((ChoicePreference) row).setValue(text);
        else if (row instanceof InputTextPreference) ((InputTextPreference) row).setText(text);
        else if (row instanceof NumberInputPreference) ((NumberInputPreference) row).setValue(text);
        else if (row instanceof TabSelectionPreference) ((TabSelectionPreference) row).setValue(text);
    }

    @Nullable
    private CharSequence noteFor(Preference row) {
        if (session == null) return null;
        if (!(row instanceof SwitchListPreference)) {
            Setting<?> setting = settingOf(row);
            return setting == null ? null : noteFor(setting);
        }
        for (SwitchListPreference.Item box : ((SwitchListPreference) row).items()) {
            String note = noteFor(box.setting);
            if (note != null) return note;
        }
        return null;
    }

    @Nullable
    private String noteFor(Setting<?> setting) {
        if (session.waits(setting)) {
            boolean restarts = setting.rebootApp;
            for (Setting<?> parent : setting.getParentSettings()) {
                restarts = restarts || parent.rebootApp && session.waits(parent);
            }
            if (restarts) return L10n.t(getActivity(), "Shows after a restart");
            if (session.hides(setting)) return L10n.t(getActivity(), "Hidden when you save");
        }
        return host.showsLater(setting) ? L10n.t(getActivity(), "Shows on the next video") : null;
    }

    @Nullable
    private static Setting<?> settingOf(Preference row) {
        return row.getKey() == null ? null : Setting.getSettingFromPath(row.getKey());
    }

    /** The settings pages' own look, without the theme and the inflater a TikTok screen brings. */
    private static final class RowContext extends ContextThemeWrapper {
        private LayoutInflater inflater;

        RowContext(Activity activity) {
            super(activity, activity.getApplicationInfo().theme);
        }

        @Override
        public Object getSystemService(String name) {
            if (!LAYOUT_INFLATER_SERVICE.equals(name)) return super.getSystemService(name);
            if (inflater == null) inflater = LayoutInflater.from(getApplicationContext()).cloneInContext(this);
            return inflater;
        }
    }
}
