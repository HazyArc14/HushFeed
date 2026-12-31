/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.*;

import static org.junit.Assert.*;

import app.morphe.extension.tiktok.editmode.EditScreens.Screen;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows.Row;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import org.junit.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/** Where edit mode puts a settings row. Every row here is typed out, so no settings page can break it. */
public class EditScreensTest {
    private static Row row(TikTokPreferenceFragment.Section page, String heading, String title) {
        return new Row(page, heading, title, "", "made_up", null, null, false);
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
        assertPlaced(Section.VIDEO_ACTIONS, row(FEED_NAVIGATION, "", "Hide the Tako bubble"), Element.TAKO);
        assertPlaced(Section.TOP_BAR, row(PLAYBACK, "Auto-advance", "Hide the Auto scroll icon on videos"), Element.AUTO_SCROLL);
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Auto-advance", "Show Auto scroll in the hold menu"));
        assertPlaced(Section.VIDEO, row(INTERFACE, "Captions", "Caption height"), Element.CAPTIONS);
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Player", "Full-width progress bar"), Element.PROGRESS_BAR);
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Player", "Where the time goes"), Element.PROGRESS_BAR);
        assertPlaced(Section.VIDEO, row(INTERFACE, "Around the video", "Hide the Full screen button"), Element.FULL_SCREEN);
        assertPlaced(Section.VIDEO, row(INTERFACE, "Buttons on videos", "Also filter it"), Element.VIDEO_BUTTONS);
        assertPlaced(Section.VIDEO, row(INTERFACE, "Clear display", "Fade out the eye"), Element.VIDEO_BUTTONS);
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Speed", "Custom hold speed"));
        assertPlaced(Section.VIDEO, row(DOWNLOADS, "Video", "Video download quality"));
    }

    @Test public void rowsForOtherScreensLandThere() {
        assertPlaced(Section.COMMENT_LIST, row(INTERFACE, "Right column", "Remove rings in comments"),
                Element.COMMENT_AVATAR);
        assertPlaced(Section.PROFILE_HEADER, row(INTERFACE, "Right column", "Remove rings on profiles"),
                Element.PROFILE_PHOTO);
        assertPlaced(Section.PROFILE_VIDEOS, row(INTERFACE, "Video info", "Show dates on profile grids"));
        assertPlaced(Section.COMMENT_HEADER, row(COMMENTS, "Hiding", "Hide the close button in comments"),
                Element.COMMENT_CLOSE);
        assertPlaced(Section.COMMENT_BOX, row(COMMENTS, "Hiding", "Hide the comment bar"));
        assertPlaced(Section.INBOX_STORIES, row(INBOX, "Rows", "Story circle size"));
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Streak", "Who to message"), Element.STREAK);
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Controls", "Show full Activity text"), Element.INBOX_ACTIVITY);
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Rows", "Hide message requests"), Element.MESSAGE_REQUESTS);
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Rows", "Hide archive"), Element.ARCHIVE);
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "", "Pin more chats"));
        assertPlaced(Section.CHAT_BOX, row(INBOX, "In a chat", "Hide the camera button"));
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Profile text size"));
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Own profile counts"), Element.PROFILE_COUNTS);
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Tap @names in bios"), Element.PROFILE_BIO);
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Keep the Favorites tab"), Element.PROFILE_TABS);
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Hide profile views"), Element.PROFILE_VIEWS);
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Hide Add friends"), Element.ADD_FRIENDS);
        assertPlaced(Section.INBOX_TOP, row(INBOX, "Rows", "Hide the add people icon"), Element.ADD_PEOPLE);
        assertPlaced(Section.INBOX_TOP, row(INBOX, "Rows", "Hide the Inbox search button"), Element.INBOX_SEARCH);
        assertPlaced(Section.INBOX_TOP, row(INBOX, "Rows", "Hide activity status"), Element.ACTIVITY_STATUS);
        assertPlaced(Section.SEARCH_RESULTS, row(BEHAVIOR, "Search", "Hide search rewards"));
        assertPlaced(Section.LIVE_ROOM, row(PLAYBACK, "Staying on a video", "Hide LIVE chat"), Element.LIVE_CHAT);
        assertPlaced(Section.LIVE_ROOM, row(PLAYBACK, "Staying on a video", "Record LIVEs you watch"), Element.LIVE_BUTTONS);
        assertPlaced(Section.LIVE_ROOM, row(PLAYBACK, "Staying on a video", "Show how long a LIVE has been on"),
                Element.ROOM_ID);
        assertPlaced(Section.LIVE_ROOM, row(PLAYBACK, "Staying on a video", "Pinch to zoom in LIVEs"));
    }

    @Test public void whatAsksBeforeOrCountsLikesAndFollowsIsBesideTheirButtons() {
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Confirm before liking"), Element.LIKE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Confirm before following"), Element.AVATAR);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Count my likes and follows"),
                Element.LIKE, Element.AVATAR);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Hourly like limit"), Element.LIKE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Daily follow limit"), Element.AVATAR);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Keep long press from quick sharing"), Element.SHARE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Gestures", "Keep long press from reposting"), Element.LIKE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Around the video", "Hide the Report button on videos"));
        assertPlaced(Section.COMMENT_LIST, row(INTERFACE, "Gestures", "Confirm before liking a comment"), Element.COMMENT_LIKE);
        assertPlaced(Section.COMMENT_BOX, row(INTERFACE, "Gestures", "Daily comment limit"));
        assertPlaced(Section.VIDEO, row(INTERFACE, "Gestures", "Confirm before liking a story"));
        assertPlaced(Section.VIDEO, row(INTERFACE, "Popups", "Hide the share prompt after a like"));
        assertPlaced(Section.TOP_BAR, row(INTERFACE, "Around the video", "Hide the LIVE row on Following"), Element.FOLLOWING_ROW);
    }

    @Test public void aSettingIsWhereItsTitleSaysAndNotWhereItsPageIs() {
        assertPlaced(Section.VIDEO_INFO, row(INTERFACE, "Clear display", "Keep the caption in sight"), Element.CAPTION);
        assertPlaced(Section.VIDEO_INFO, row(COMMENTS, "Reading", "Don't auto translate videos"));
        assertPlaced(Section.VIDEO, row(INTERFACE, "Around the video", "Hide the event badge"));
        assertPlaced(Section.PROFILE_HEADER, row(DOWNLOADS, "Video", "Export button on Followers and Following"));
        assertPlaced(Section.PROFILE_HEADER, row(DOWNLOADS, "Video", "Accounts in a list export"));
        assertPlaced(Section.PROFILE_VIDEOS, row(DOWNLOADS, "Video", "Whole profile video quality"));
        assertPlaced(Section.PROFILE_VIDEOS, row(DOWNLOADS, "Video", "Pick posts to save from grids and playlists"));
        assertPlaced(Section.PROFILE_HEADER, row(INBOX, "Rows", "Keep suggestions on profiles"));
        assertPlaced(Section.INBOX_MESSAGES, row(INBOX, "Rows", "Hide suggested accounts"));
        assertPlaced(Section.BOTTOM_BAR, row(INBOX, "", "Leave out of the Inbox badge"), Element.INBOX_TAB);
        assertPlaced(Section.INBOX_TOP, row(INBOX, "Activity status", "Keep an activity log"), Element.ACTIVITY_STATUS);
        assertPlaced(Section.CHAT_MESSAGES, row(INBOX, "", "Received message translation"));
        assertPlaced(Section.CHAT_BOX, row(INBOX, "", "DM translation preview"));
        assertPlaced(Section.CHAT_MESSAGES, row(INBOX, "Unsent messages", "Mark with a bin instead"));
        assertPlaced(Section.LIVE_ROOM, row(BEHAVIOR, "Search", "Show search in LIVE"));
        assertPlaced(Section.LIVE_ROOM, row(BEHAVIOR, "System", "Hide the status bar in LIVE rooms"));
        assertPlaced(Section.LIVE_ROOM, row(BEHAVIOR, "System", "Show a LIVE under the status bar"));
        assertNull("this one is about a LIVE of your own",
                EditScreens.place(row(BEHAVIOR, "System", "Keep your LIVE's quality up")));
        assertPlaced(Section.PROFILE_HEADER, row(DOWNLOADS, "Long press", "Save a profile picture on a long press"),
                Element.PROFILE_PHOTO);
        assertPlaced(Section.PROFILE_HEADER, row(DOWNLOADS, "Long press", "Show the picture before saving"),
                Element.PROFILE_PHOTO);
        assertPlaced(Section.VIDEO, row(DOWNLOADS, "Long press", "Save a story on a long press"));
        assertPlaced(Section.CHAT_MESSAGES, row(DOWNLOADS, "Photos and stickers", "Save box for chat stickers"));
        assertNull(EditScreens.place(row(DOWNLOADS, "Photos and stickers", "Animated sticker format")));
        assertPlaced(Section.LIVE_ROOM, row(PLAYBACK, "Staying on a video", "The small window's button opens"));
    }

    @Test public void aNewRowIsPlacedByItsHeadingAndMatchedByItsTitle() {
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Right column", "Shrink the Like button"), Element.LIKE);
        assertPlaced(Section.VIDEO_ACTIONS, row(INTERFACE, "Right column", "Something else entirely"));
        assertPlaced(Section.VIDEO_INFO, row(INTERFACE, "Video info", "Put the date and music on one line"),
                Element.DATE, Element.MUSIC);
        assertPlaced(Section.VIDEO, row(INTERFACE, "Captions", "Something else entirely"), Element.CAPTIONS);
        assertPlaced(Section.VIDEO, row(PLAYBACK, "Made-up heading", "Paint the progress bar"), Element.PROGRESS_BAR);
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
        Row ping = new Row(PLAYBACK, "Staying on a video", "Ping", "", "made_up", "Show the room ID", "made_up_ping", false);
        assertPlaced(Section.LIVE_ROOM, ping, Element.ROOM_ID);
        Row id = new Row(PLAYBACK, "Staying on a video", "Room ID", "", "made_up", "Hide parts of the room line", "made_up_id", true);
        assertFalse("The rest of the line stays", Element.ROOM_ID.isHiddenBy(id));
        Row followers = new Row(BEHAVIOR, "Profile", "Follower count", "", "made_up", "Hide profile counts", "made_up_count", true);
        assertPlaced(Section.PROFILE_HEADER, followers, Element.PROFILE_COUNTS);
        assertPlaced(Section.PROFILE_HEADER, row(BEHAVIOR, "Profile", "Search your followers"));
        assertFalse("The other counts stay", Element.PROFILE_COUNTS.isHiddenBy(followers));
        Row chat = new Row(PLAYBACK, "Staying on a video", "Group chat", "", "made_up", "Hide rows on LIVE profile cards",
                "made_up_chat", true);
        assertPlaced(Section.LIVE_ROOM, chat);
        Row like = new Row(INTERFACE, "Right column", "Like", "", "made_up", "Right column buttons", "made_up_like", false);
        assertPlaced(Section.VIDEO_ACTIONS, like, Element.LIKE);
    }

    @Test public void aScreenIsKnownByTheFirstPageWithAName() {
        assertScreen(Screen.PROFILE, "com.ss.android.ugc.profile.business.profile.tab.AwemeListFragmentImpl",
                "com.ss.android.ugc.profile.business.ur.ui.UserProfileSafeFragment",
                "com.ss.android.ugc.aweme.detail.ui.DetailActivity");
        assertScreen(Screen.PROFILE, "com.ss.android.ugc.profile.platform.framework.aweme.profile.ui.UserProfileHostActivity");
        assertScreen(Screen.VIDEO, "com.ss.android.ugc.aweme.detail.ui.saf.DetailSafRootFragment",
                "com.ss.android.ugc.aweme.main.MainActivity");
        assertScreen(Screen.VIDEO, "com.ss.android.ugc.aweme.feed.landscape.Landscape270FeedActivity");
        assertScreen(Screen.INBOX, "com.ss.android.ugc.aweme.inbox.InboxShellFragment");
        assertScreen(Screen.INBOX, "com.ss.android.ugc.aweme.notification.v2.saf.MergedNotificationSafFragment");
        assertScreen(Screen.CHAT, "com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatShellActivity");
        assertScreen(Screen.SEARCH, "com.ss.android.ugc.aweme.search.pages.core.ui.activity.SearchResultActivity");
        assertScreen(Screen.LIVE, "com.bytedance.android.livesdk.chatroom.ui.LivePlayFragment",
                "com.ss.android.ugc.aweme.live.LivePlayRootFragment");
    }

    @Test public void aPageWithALikeNameIsAnotherScreen() {
        for (String page : new String[] {"com.ss.android.ugc.aweme.main.MainActivity",
                "com.ss.android.ugc.aweme.feed.ui.FeedRecommendFragment",
                "com.ss.android.ugc.aweme.tako.ui.TakoChatRootFragment",
                "com.ss.android.ugc.profile.business.ur.following.ui.FollowRelationTabActivity",
                "com.ss.android.ugc.profile.business.profile.edit.ProfileEditSocialLinkFragment",
                "com.ss.android.ugc.aweme.ecommercelive.audience.common.playback.ECLivePlaybackActivity"}) {
            assertScreen(null, page);
        }
    }

    private static void assertScreen(Screen screen, String... pages) {
        assertEquals(pages[0], screen, Screen.of(Arrays.asList(pages)));
    }

    @Test public void onlyWholeWordsCount() {
        assertTrue(SettingMatch.names("Hide the LIVE's name", "live"));
        assertTrue(SettingMatch.names("Pull-down speed", "pull down"));
        assertFalse(SettingMatch.names("Likely words", "like"));
        assertFalse(SettingMatch.names("Tablets", "tab", "tabs"));
        assertFalse(SettingMatch.names("", "like"));
    }
}
