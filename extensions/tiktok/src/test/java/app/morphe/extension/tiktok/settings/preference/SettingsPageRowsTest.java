/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.settings.preference;

import static org.junit.Assert.*;

import android.content.Context;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceCategory;
import android.preference.PreferenceScreen;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BooleanSetting;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.SettingsRegistryRule;
import app.morphe.extension.tiktok.editmode.EditModeTestScreen;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The settings pages as edit mode reads them, with every patch in the bundle. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28, 35})
@SuppressWarnings("deprecation")
public class SettingsPageRowsTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    @Rule public final SettingsRegistryRule settingsRegistry = new SettingsRegistryRule();
    private ActivityController<Host> owner;
    private Host activity;

    public static class Host extends PreferenceActivity { }

    @Before public void openAScreenWithEveryPatch() throws Exception {
        EditModeTestScreen.withEveryPatch();
        owner = Robolectric.buildActivity(Host.class).setup();
        activity = owner.get();
        Utils.setContext(activity);
    }

    @After public void restore() {
        owner.close();
        EditModeTestScreen.reset();
    }

    private List<SettingsPageRows.Row> read() {
        SettingsPageRows.resetForTests();
        return SettingsPageRows.all(activity.getPreferenceManager(), activity);
    }

    private List<String> titles() {
        List<String> titles = new ArrayList<>();
        for (SettingsPageRows.Row row : read()) {
            titles.add(row.page + " > " + row.heading + " > " + row.title);
        }
        return titles;
    }

    @Test public void titlesAreEnglishWhateverLanguageIsPicked() {
        List<String> english = titles();
        assertTrue(english.size() > 100);
        String before = Settings.HUSHFEED_LANGUAGE.savedValue();
        try {
            Settings.HUSHFEED_LANGUAGE.save("de");
            assertEquals("Schließen", L10n.t(activity, "Close"));
            assertEquals(english, titles());
        } finally {
            Settings.HUSHFEED_LANGUAGE.save(before);
        }
        RuntimeEnvironment.setQualifiers("+de");
        assertEquals("Schließen", L10n.t(RuntimeEnvironment.getApplication(), "Close"));
        assertEquals("Close", L10n.t(L10n.inEnglish(RuntimeEnvironment.getApplication()), "Close"));
        assertEquals(english, titles());
    }

    @Test public void aRowAddedToAPageIsReadUnderItsHeading() {
        PreferenceScreen screen = activity.getPreferenceManager().createPreferenceScreen(activity);
        Context english = L10n.inEnglish(activity);
        PreferenceCategory page = SettingsPageIndex.createCategory(
                english, screen, TikTokPreferenceFragment.Section.INTERFACE);
        assertNotNull(page);
        String heading = null;
        for (Preference row : SettingsPageIndex.allRows(page)) {
            if (row instanceof SectionHeadingPreference) heading = String.valueOf(row.getTitle());
        }
        assertNotNull(heading);
        page.addPreference(new TogglePreference(english, "Shrink the Like button", "A made-up row.",
                new BooleanSetting("edit_mode_made_up", false)));

        List<SettingsPageRows.Row> rows = new ArrayList<>();
        SettingsPageRows.collect(page, TikTokPreferenceFragment.Section.INTERFACE, rows);
        SettingsPageRows.Row last = rows.get(rows.size() - 1);
        assertEquals("edit_mode_made_up", last.key);
        assertEquals("Shrink the Like button", last.title);
        assertEquals("A made-up row.", last.summary);
        assertEquals(heading, last.heading);
        assertNull(last.box);
    }

    @Test public void aChecklistIsReadBoxByBoxAndAnActionIsLeftOut() {
        PreferenceCategory page = new PreferenceCategory(activity);
        activity.getPreferenceManager().createPreferenceScreen(activity).addPreference(page);
        BooleanSetting first = new BooleanSetting("edit_mode_first_box", false);
        BooleanSetting second = new BooleanSetting("edit_mode_second_box", false);
        page.addPreference(new SwitchListPreference(activity, "edit_mode_boxes", "Made-up boxes", "Pick some.", List.of(
                new SwitchListPreference.Item("First", first), new SwitchListPreference.Item("Second", second))));
        Preference action = new Preference(activity);
        action.setKey("edit_mode_made_up_action");
        action.setTitle("Open something");
        page.addPreference(action);
        page.addPreference(new Preference(activity));

        List<SettingsPageRows.Row> rows = new ArrayList<>();
        SettingsPageRows.collect(page, TikTokPreferenceFragment.Section.INTERFACE, rows);
        assertEquals(2, rows.size());
        assertEquals("", rows.get(0).heading);
        assertEquals("First", rows.get(0).title);
        assertEquals("edit_mode_boxes", rows.get(0).key);
        assertEquals("Made-up boxes", rows.get(0).checklist);
        assertEquals(first.key, rows.get(0).box);
        assertEquals(second.key, rows.get(1).box);
    }

    @Test public void aLabelIsLookedUpAsWholeWordsWithTitlesFirst() {
        SettingsPageRows.Row inSummary = row("Hide badges", "Such as the LIVE event badge.");
        SettingsPageRows.Row inTitle = row("Hide the live event row", "");
        SettingsPageRows.Row insideAWord = row("Keep olive events", "");
        assertEquals(List.of(inTitle, inSummary),
                SettingsPageRows.matching(List.of(insideAWord, inSummary, inTitle), "LIVE event"));
    }

    private static SettingsPageRows.Row row(String title, String summary) {
        return new SettingsPageRows.Row(TikTokPreferenceFragment.Section.INTERFACE, "", title, summary, "key", null, null, false);
    }

    @Test public void readingThePagesWritesNothing() {
        Map<String, ?> before = Setting.preferences.preferences.getAll();
        titles();
        assertEquals(before, Setting.preferences.preferences.getAll());
    }
}
