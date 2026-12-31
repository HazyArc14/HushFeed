/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;

import java.util.Locale;

/** The elements inside a section, and the words that tell a settings row is about one of them. */
final class SettingMatch {
    enum Element {
        AVATAR(EditScreens.Section.VIDEO_ACTIONS, "avatar", "follow", "ring", "rings"),
        LIKE(EditScreens.Section.VIDEO_ACTIONS, "like"),
        COMMENT(EditScreens.Section.VIDEO_ACTIONS, "comment", "comments"),
        FAVORITES(EditScreens.Section.VIDEO_ACTIONS, "favorites", "save", "saves", "collection", "collections"),
        SHARE(EditScreens.Section.VIDEO_ACTIONS, "share"),
        DISC(EditScreens.Section.VIDEO_ACTIONS, "disc"),
        COUNTS(EditScreens.Section.VIDEO_ACTIONS, "counts"),

        CREATOR(EditScreens.Section.VIDEO_INFO, "name", "author", "handle", "engagement"),
        DATE(EditScreens.Section.VIDEO_INFO, "date", "month", "time"),
        COUNTRY(EditScreens.Section.VIDEO_INFO, "country", "flag", "letters", "posted"),
        CAPTION(EditScreens.Section.VIDEO_INFO, "caption", "captions", "description"),
        MUSIC(EditScreens.Section.VIDEO_INFO, "music"),

        TABS(EditScreens.Section.TOP_BAR, "tab", "tabs", "for you", "friends"),
        LIVE_BUTTON(EditScreens.Section.TOP_BAR, "live button"),
        SIDE_MENU(EditScreens.Section.TOP_BAR, "side menu"),
        SEARCH(EditScreens.Section.TOP_BAR, "search"),
        FOLLOWING_ROW(EditScreens.Section.TOP_BAR, "on following", "story rows"),

        HOME_TAB(EditScreens.Section.BOTTOM_BAR, "home"),
        INBOX_TAB(EditScreens.Section.BOTTOM_BAR, "inbox"),
        COMMENT_BAR(EditScreens.Section.BOTTOM_BAR, "comment bar"),
        SEARCH_BAR(EditScreens.Section.BOTTOM_BAR, "search bar"),

        COMMENT_SORT(EditScreens.Section.COMMENT_HEADER, "sort", "sorting", "order"),
        COMMENT_CLOSE(EditScreens.Section.COMMENT_HEADER, "close button"),
        COMMENT_EXPAND(EditScreens.Section.COMMENT_HEADER, "expand button", "expanded"),
        COMMENT_SEARCH(EditScreens.Section.COMMENT_HEADER, "search"),

        COMMENT_AVATAR(EditScreens.Section.COMMENT_LIST, "profile pictures", "rings"),
        COMMENT_NAME(EditScreens.Section.COMMENT_LIST, "names", "handles", "commenter", "commenters", "username"),
        COMMENT_LIKE(EditScreens.Section.COMMENT_LIST, "like", "likes", "liking", "heart", "counts"),
        COMMENT_DISLIKE(EditScreens.Section.COMMENT_LIST, "thumbs down"),
        COMMENT_REPLIES(EditScreens.Section.COMMENT_LIST, "reply", "replies");

        final EditScreens.Section section;
        private final String[] words;

        Element(EditScreens.Section section, String... words) {
            this.section = section;
            this.words = words;
        }

        /** For a row placed in this element's own section. */
        boolean isNamedBy(SettingsPageRows.Row row) {
            return names(row.title, words);
        }
    }

    private SettingMatch() {
    }

    /** Whether an English title has one of {@code phrases} as whole words, whatever its case. */
    static boolean names(String title, String... phrases) {
        String words = " " + title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim() + " ";
        for (String phrase : phrases) if (words.contains(" " + phrase + " ")) return true;
        return false;
    }
}
