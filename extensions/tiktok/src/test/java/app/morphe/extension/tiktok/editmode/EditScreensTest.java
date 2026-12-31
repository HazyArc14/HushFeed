/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.*;

import static org.junit.Assert.*;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows.Row;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import org.junit.Test;

import java.util.EnumSet;
import java.util.Set;

/** Where edit mode puts a settings row. Every row here is typed out, so no settings page can break it. */
public class EditScreensTest {
    private static Row row(TikTokPreferenceFragment.Section page, String heading, String title) {
        return new Row(page, heading, title, "made_up", null, null, false);
    }

    private static Set<Element> elements(Row row) {
        Set<Element> named = EnumSet.noneOf(Element.class);
        for (Element element : Element.values()) {
            if (element.section == EditScreens.place(row) && element.isNamedBy(row)) named.add(element);
        }
        return named;
    }

    private static void assertPlaced(Section section, Row row, Element... named) {
        assertEquals(row.title, section, EditScreens.place(row));
        Set<Element> expected = EnumSet.noneOf(Element.class);
        for (Element element : named) expected.add(element);
        assertEquals(row.title, expected, elements(row));
    }

    @Test public void feedRowsLandOnThePartOfTheFeedTheyChange() {
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Right column", "Feed button size"));
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Right column", "Spin the music disc"), Element.DISC);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Hold speed on Share"), Element.SHARE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Clear display", "Fade the video controls"));
        assertPlaced(Section.VIDEO_INFO, row(INTERFACE, "Video info", "Hide the music line"), Element.MUSIC);
        assertPlaced(Section.VIDEO_INFO, row(INTERFACE, "Around the video", "Hide the playlist bar"));
        assertPlaced(Section.TOP_BAR, row(FEED_NAVIGATION, "", "For You tab name"), Element.TABS);
        assertPlaced(Section.TOP_BAR, row(INTERFACE, "Around the video", "Hide the LIVE button"), Element.LIVE_BUTTON);
        assertPlaced(Section.BOTTOM_BAR, row(FEED_NAVIGATION, "", "Modify bottom bar"));
        assertPlaced(Section.BOTTOM_BAR, row(INTERFACE, "Around the video", "Hide the quick comment bar"),
                Element.COMMENT_BAR);
        assertPlaced(Section.VIDEO, row(INTERFACE, "Captions", "Caption height"));
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Speed", "Custom hold speed"));
        assertPlaced(Section.VIDEO, row(DOWNLOADS, "Video", "Video download quality"));
    }

    @Test public void rowsForOtherScreensLandThere() {
        assertPlaced(Section.COMMENT_LIST, row(INTERFACE, "Right column", "Remove rings in comments"),
                Element.COMMENT_AVATAR);
        assertPlaced(Section.PROFILE_HEADER, row(INTERFACE, "Right column", "Remove rings on profiles"));
        assertPlaced(Section.PROFILE_VIDEOS, row(INTERFACE, "Video info", "Show dates on profile grids"));
        assertPlaced(Section.COMMENT_HEADER, row(COMMENTS, "Hiding", "Hide the close button in comments"),
                Element.COMMENT_CLOSE);
        assertPlaced(Section.COMMENT_BOX, row(COMMENTS, "Hiding", "Hide the comment bar"));
        assertPlaced(Section.INBOX_STORIES, row(INBOX, "Rows", "Story circle size"));
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Streak", "Who to message"));
        assertPlaced(Section.CHAT_BOX, row(INBOX, "In a chat", "Hide the camera button"));
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Profile text size"));
        assertPlaced(Section.SEARCH_RESULTS, row(BEHAVIOR, "Search", "Hide search rewards"));
        assertPlaced(Section.LIVE_ROOM, row(PLAYBACK, "Staying on a video", "Hide LIVE chat"));
    }

    @Test public void aNewRowIsPlacedByItsHeadingAndMatchedByItsTitle() {
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Right column", "Shrink the Like button"), Element.LIKE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Right column", "Something else entirely"));
        assertPlaced(Section.VIDEO_INFO, row(INTERFACE, "Video info", "Put the date and music on one line"),
                Element.DATE, Element.MUSIC);
    }

    @Test public void aNewHeadingGoesToItsPagesMainSection() {
        assertPlaced(Section.VIDEO, row(INTERFACE, "Made-up heading", "Something new"));
        assertPlaced(Section.TOP_BAR, row(FEED_NAVIGATION, "Made-up heading", "Something new"));
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Made-up heading", "Something new"));
        assertPlaced(Section.COMMENT_LIST, row(COMMENTS, "Made-up heading", "Something new"));
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Made-up heading", "Something new"));
    }

    @Test public void aPageWithNoPlaceOnScreenIsLeftToMoreSettings() {
        for (TikTokPreferenceFragment.Section page : new TikTokPreferenceFragment.Section[]{
                FEED_FILTER, SCREEN_TIME, PRIVACY, REGION, DIAGNOSTICS, BACKUP}) {
            assertNull(page.name(), EditScreens.place(row(page, "Made-up heading", "Something new")));
        }
        assertNull(EditScreens.place(row(BEHAVIOR, "System", "Hide the status bar")));
    }

    @Test public void aChecklistsBoxesFollowTheirChecklist() {
        Row ping = new Row(PLAYBACK, "Staying on a video", "Ping", "made_up", "Show the room ID", "made_up_ping", false);
        assertPlaced(Section.LIVE_ROOM, ping);
        Row like = new Row(INTERFACE, "Right column", "Like", "made_up", "Right column buttons", "made_up_like", false);
        assertPlaced(Section.VIDEO_ACTIONS, like, Element.LIKE);
    }

    @Test public void onlyWholeWordsCount() {
        assertTrue(SettingMatch.names("Hide the LIVE's name", "live"));
        assertTrue(SettingMatch.names("Pull-down speed", "pull down"));
        assertFalse(SettingMatch.names("Likely words", "like"));
        assertFalse(SettingMatch.names("Tablets", "tab", "tabs"));
        assertFalse(SettingMatch.names("", "like"));
    }
}
