/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.BEHAVIOR;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.COMMENTS;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.DOWNLOADS;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.FEED_NAVIGATION;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.INBOX;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.INTERFACE;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.PLAYBACK;
import static app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment.Section.SHARE;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

/**
 * The sections of TikTok's screens, and the one each settings row belongs to. A row under a heading
 * nobody named here goes to its page's main section, so a new setting needs no change in edit mode.
 */
final class EditScreens {
    enum Section {
        VIDEO_ACTIONS, VIDEO_INFO, TOP_BAR, BOTTOM_BAR, VIDEO,
        COMMENT_HEADER, COMMENT_LIST, COMMENT_BOX,
        PROFILE_HEADER, PROFILE_VIDEOS,
        INBOX_TOP, INBOX_STORIES, INBOX_MESSAGES,
        CHAT_TOP, CHAT_MESSAGES, CHAT_BOX,
        SEARCH_TOP, SEARCH_RESULTS,
        LIVE_ROOM
    }

    private static final class Rule {
        final TikTokPreferenceFragment.Section page;
        final String heading;
        final Section section;
        final String[] words;

        Rule(TikTokPreferenceFragment.Section page, String heading, Section section, String[] words) {
            this.page = page;
            this.heading = heading;
            this.section = section;
            this.words = words;
        }

        boolean fits(SettingsPageRows.Row row) {
            return row.page == page && (heading == null || heading.equals(row.heading))
                    && (words.length == 0 || SettingMatch.names(row.title, words)
                    || row.checklist != null && SettingMatch.names(row.checklist, words));
        }
    }

    /** First match wins. Never a setting's key, which would have to follow every new setting. */
    private static final Rule[] RULES = {
            rule(INTERFACE, "Right column", Section.COMMENT_LIST, "in comments"),
            rule(INTERFACE, "Right column", Section.PROFILE_HEADER, "on profiles"),
            rule(INTERFACE, "Right column", Section.VIDEO_ACTIONS),
            rule(INTERFACE, "Video info", Section.PROFILE_VIDEOS, "grid", "grids", "sort", "saved videos"),
            rule(INTERFACE, "Video info", Section.VIDEO_INFO),
            rule(INTERFACE, "Around the video", Section.TOP_BAR, "live button", "side menu", "search button",
                    "search bar on", "back button", "following", "story rows", "feed tabs"),
            rule(INTERFACE, "Around the video", Section.VIDEO_INFO, "label", "labels", "tag", "tags", "chip",
                    "badge", "playlist", "footnotes"),
            rule(INTERFACE, null, Section.TOP_BAR, "top tabs"),
            rule(INTERFACE, null, Section.BOTTOM_BAR, "bottom bar", "comment bar", "share with bar", "search bar"),
            rule(INTERFACE, null, Section.VIDEO_ACTIONS, "video controls", "hold speed on", "favorites button",
                    "hold saves"),
            rule(INTERFACE, null, Section.VIDEO_INFO, "name"),
            rule(INTERFACE, null, Section.COMMENT_LIST, "a comment"),
            rule(INTERFACE, null, Section.VIDEO),

            rule(FEED_NAVIGATION, null, Section.BOTTOM_BAR, "bottom bar", "home tap", "inbox"),
            rule(FEED_NAVIGATION, null, Section.VIDEO, "bubble", "feed buttons"),
            rule(FEED_NAVIGATION, null, Section.TOP_BAR),

            rule(PLAYBACK, null, Section.VIDEO, "previews", "highlight"),
            rule(PLAYBACK, null, Section.LIVE_ROOM, "live", "lives", "room", "auto tap", "listen"),
            rule(PLAYBACK, null, Section.VIDEO),

            rule(DOWNLOADS, "Video", Section.VIDEO),

            rule(SHARE, null, Section.VIDEO_ACTIONS, "press on share"),

            rule(COMMENTS, "Writing", Section.COMMENT_BOX),
            rule(COMMENTS, null, Section.COMMENT_BOX, "comment box", "comment bar", "typing", "emoji",
                    "sticker sets", "stickers tab"),
            rule(COMMENTS, null, Section.COMMENT_HEADER, "header", "close button", "expand button", "expanded",
                    "sort", "sorting", "order", "search", "above comments", "translate button", "export"),
            rule(COMMENTS, null, Section.COMMENT_LIST),

            rule(INBOX, "In a chat", Section.CHAT_TOP, "call", "calls"),
            rule(INBOX, "In a chat", Section.CHAT_BOX, "button", "buttons", "message box", "sticker"),
            rule(INBOX, "In a chat", Section.CHAT_MESSAGES),
            rule(INBOX, "Rows", Section.INBOX_TOP, "icon", "search button", "activity status"),
            rule(INBOX, "Rows", Section.INBOX_STORIES, "story", "stories", "circle", "lives", "thoughts", "this day"),
            rule(INBOX, null, Section.INBOX_MESSAGES),

            rule(BEHAVIOR, "Profile", Section.VIDEO_ACTIONS, "favorites popup", "collection", "collections"),
            rule(BEHAVIOR, "Profile", Section.PROFILE_HEADER),
            rule(BEHAVIOR, "Search", Section.SEARCH_TOP, "search bar"),
            rule(BEHAVIOR, "Search", Section.SEARCH_RESULTS),
            rule(BEHAVIOR, "Layout", Section.COMMENT_LIST, "comment", "comments"),
            rule(BEHAVIOR, "Appearance", Section.VIDEO_ACTIONS, "like color", "save color"),
    };

    private EditScreens() {
    }

    private static Rule rule(TikTokPreferenceFragment.Section page, String heading, Section section, String... words) {
        return new Rule(page, heading, section, words);
    }

    /** The section {@code row} belongs to, or null for a page with no place on a TikTok screen. */
    @Nullable
    static Section place(SettingsPageRows.Row row) {
        for (Rule rule : RULES) if (rule.fits(row)) return rule.section;
        return null;
    }
}
