/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.*;

import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceGroup;
import android.preference.PreferenceScreen;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.SettingsStatus;
import app.morphe.extension.tiktok.settings.preference.categories.ExtensionPreferenceCategory;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

/** The Edit mode switch on the App page, with and without the split view patch beside it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28, 35})
public class EditModeSettingsTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();

    @SuppressWarnings("deprecation")
    public static class Host extends PreferenceActivity { }

    @After public void tearDown() {
        SettingsStatus.foldableSplitViewEnabled = false;
        EditModeTestScreen.reset();
        Utils.setActivity(null);
    }

    /** Every title on the App page, headings included. */
    private static List<String> appPage() {
        try (var owner = Robolectric.buildActivity(Host.class).setup()) {
            Host activity = owner.get();
            Utils.setContext(activity);
            PreferenceScreen screen = activity.getPreferenceManager().createPreferenceScreen(activity);
            new ExtensionPreferenceCategory(activity, screen);
            List<String> titles = new ArrayList<>();
            collect(screen, titles);
            return titles;
        }
    }

    private static void assertLayout(String... rows) {
        List<String> titles = appPage();
        int heading = titles.indexOf("Layout");
        assertEquals("one Layout heading: " + titles, heading, titles.lastIndexOf("Layout"));
        assertEquals(List.of(rows), titles.subList(heading + 1, heading + 1 + rows.length));
    }

    private static void collect(PreferenceGroup group, List<String> titles) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference row = group.getPreference(i);
            if (row instanceof PreferenceGroup) collect((PreferenceGroup) row, titles);
            else titles.add(String.valueOf(row.getTitle()));
        }
    }

    @Test public void theSwitchSitsUnderLayoutWithOnlyThisPatch() {
        SettingsStatus.editModeEnabled = true;
        assertTrue(ExtensionPreferenceCategory.isAvailable());
        assertLayout("Edit mode", "Open edit mode");
        assertTrue("picking the patch was the choice", Settings.EDIT_MODE.get());
        assertFalse(Settings.EDIT_MODE.rebootApp);
    }

    @Test public void theSwitchJoinsTheSplitViewRowsUnderOneHeading() {
        SettingsStatus.editModeEnabled = true;
        SettingsStatus.foldableSplitViewEnabled = true;
        assertLayout("Comments beside the video", "Split comment minimum width", "Edit mode", "Open edit mode");
    }

    @Test public void withoutThePatchThePageHasNoSwitch() {
        assertFalse(appPage().contains("Layout"));
        SettingsStatus.foldableSplitViewEnabled = true;
        assertLayout("Comments beside the video", "Split comment minimum width");
        assertFalse(appPage().contains("Edit mode"));
    }
}
