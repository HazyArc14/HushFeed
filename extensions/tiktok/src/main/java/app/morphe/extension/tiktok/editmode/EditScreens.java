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

import android.content.Context;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.TikTokPreferenceFragment;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The sections of TikTok's screens, and the one each settings row belongs to. A row under a heading
 * nobody named here goes to its page's main section, so a new setting needs no change in edit mode.
 */
final class EditScreens {
    enum Section {
        VIDEO_ACTIONS("right column", "video buttons"), VIDEO_INFO, TOP_BAR, BOTTOM_BAR, VIDEO,
        COMMENT_HEADER, COMMENT_LIST, COMMENT_BOX("comment bar"),
        PROFILE_HEADER, PROFILE_VIDEOS,
        INBOX_TOP, INBOX_STORIES("stories tray"), INBOX_MESSAGES,
        CHAT_TOP, CHAT_MESSAGES, CHAT_BOX,
        SEARCH_TOP, SEARCH_RESULTS,
        LIVE_ROOM,
        /** A screen nobody planned for. */
        OTHER_TOP, OTHER_CONTENT, OTHER_BOTTOM;

        /** What a settings title calls the whole section, where one can hide all of it. */
        final String[] names;

        Section(String... names) {
            this.names = names;
        }

        /** The comments can be open beside another screen's sections. */
        boolean isInComments() {
            return this == COMMENT_HEADER || this == COMMENT_LIST || this == COMMENT_BOX;
        }
    }

    /** How a screen is split, and what the class names of its pages have in common. */
    enum Screen {
        /** The one with parts of its own around the video. */
        VIDEO(null, Section.VIDEO, null, ".aweme.detail.", ".feed.landscape."),
        STORY(null, Section.VIDEO, null),
        PROFILE(Section.PROFILE_HEADER, Section.PROFILE_VIDEOS, null, "UserProfile", "MyProfile"),
        INBOX(Section.INBOX_TOP, Section.INBOX_MESSAGES, null, "InboxShell", "InboxFragment", "MergedNotification"),
        CHAT(Section.CHAT_TOP, Section.CHAT_MESSAGES, Section.CHAT_BOX, ".im.sdk.chat.ui."),
        SEARCH(Section.SEARCH_TOP, Section.SEARCH_RESULTS, null, ".search.pages."),
        LIVE(null, Section.LIVE_ROOM, null, ".LivePlay"),
        OTHER(Section.OTHER_TOP, Section.OTHER_CONTENT, Section.OTHER_BOTTOM);

        /** What's above the list, or null where the screen isn't split at all. */
        @Nullable final Section top;
        final Section content;
        /** What's below the list, or null where that belongs to the list. */
        @Nullable final Section bottom;
        private final String[] pages;

        Screen(@Nullable Section top, Section content, @Nullable Section bottom, String... pages) {
            this.top = top;
            this.content = content;
            this.bottom = bottom;
            this.pages = pages;
        }

        /** The screen that the first of {@code pages} known here belongs to, or null. */
        @Nullable
        static Screen of(List<String> pages) {
            for (String page : pages) {
                for (Screen screen : values()) for (String name : screen.pages) if (page.contains(name)) return screen;
            }
            return null;
        }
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
                    "playlist", "footnotes"),
            rule(INTERFACE, "Around the video", Section.VIDEO_ACTIONS, "report button"),
            rule(INTERFACE, null, Section.TOP_BAR, "top tabs"),
            rule(INTERFACE, null, Section.BOTTOM_BAR, "bottom bar", "comment bar", "share with bar", "search bar"),
            rule(INTERFACE, null, Section.VIDEO_ACTIONS, "video controls", "hold speed on", "favorites button",
                    "hold saves", "quick sharing", "reposting"),
            rule(INTERFACE, null, Section.VIDEO_INFO, "name", "the caption"),
            rule(INTERFACE, null, Section.COMMENT_LIST, "a comment"),
            rule(INTERFACE, null, Section.COMMENT_BOX, "my comments", "comment limit"),
            rule(INTERFACE, null, Section.VIDEO, "a story"),
            rule(INTERFACE, null, Section.VIDEO_ACTIONS, "liking", "likes", "like limit", "following", "follows",
                    "follow limit"),
            rule(INTERFACE, null, Section.VIDEO),

            rule(FEED_NAVIGATION, null, Section.BOTTOM_BAR, "bottom bar", "home tap", "inbox"),
            rule(FEED_NAVIGATION, null, Section.VIDEO_ACTIONS, "tako"),
            rule(FEED_NAVIGATION, null, Section.VIDEO, "bubble", "feed buttons"),
            rule(FEED_NAVIGATION, null, Section.TOP_BAR),

            rule(PLAYBACK, null, Section.TOP_BAR, "auto scroll icon"),
            rule(PLAYBACK, null, Section.VIDEO, "previews", "highlight"),
            rule(PLAYBACK, null, Section.LIVE_ROOM, "live", "lives", "room", "auto tap", "listen", "window s button"),
            rule(PLAYBACK, null, Section.VIDEO),

            rule(DOWNLOADS, "Video", Section.PROFILE_HEADER, "followers", "list export"),
            rule(DOWNLOADS, "Video", Section.PROFILE_VIDEOS, "whole profile", "posts", "grids"),
            rule(DOWNLOADS, "Video", Section.VIDEO),
            rule(DOWNLOADS, "Long press", Section.PROFILE_HEADER, "picture"),
            rule(DOWNLOADS, "Long press", Section.VIDEO, "a story"),
            rule(DOWNLOADS, "Photos and stickers", Section.CHAT_MESSAGES, "chat"),

            rule(SHARE, null, Section.VIDEO_ACTIONS, "press on share"),

            rule(COMMENTS, null, Section.VIDEO_INFO, "translate videos"),
            rule(COMMENTS, "Writing", Section.COMMENT_BOX),
            rule(COMMENTS, null, Section.COMMENT_BOX, "comment box", "comment bar", "typing", "emoji",
                    "sticker sets", "stickers tab"),
            rule(COMMENTS, null, Section.COMMENT_HEADER, "header", "close button", "expand button", "expanded",
                    "sort", "sorting", "order", "search", "above comments", "translate button", "export"),
            rule(COMMENTS, null, Section.COMMENT_LIST),

            rule(INBOX, "In a chat", Section.CHAT_TOP, "call", "calls"),
            rule(INBOX, "In a chat", Section.CHAT_BOX, "button", "buttons", "message box", "sticker"),
            rule(INBOX, "In a chat", Section.CHAT_MESSAGES),
            rule(INBOX, "Unsent messages", Section.CHAT_MESSAGES),
            rule(INBOX, "Activity status", Section.INBOX_TOP),
            rule(INBOX, null, Section.CHAT_BOX, "dm translation"),
            rule(INBOX, null, Section.CHAT_MESSAGES, "translation"),
            rule(INBOX, null, Section.BOTTOM_BAR, "badge"),
            rule(INBOX, null, Section.PROFILE_HEADER, "on profiles"),
            rule(INBOX, "Rows", Section.INBOX_TOP, "icon", "search button", "activity status"),
            rule(INBOX, "Rows", Section.INBOX_STORIES, "story", "stories", "circle", "lives", "thoughts", "this day"),
            rule(INBOX, null, Section.INBOX_MESSAGES),

            rule(BEHAVIOR, "Profile", Section.VIDEO_ACTIONS, "favorites popup", "collection", "collections"),
            rule(BEHAVIOR, "Profile", Section.PROFILE_HEADER),
            rule(BEHAVIOR, "Search", Section.LIVE_ROOM, "in live"),
            rule(BEHAVIOR, "Search", Section.SEARCH_TOP, "search bar"),
            rule(BEHAVIOR, "Search", Section.SEARCH_RESULTS),
            rule(BEHAVIOR, "Layout", Section.COMMENT_LIST, "comment", "comments"),
            rule(BEHAVIOR, "System", Section.LIVE_ROOM, "live rooms", "a live"),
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

    /** The pages with something that belongs to no section, or with nothing for edit mode to place. */
    static List<TikTokPreferenceFragment.Section> pagesOffScreen(List<SettingsPageRows.Row> rows) {
        Set<TikTokPreferenceFragment.Section> placed = EnumSet.noneOf(TikTokPreferenceFragment.Section.class);
        Set<TikTokPreferenceFragment.Section> unplaced = EnumSet.noneOf(TikTokPreferenceFragment.Section.class);
        for (SettingsPageRows.Row row : rows) (place(row) == null ? unplaced : placed).add(row.page);
        List<TikTokPreferenceFragment.Section> pages = new ArrayList<>();
        for (TikTokPreferenceFragment.Section page : TikTokPreferenceFragment.Section.values()) {
            if ((unplaced.contains(page) || !placed.contains(page)) && SettingsPageRows.isAvailable(page)) pages.add(page);
        }
        return pages;
    }

    static String title(Context context, Section section) {
        switch (section) {
            case VIDEO_ACTIONS: return L10n.t(context, "Video actions");
            case VIDEO_INFO: return L10n.t(context, "Video info");
            case VIDEO: return L10n.t(context, "Video");
            case BOTTOM_BAR:
            case OTHER_BOTTOM: return L10n.t(context, "Bottom bar");
            case COMMENT_HEADER: return L10n.t(context, "Comments header");
            case COMMENT_LIST: return L10n.t(context, "Comments");
            case COMMENT_BOX: return L10n.t(context, "Comment box");
            case PROFILE_HEADER: return L10n.t(context, "Profile");
            case PROFILE_VIDEOS: return L10n.t(context, "Videos");
            case INBOX_STORIES: return L10n.t(context, "Stories");
            case INBOX_MESSAGES: return L10n.t(context, "Inbox");
            case CHAT_MESSAGES: return L10n.t(context, "Chat messages");
            case CHAT_BOX: return L10n.t(context, "Message box");
            case SEARCH_TOP: return L10n.t(context, "Search");
            case SEARCH_RESULTS: return L10n.t(context, "Search results");
            case LIVE_ROOM: return L10n.t(context, "LIVE");
            case OTHER_CONTENT: return L10n.t(context, "Content");
            default: return L10n.t(context, "Top bar");
        }
    }
}
