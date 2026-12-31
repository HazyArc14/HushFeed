/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.TikTokLabels.Label;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "de")
public class TikTokLabelsTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();

    private final FakeLabels assets = new FakeLabels();
    private final TikTokLabels labels = new TikTokLabels();

    @Before public void setUp() {
        TikTokLabels.source = assets;
        assets.files.put(FakeLabels.ENGLISH, FakeLabels.pack("Follow", "Following", null, "LIVE event", "Follow", "Q&A\n"));
        assets.files.put(FakeLabels.GERMAN, FakeLabels.pack("Folgen", "Folgen", "Nur hier", "LIVE-Event", "Folgen", null));
    }

    @After public void tearDown() {
        TikTokLabels.source = TikTokLabels.ASSETS;
    }

    private Map<String, Label> lookUp(String... texts) {
        return labels.lookUp(RuntimeEnvironment.getApplication(), Arrays.asList(texts));
    }

    @Test public void tiktoksOwnWordsAreFoundWithTheirIdsAndWhatTheySayInEnglish() {
        Map<String, Label> found = lookUp("LIVE-Event", "zach_1999", "Gestern am See");

        assertEquals(Collections.singleton("LIVE-Event"), found.keySet());
        assertEquals("LIVE event", found.get("LIVE-Event").english);
        assertEquals(Collections.singletonList(0x7f110003), found.get("LIVE-Event").ids);
    }

    @Test public void aWordWithSeveralMeaningsTakesTheOneMostOfItsStringsHave() {
        Label found = lookUp("Folgen").get("Folgen");

        assertEquals("Follow", found.english);
        assertEquals(Arrays.asList(0x7f110000, 0x7f110001, 0x7f110004), found.ids);
    }

    @Test public void aWordMissingFromOneOfTheFilesIsFoundInTheOther() {
        assertNull(lookUp("Nur hier").get("Nur hier").english);
        assertEquals("Following", lookUp("Following").get("Following").english);
    }

    @Test public void numbersAndLoneLettersArentTakenForTikToks() {
        assets.files.put(FakeLabels.ENGLISH, FakeLabels.pack("12", "K", "...", "OK"));

        assertEquals(Collections.singleton("OK"), lookUp("12", "K", "...", "OK").keySet());
    }

    @Test public void aPartOfALabelIsntTheLabel() {
        assertTrue(lookUp("LIVE", "LIVE-Event heute", "live-event").isEmpty());
    }

    @Test public void theFilesAreReadOnce() {
        lookUp("Folgen");
        lookUp("Folgen", "LIVE-Event");

        assertEquals(Arrays.asList(FakeLabels.ENGLISH, FakeLabels.GERMAN), assets.opened);
    }

    @Test public void aFileInAFormatOfItsOwnIsLeftOut() {
        byte[] newer = FakeLabels.pack("Folgen");
        newer[12] = 2;
        assets.files.put(FakeLabels.GERMAN, newer);
        assets.files.put("strings#lang_de/nxstring_de-AT.xrsc", Arrays.copyOf(FakeLabels.pack("Folgen", "Teilen"), 66));
        assets.files.put("strings#lang_de/nxstring_empty.xrsc", new byte[0]);

        assertTrue(lookUp("Folgen", "Teilen").isEmpty());
        assertEquals("Follow", lookUp("Follow").get("Follow").english);
    }

    @Test public void aTikTokWithoutTheFilesHasNoLabels() {
        assets.files.clear();

        assertTrue(lookUp("Folgen", "Follow").isEmpty());
    }

    @Test public void aBrokenOffsetFindsNothingAndLeavesTheRest() {
        byte[] broken = FakeLabels.pack("Folgen", "Teilen");
        broken[64] = (byte) 0xfe;
        broken[65] = (byte) 0xff;
        broken[66] = (byte) 0xff;
        assets.files.put(FakeLabels.GERMAN, broken);

        assertEquals(Collections.singleton("Teilen"), lookUp("Folgen", "Teilen").keySet());
    }
}
