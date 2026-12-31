/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;

import java.util.Locale;

/**
 * The elements inside a section, and the words that tell a settings row is about one of them. The
 * first word is the element's own name.
 */
final class SettingMatch {
    enum Element {
        AVATAR(EditScreens.Section.VIDEO_ACTIONS, "avatar", "follow", "ring", "rings"),
        LIKE(EditScreens.Section.VIDEO_ACTIONS, "like"),
        COMMENT(EditScreens.Section.VIDEO_ACTIONS, "comments", "comment"),
        FAVORITES(EditScreens.Section.VIDEO_ACTIONS, "favorites", "save", "saves", "collection", "collections"),
        SHARE(EditScreens.Section.VIDEO_ACTIONS, "share"),
        DISC(EditScreens.Section.VIDEO_ACTIONS, "disc"),
        COUNTS(EditScreens.Section.VIDEO_ACTIONS, "counts"),
        TAKO(EditScreens.Section.VIDEO_ACTIONS, "tako"),

        CREATOR(EditScreens.Section.VIDEO_INFO, "name", "author", "handle", "engagement"),
        DATE(EditScreens.Section.VIDEO_INFO, "date", "month", "time"),
        COUNTRY(EditScreens.Section.VIDEO_INFO, "country", "flag", "letters", "posted"),
        CAPTION(EditScreens.Section.VIDEO_INFO, "caption", "captions", "description"),
        MUSIC(EditScreens.Section.VIDEO_INFO, "music"),

        CAPTIONS(EditScreens.Section.VIDEO, "captions"),
        PROGRESS_BAR(EditScreens.Section.VIDEO, "progress bar", "seek bar", "the time"),
        FULL_SCREEN(EditScreens.Section.VIDEO, "full screen"),
        /** Hushfeed's own. The eye is one of them, though its settings are under another heading. */
        VIDEO_BUTTONS(EditScreens.Section.VIDEO, "buttons on videos", "invisible controls", "the eye"),

        TABS(EditScreens.Section.TOP_BAR, "tab", "tabs", "for you", "friends"),
        LIVE_BUTTON(EditScreens.Section.TOP_BAR, "live button"),
        SIDE_MENU(EditScreens.Section.TOP_BAR, "side menu"),
        SEARCH(EditScreens.Section.TOP_BAR, "search button"),
        OPENED_SEARCH(EditScreens.Section.TOP_BAR, "search bar"),
        OPENED_BACK(EditScreens.Section.TOP_BAR, "back button"),
        FOLLOWING_ROW(EditScreens.Section.TOP_BAR, "on following", "story rows"),
        AUTO_SCROLL(EditScreens.Section.TOP_BAR, "auto scroll icon"),

        HOME_TAB(EditScreens.Section.BOTTOM_BAR, "home"),
        INBOX_TAB(EditScreens.Section.BOTTOM_BAR, "inbox tab", "inbox"),
        COMMENT_BAR(EditScreens.Section.BOTTOM_BAR, "comment bar"),
        SEARCH_BAR(EditScreens.Section.BOTTOM_BAR, "search bar"),

        COMMENT_SORT(EditScreens.Section.COMMENT_HEADER, "sort", "sorting", "order"),
        COMMENT_CLOSE(EditScreens.Section.COMMENT_HEADER, "close button"),
        COMMENT_EXPAND(EditScreens.Section.COMMENT_HEADER, "expand button", "expanded"),
        COMMENT_SEARCH(EditScreens.Section.COMMENT_HEADER, "search"),

        COMMENT_AVATAR(EditScreens.Section.COMMENT_LIST, "profile pictures", "rings"),
        COMMENT_NAME(EditScreens.Section.COMMENT_LIST, "names", "handles", "commenter", "commenters", "username"),
        COMMENT_LIKE(EditScreens.Section.COMMENT_LIST, "heart", "like", "likes", "liking", "counts"),
        COMMENT_DISLIKE(EditScreens.Section.COMMENT_LIST, "thumbs down"),
        COMMENT_REPLIES(EditScreens.Section.COMMENT_LIST, "replies", "reply"),

        PROFILE_VIEWS(EditScreens.Section.PROFILE_HEADER, "profile views"),
        ADD_FRIENDS(EditScreens.Section.PROFILE_HEADER, "add friends"),

        ADD_PEOPLE(EditScreens.Section.INBOX_TOP, "add people"),
        INBOX_SEARCH(EditScreens.Section.INBOX_TOP, "search"),
        ACTIVITY_STATUS(EditScreens.Section.INBOX_TOP, "activity status");

        final EditScreens.Section section;
        private final String[] words;

        Element(EditScreens.Section section, String... words) {
            this.section = section;
            this.words = words;
        }

        /** For a row placed in this element's own section. A page can have a heading for one as well. */
        boolean isNamedBy(SettingsPageRows.Row row) {
            return names(row.title, words) || names(row.heading, words);
        }

        boolean isHiddenBy(SettingsPageRows.Row row) {
            return isAbout(row, words[0]);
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

    /** Whether a row is about the named thing itself. "Hide hashtags in captions" leaves the caption. */
    static boolean isAbout(SettingsPageRows.Row row, String... names) {
        return names(row.title.split(" (in|on|under|above|below|from|to) ")[0], names);
    }

    /** When a change to {@code row} that isn't on the screen yet will be, or null when no video brings it. */
    @Nullable
    static String showsLater(Context context, SettingsPageRows.Row row) {
        EditScreens.Section section = EditScreens.place(row);
        boolean video = section == EditScreens.Section.VIDEO;
        if (!video && section != EditScreens.Section.VIDEO_INFO && section != EditScreens.Section.VIDEO_ACTIONS
                || names(row.heading + " " + row.title, "clear display")) return null;
        // TikTok draws these as the video runs, and it stands still under edit mode.
        if (video && (names(row.heading, "captions") || names(row.title, "progress bar", "the time"))) {
            return L10n.t(context, "Shows when the video plays");
        }
        // Most of the video's own settings are about what it does, which never shows.
        boolean onStart = names(row.heading, "speed") && names(row.title, "default", "last");
        if (video && !onStart && !isAbout(row, "full screen")) return null;
        return L10n.t(context, "Shows on the next video");
    }

    static String title(Context context, Element element) {
        switch (element) {
            case AVATAR: return L10n.t(context, "Avatar and follow button");
            case LIKE:
            case COMMENT_LIKE: return L10n.t(context, "Like");
            case COMMENT: return L10n.t(context, "Comments");
            case FAVORITES: return L10n.t(context, "Favorites");
            case SHARE: return L10n.t(context, "Share");
            case DISC: return L10n.t(context, "Music disc");
            case COUNTS: return L10n.t(context, "Counts under the buttons");
            case TAKO: return L10n.t(context, "Tako");
            case CREATOR:
            case COMMENT_NAME: return L10n.t(context, "Username");
            case DATE: return L10n.t(context, "Date");
            case COUNTRY: return L10n.t(context, "Country");
            case CAPTION: return L10n.t(context, "Caption");
            case MUSIC: return L10n.t(context, "Music");
            case CAPTIONS: return L10n.t(context, "Captions");
            case PROGRESS_BAR: return L10n.t(context, "Progress bar");
            case FULL_SCREEN: return L10n.t(context, "Full screen");
            case VIDEO_BUTTONS: return L10n.t(context, "Buttons on videos");
            case TABS: return L10n.t(context, "Feed tabs");
            case LIVE_BUTTON: return L10n.t(context, "LIVE button");
            case SIDE_MENU: return L10n.t(context, "Side menu");
            case OPENED_BACK: return L10n.t(context, "Back");
            case FOLLOWING_ROW: return L10n.t(context, "Stories");
            case AUTO_SCROLL: return L10n.t(context, "Auto scroll");
            case HOME_TAB: return L10n.t(context, "Home");
            case INBOX_TAB: return L10n.t(context, "Inbox");
            case COMMENT_BAR: return L10n.t(context, "Comment bar");
            case OPENED_SEARCH:
            case SEARCH_BAR: return L10n.t(context, "Search bar");
            case COMMENT_SORT: return L10n.t(context, "Sorting");
            case COMMENT_CLOSE: return L10n.t(context, "Close button");
            case COMMENT_EXPAND: return L10n.t(context, "Expand button");
            case COMMENT_AVATAR: return L10n.t(context, "Profile picture");
            case COMMENT_DISLIKE: return L10n.t(context, "Thumbs down");
            case COMMENT_REPLIES: return L10n.t(context, "Replies");
            case PROFILE_VIEWS: return L10n.t(context, "Profile views");
            case ADD_FRIENDS: return L10n.t(context, "Add friends");
            case ADD_PEOPLE: return L10n.t(context, "Add people");
            case ACTIVITY_STATUS: return L10n.t(context, "Activity status");
            default: return L10n.t(context, "Search");
        }
    }
}
