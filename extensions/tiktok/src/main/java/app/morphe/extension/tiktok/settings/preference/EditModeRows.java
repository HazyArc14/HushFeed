/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceGroup;
import android.preference.PreferenceScreen;
import android.preference.TwoStatePreference;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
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
import app.morphe.extension.tiktok.settings.SearchMatch;
import app.morphe.extension.tiktok.settings.SearchText;
import app.morphe.extension.tiktok.settings.TikTokActivityHook;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

        /** When the last change to {@code setting} will show, or null if it does or nothing can say. */
        @Nullable
        String showsLater(Setting<?> setting);

        /** What of the screen {@code setting} hides, by the name it has there, or null when that has none. */
        @Nullable
        String hiddenBy(Setting<?> setting);

        /** What the settings are about, as the screen has it now, or null when there's no picture of it. */
        @Nullable
        View picture(Context context);
    }

    public interface Written {
        /** @param all false when nothing was. On the main thread. */
        void done(boolean all);
    }

    /** Past this many rows, each heading folds its own, and the section gets a search. */
    static final int LONG_LIST = 20;
    /** When a screen reader is done with what it was on. */
    private static final int READER_MS = 500;
    /** One tap can change several settings, a moment apart. */
    private static final int TOGETHER_MS = 100;

    private final Map<TikTokPreferenceFragment.Section, Map<String, Preference>> pages =
            new EnumMap<>(TikTokPreferenceFragment.Section.class);
    /** The listeners the rows came with, such as the one that sets the streak's alarm. */
    private final Map<Preference, Preference.OnPreferenceChangeListener> listeners = new HashMap<>();
    /** The rows that wear a card, which the list's adapter reads. */
    private final List<Preference> carded = new ArrayList<>();
    /** The headings the user folded open. */
    private final Set<String> opened = new HashSet<>();
    /** The rows that need their own page, by the link to them here. */
    private final Map<Preference, Preference> linked = new HashMap<>();
    private List<SettingsPageRows.Row> wanted = Collections.emptyList();
    /** What the wanted rows are searched for, or null while all of them are listed. */
    @Nullable private String query;
    /** What the search reads, with the row it leads to. Null until the first letter. */
    @Nullable private Map<SettingsPageIndex.SearchResult, SettingsPageRows.Row> index;
    /** What the search found that only a row's own dialog shows, by row. */
    private final Map<Preference, List<CharSequence>> inside = new HashMap<>();
    /** What puts a changed row back, by that row. */
    private final Map<Preference, UndoPreference> undos = new HashMap<>();
    private SettingsListAdapter styled;
    private EditSession session;
    private Host host;
    /** What was changed and a screen reader hasn't heard about yet. */
    private final Set<Setting<?>> untold = new LinkedHashSet<>();
    private final Runnable tell = () -> EditMode.guard(this::tell);
    /** A row's own listener is running, and may be saving other settings. */
    private boolean asking;
    /** One of the settings pages was opened from here and may have changed anything. */
    private boolean left;
    /** The theme the rows were made for. */
    private boolean dark;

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
        // Whatever was in front may have changed anything.
        if (left || session == null) forget();
        if (!left) return;
        left = false;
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

    /** Makes the rows of {@code page} before a sheet needs them. False when they're made already. */
    public boolean make(TikTokPreferenceFragment.Section page) {
        syncTheme();
        if (pages.containsKey(page)) return false;
        page(page);
        return true;
    }

    /** TikTok's theme can change under edit mode, and rows keep the colors they were made with. */
    private void syncTheme() {
        SettingsUi.syncDarkMode(getActivity());
        if (dark != SettingsUi.isDarkMode()) forget();
        dark = SettingsUi.isDarkMode();
    }

    /** Starts over for another section, whose changes go to {@code session}. */
    public void open(EditSession session, Host host) {
        syncTheme();
        this.session = session;
        this.host = host;
        untold.clear();
        opened.clear();
        SettingsPageList.styleList(getActivity(), (ListView) getView());
    }

    /** What a row says and offers can depend on other settings, and is read when it's made. */
    private void forget() {
        pages.clear();
        linked.clear();
        index = null;
        // An open sheet still asks them when it undoes what it changed.
        if (session == null) listeners.clear();
    }

    /** Lets go of the rows, so what another page changes doesn't count as a change made here. */
    public void close() {
        boolean changed = session != null && session.isTouched();
        session = null;
        host = null;
        fill();
        if (changed) forget();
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
        Map<Preference, Preference.OnPreferenceChangeListener> own = new HashMap<>(listeners);
        write(session, replaced, all -> {
            then.done(all);
            if (!all) return;
            for (Map.Entry<Preference, Preference.OnPreferenceChangeListener> each : own.entrySet()) {
                Object value = replaced.get(settingOf(each.getKey()));
                if (value != null) each.getValue().onPreferenceChange(each.getKey(), handedOver(value));
            }
        });
    }

    /** {@code value} the way a row gives it to its listener, which is as text unless it's a switch. */
    private static Object handedOver(Object value) {
        return value instanceof Boolean ? value : value.toString();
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
        list(rows, null);
    }

    /** Shows what the settings search finds among {@code rows}, best first, and answers how many rows that is. */
    public int search(List<SettingsPageRows.Row> rows, String query) {
        return list(rows, query);
    }

    private int list(List<SettingsPageRows.Row> rows, @Nullable String query) {
        if (rows != wanted) index = null;
        wanted = rows;
        this.query = query;
        return fill();
    }

    /** Whether {@code rows} take up so many rows here that they're folded. */
    public static boolean isLong(List<SettingsPageRows.Row> rows) {
        Set<String> keys = new HashSet<>();
        for (SettingsPageRows.Row row : rows) keys.add(row.page + row.key);
        return keys.size() > LONG_LIST;
    }

    /** Has the notes under the rows read again. */
    public void refreshNotes() {
        if (styled != null) styled.notifyDataSetChanged();
        tellSoon();
    }

    private void tellSoon() {
        ListView list = (ListView) getView();
        if (list == null) return;
        list.removeCallbacks(tell);
        list.postDelayed(tell, TOGETHER_MS);
    }

    /** Has a screen reader say when the last change shows, since the note about it is only there to see. */
    private void tell() {
        ListView list = (ListView) getView();
        if (session == null || list == null) return;
        Map<String, List<String>> names = new LinkedHashMap<>();
        for (SettingsPageRows.Row row : all()) {
            Setting<?> setting = row.setting();
            String note = setting != null && untold.contains(setting) ? noteFor(setting) : null;
            if (note == null) continue;
            untold.remove(setting);
            String hidden = session.hides(setting) && !restarts(setting) ? host.hiddenBy(setting) : null;
            if (!names.containsKey(note)) names.put(note, new ArrayList<>());
            names.get(note).add(hidden != null ? hidden : row.name(getActivity()));
        }
        List<String> notes = new ArrayList<>();
        for (Map.Entry<String, List<String>> each : names.entrySet()) {
            String its = TextUtils.join(", ", each.getValue());
            notes.add(L10n.f(getActivity(), "%1$s. %2$s", its, each.getKey()));
        }
        if (!notes.isEmpty()) list.announceForAccessibility(TextUtils.join(". ", notes));
    }

    private int fill() {
        PreferenceScreen screen = getPreferenceScreen();
        for (Preference row : SettingsPageIndex.allRows(screen)) {
            // A row can't move to another group while it's still in this one.
            if (row instanceof PreferenceGroup) ((PreferenceGroup) row).removeAll();
        }
        screen.removeAll();
        carded.clear();
        inside.clear();
        undos.clear();
        if (session == null) return 0;

        List<SettingsPageRows.Row> asked = query == null ? wanted : matches();
        Set<SettingsPageRows.Row> shown = new LinkedHashSet<>();
        for (SettingsPageRows.Row row : asked) addWithParents(row, shown);
        Map<String, List<Preference>> groups = new LinkedHashMap<>();
        Map<String, SettingsPageRows.Row> firsts = new HashMap<>();
        int count = 0;
        for (SettingsPageRows.Row row : query == null ? all() : shown) {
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
            Preference heading = count > LONG_LIST && query == null ? folded(group.getKey(), first)
                    : new SectionHeadingPreference(screen.getContext(), titleOf(first));
            heading.setOrder(order++);
            screen.addPreference(heading);
            if (heading instanceof PreferenceGroup) into = (PreferenceGroup) heading;
            else carded.addAll(group.getValue());
            for (Preference row : group.getValue()) {
                // The one after it is for its undo.
                row.setOrder(order);
                order += 2;
                into.addPreference(row);
            }
        }
        updateUIToSettingValues();
        for (Preference row : SettingsPageIndex.allRows(screen)) {
            Setting<?> setting = settingOf(row);
            if (setting != null && session.waits(setting)) showUnsaved(row, session.valueOf(setting));
        }
        markChanges(screen);
        return asked.size();
    }

    private void changed(Setting<?> setting) {
        host.changed(setting);
        EditMode.guard(() -> markChanges(getPreferenceScreen()));
        tellSoon();
    }

    /** Every row in {@code group} that isn't what it was gets an undo under it, and no other has one. */
    private void markChanges(PreferenceGroup group) {
        List<Preference> rows = new ArrayList<>();
        for (int i = 0; i < group.getPreferenceCount(); i++) rows.add(group.getPreference(i));
        for (Preference row : rows) {
            if (row instanceof PreferenceGroup) markChanges((PreferenceGroup) row);
            boolean changed = false;
            for (Setting<?> setting : settingsOf(row)) changed |= session.isChanged(setting);
            if (changed == undos.containsKey(row)) continue;
            if (changed) {
                UndoPreference undo = new UndoPreference(row, () -> undo(row));
                undos.put(row, undo);
                if (carded.contains(row)) carded.add(undo);
                group.addPreference(undo);
            } else {
                UndoPreference undo = undos.remove(row);
                carded.remove(undo);
                group.removePreference(undo);
            }
        }
    }

    private static List<? extends Setting<?>> settingsOf(Preference row) {
        if (row instanceof SwitchListPreference) return ((SwitchListPreference) row).settings();
        Setting<?> setting = settingOf(row);
        return setting == null ? Collections.emptyList() : Collections.singletonList(setting);
    }

    /** Puts {@code row} back the way it was, and leaves every other change. */
    private void undo(Preference row) {
        host.changing();
        for (Setting<?> setting : settingsOf(row)) {
            if (!session.isChanged(setting)) continue;
            Object value = session.undo(setting);
            boolean saves = !value.equals(setting.savedValue());
            if (row instanceof SwitchListPreference) {
                if (saves) ((BooleanSetting) setting).save((Boolean) value);
                refreshScreen(setting);
                changed(setting);
                continue;
            }
            if (listeners.containsKey(row)) ask(row, handedOver(value));
            // Then it saves itself, and says so on its own.
            row.setPersistent(saves);
            set(row, value);
            if (!saves) changed(setting);
        }
        updateUIAvailability();
        refreshNotes();
        goTo(row);
    }

    /** Takes a keyboard and a screen reader to {@code row}, since what they were on is gone. */
    private void goTo(Preference row) {
        ListView list = (ListView) getView();
        list.post(() -> EditMode.guard(() -> {
            View view = viewOf(row);
            if (view != null && !list.isInTouchMode()) {
                list.setSelectionFromTop(list.getPositionForView(view), view.getTop() - list.getPaddingTop());
            }
        }));
        list.postDelayed(() -> EditMode.guard(() -> {
            View view = viewOf(row);
            if (view != null) view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }), READER_MS);
    }

    @Nullable
    private View viewOf(Preference row) {
        ListView list = (ListView) getView();
        for (int i = 0; list != null && i < list.getChildCount(); i++) {
            int at = list.getFirstVisiblePosition() + i;
            if (at < list.getCount() && list.getItemAtPosition(at) == row) return list.getChildAt(i);
        }
        return null;
    }

    /** What's different now, by the names the rows have, or only what needs a restart of it. */
    public List<String> changes(boolean restarts) {
        Map<Preference, List<String>> boxes = new LinkedHashMap<>();
        Set<Setting<?>> named = new HashSet<>();
        for (SettingsPageRows.Row row : all()) {
            Setting<?> setting = row.setting();
            if (setting == null || !session.isChanged(setting) || restarts && !setting.rebootApp || !named.add(setting)) continue;
            Preference here = page(row.page).get(row.key);
            if (!boxes.containsKey(here)) boxes.put(here, new ArrayList<>());
            if (!(here instanceof SwitchListPreference)) continue;
            for (SwitchListPreference.Item box : ((SwitchListPreference) here).items()) {
                if (box.setting == setting) boxes.get(here).add(box.label);
            }
        }
        List<String> names = new ArrayList<>();
        for (Map.Entry<Preference, List<String>> row : boxes.entrySet()) {
            String title = row.getKey().getTitle().toString(), its = TextUtils.join(", ", row.getValue());
            names.add(its.isEmpty() ? title : L10n.f(getActivity(), "%1$s: %2$s", title, its));
        }
        return names;
    }

    /** The wanted rows the settings search finds. A checklist found by several of its boxes comes once. */
    private List<SettingsPageRows.Row> matches() {
        if (index == null) index = index();
        Set<SettingsPageRows.Row> matches = new LinkedHashSet<>();
        Set<Preference> plain = new HashSet<>();
        for (SettingsPageIndex.SearchResult result : SearchMatch.rank(new ArrayList<>(index.keySet()), query)) {
            SettingsPageRows.Row row = index.get(result);
            Preference here = page(row.page).get(row.key);
            matches.add(row);
            if (!inside.containsKey(here)) inside.put(here, new ArrayList<>());
            if (result.member != null) inside.get(here).add(result.title);
            else if (result.foundByChoiceOnly(query) && original(here) instanceof ListPreference) {
                for (CharSequence choice : ((ListPreference) original(here)).getEntries()) {
                    if (SearchText.normalize(choice.toString()).contains(SearchText.normalize(query))) inside.get(here).add(choice);
                }
            } else plain.add(here);
        }
        inside.keySet().removeAll(plain);
        return new ArrayList<>(matches);
    }

    /** The settings page's own row where there's only a link to it here. */
    private Preference original(Preference here) {
        return linked.containsKey(here) ? linked.get(here) : here;
    }

    /** What the settings search knows of the wanted rows, in the user's language, with the heading they have here. */
    private Map<SettingsPageIndex.SearchResult, SettingsPageRows.Row> index() {
        Map<SettingsPageIndex.SearchResult, SettingsPageRows.Row> index = new LinkedHashMap<>();
        Map<Preference, SettingsPageRows.Row> firsts = new LinkedHashMap<>();
        Set<String> boxes = new HashSet<>();
        for (SettingsPageRows.Row row : wanted) {
            Preference here = page(row.page).get(row.key);
            if (here != null && !firsts.containsKey(here)) firsts.put(here, row);
            boxes.add(row.box);
        }
        for (Map.Entry<Preference, SettingsPageRows.Row> each : firsts.entrySet()) {
            Preference here = each.getKey();
            List<SettingsPageIndex.SearchResult> results = new ArrayList<>();
            SettingsPageIndex.indexRows(results, Collections.singletonList(original(here)),
                    each.getValue().page, L10n.t(getActivity(), titleOf(each.getValue())));
            for (SettingsPageIndex.SearchResult result : results) {
                // A checklist's other boxes can be about another section.
                boolean elsewhere = here instanceof SwitchListPreference && result.member != null && !boxes.contains(result.member);
                if (!elsewhere) index.put(result, each.getValue());
            }
        }
        return index;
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
        // Under them.
        shown.remove(row);
        shown.add(row);
    }

    /** The rows of a settings page by key, taken off it so they can go on this screen. */
    private Map<String, Preference> page(TikTokPreferenceFragment.Section page) {
        Map<String, Preference> rows = pages.get(page);
        if (rows != null) return rows;
        rows = new HashMap<>();
        Context context = new RowContext(this);
        PreferenceCategory category = SettingsPageIndex.createCategory(
                context, getPreferenceManager().createPreferenceScreen(context), page);
        if (category != null) take(category, page, rows);
        pages.put(page, rows);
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
        linked.put(link, row);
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

    /** Opens the settings with their own search on {@code query}. */
    public void searchAll(String query) {
        TikTokActivityHook.openSettingsPage(TikTokPreferenceFragment.PAGE_SEARCH_FOR + query);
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
        untold.addAll(changes.keySet());
        boolean saved = true;
        for (Map.Entry<Setting<?>, Object> change : changes.entrySet()) {
            BooleanSetting setting = (BooleanSetting) change.getKey();
            boolean on = (Boolean) change.getValue();
            if (!session.hold(setting, on, on && hides(setting))) {
                if (!setting.save(on)) saved = false;
                refreshScreen(setting);
            }
            changed(setting);
        }
        updateUIAvailability();
        return saved;
    }

    private boolean onRowChanged(Preference row, Object given) {
        if (session == null) return false;
        host.changing();
        if (listeners.containsKey(row) && !ask(row, given)) return false;
        Setting<?> setting = settingOf(row);
        untold.add(setting);
        Object value = setting.savedFormOf(setting.defaultValue instanceof Integer
                ? Integer.valueOf(given.toString()) : given);
        boolean hides = row instanceof ChoicePreference ? "hidden".equals(value)
                : Boolean.TRUE.equals(value) && hides(setting);
        boolean unsaved = session.hold(setting, value, hides);
        row.setPersistent(!unsaved);
        if (unsaved) {
            updateUIAvailability();
            changed(setting);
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
            changed(each.getKey());
        }
        // It may also have turned off a switch that was still waiting.
        for (Map<String, Preference> page : pages.values()) for (Preference other : page.values()) {
            Setting<?> setting = settingOf(other);
            if (other == row || !(other instanceof TwoStatePreference) || setting == null || !session.waits(setting)) continue;
            boolean on = ((TwoStatePreference) other).isChecked();
            if (session.valueOf(setting).equals(on)) continue;
            session.hold(setting, on, on && hides(setting));
            changed(setting);
        }
        return accepted;
    }

    @Override
    protected void syncSettingWithPreference(@NonNull Preference pref, @NonNull Setting setting,
            boolean applySettingToPreference) {
        // A page opened from here saves what's changed on it for good.
        boolean saving = !applySettingToPreference && session != null && !left;
        // On Android 6, showing a text that was never saved saves the one it has by default.
        if (saving && pref instanceof EditTextPreference
                && setting.savedValue().toString().equals(((EditTextPreference) pref).getText())) return;
        // Only a row that skipped its change listener gets here with nothing remembered.
        if (saving && !asking) session.remember(setting, setting.savedValue());
        super.syncSettingWithPreference(pref, setting, applySettingToPreference);
        if (saving) changed(setting);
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
        set(row, value);
    }

    private static void set(Preference row, Object value) {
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
        CharSequence note = noteOf(row);
        if (note != null || !inside.containsKey(row)) return note;
        String found = TextUtils.join(", ", inside.get(row));
        return L10n.f(getActivity(), "Includes: %1$s", found);
    }

    @Nullable
    private CharSequence noteOf(Preference row) {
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
            if (restarts(setting)) return L10n.t(getActivity(), "Shows after a restart");
            if (session.hides(setting)) return L10n.t(getActivity(), "Hidden when you save");
        }
        return host.showsLater(setting);
    }

    private boolean restarts(Setting<?> setting) {
        boolean restarts = setting.rebootApp;
        for (Setting<?> parent : setting.getParentSettings()) {
            restarts = restarts || parent.rebootApp && session.waits(parent);
        }
        return restarts;
    }

    @Nullable
    private static Setting<?> settingOf(Preference row) {
        return row.getKey() == null ? null : Setting.getSettingFromPath(row.getKey());
    }

    /** Puts the picture under the title of a dialog that's typed in, which covers edit mode's own with the keyboard. */
    static void addPicture(Preference row, LinearLayout dialog) {
        if (!(row.getContext() instanceof RowContext)) return;
        EditMode.guard(() -> {
            Host host = ((RowContext) row.getContext()).rows.host;
            View picture = host == null ? null : host.picture(dialog.getContext());
            if (picture != null) dialog.addView(picture, 1);
        });
    }

    /** The settings pages' own look, without the theme and the inflater a TikTok screen brings. */
    private static final class RowContext extends ContextThemeWrapper {
        final EditModeRows rows;
        private LayoutInflater inflater;

        RowContext(EditModeRows rows) {
            super(rows.getActivity(), rows.getActivity().getApplicationInfo().theme);
            this.rows = rows;
        }

        @Override
        public Object getSystemService(String name) {
            if (!LAYOUT_INFLATER_SERVICE.equals(name)) return super.getSystemService(name);
            if (inflater == null) inflater = LayoutInflater.from(getApplicationContext()).cloneInContext(this);
            return inflater;
        }
    }
}
