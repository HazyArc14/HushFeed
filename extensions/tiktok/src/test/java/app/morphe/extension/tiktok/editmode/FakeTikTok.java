/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import app.morphe.extension.shared.ResourceIdCache;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.blockauthor.FeedVisibility;
import app.morphe.extension.tiktok.comment.CommentHeaderButtons;
import app.morphe.extension.tiktok.comment.CommentTools;
import app.morphe.extension.tiktok.feed.AuthorRegion;
import app.morphe.extension.tiktok.feed.VideoOverlayHider;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * TikTok's feed and comments, laid out as 48.4.2 does. The ids go by the extension's own constants, so
 * a new TikTok version changes nothing here. A dp is a pixel on the screens these tests use.
 */
final class FakeTikTok implements AutoCloseable {
    static final int BAR = 48;

    private final Map<String, Integer> ids = new HashMap<>();
    private final List<ResourceIdCache> caches = new ArrayList<>();
    final Activity activity;
    final FrameLayout window;

    FakeTikTok(Activity activity) {
        this.activity = activity;
        window = new FrameLayout(activity);
        ((ViewGroup) activity.getWindow().getDecorView()).addView(window, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** The id TikTok's view named by {@code constant} has in this test. */
    int id(Class<?> owner, String constant) {
        try {
            Object names = field(owner, constant).get(null);
            String name = names instanceof String[] ? ((String[]) names)[0] : (String) names;
            Integer known = ids.get(name);
            int id = known == null ? 0x7f0b0100 + ids.size() : known;
            ids.put(name, id);
            for (Field each : owner.getDeclaredFields()) {
                if (each.getType() != ResourceIdCache.class) continue;
                each.setAccessible(true);
                ResourceIdCache cache = (ResourceIdCache) each.get(null);
                cache.putForTests(Utils.getContext().getPackageName(), name, id);
                caches.add(cache);
            }
            return id;
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    int feedId(String constant) {
        return id(VideoOverlayHider.class, constant);
    }

    /** Leaves nothing for the next test to find. */
    @Override public void close() {
        for (ResourceIdCache cache : caches) cache.clear();
        nameAndDate(0, 0);
    }

    private static void nameAndDate(int name, int date) {
        try {
            Method set = AuthorRegion.class.getDeclaredMethod("setViewIds", int.class, int.class);
            set.setAccessible(true);
            set.invoke(null, name, date);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    static <V extends View> V add(ViewGroup parent, V view, int id, int left, int top, int width, int height) {
        view.setId(id);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(width, height, Gravity.TOP | Gravity.LEFT);
        at.leftMargin = left;
        at.topMargin = top;
        parent.addView(view, at);
        return view;
    }

    FrameLayout box() {
        return new FrameLayout(activity);
    }

    TextView text(String words) {
        TextView text = new TextView(activity);
        text.setText(words);
        return text;
    }

    ImageView picture() {
        ImageView picture = new ImageView(activity);
        picture.setImageDrawable(new ColorDrawable(Color.RED));
        return picture;
    }

    /** The main feed at {@code width} by {@code height}: a pager with the video in front and the one after it. */
    FrameLayout feed(int width, int height) {
        FrameLayout pager = add(window, box(), View.NO_ID, 0, 0, width, height - BAR);
        FrameLayout cell = null;
        for (int i = 1; i >= 0; i--) {
            cell = add(pager, box(), feedId("CELL_ROOT_ID"), 0, i * (height - BAR), width, height - BAR);
            fill(cell, width, height - BAR);
        }
        add(window, box(), feedId("TAB_STRIP_IDS"), 0, 24, width, BAR).addView(text("For You"));
        add(window, picture(), feedId("LIVE_ENTRANCE_IDS"), 8, 24, BAR, BAR);
        FrameLayout tabs = add(window, box(), feedId("BOTTOM_TABS_IDS"), 0, height - BAR, width, BAR);
        View home = add(tabs, text("Home"), id(FeedVisibility.class, "HOME_TAB_RESOURCE_NAMES"), 0, 0, width / 5, BAR);
        home.setSelected(true);
        add(tabs, text("Inbox"), id(FeedVisibility.class, "INBOX_TAB_RESOURCE_NAMES"), width * 3 / 5, 0, width / 5, BAR);
        add(tabs, text("Profile"), id(FeedVisibility.class, "PROFILE_TAB_RESOURCE_NAMES"), width * 4 / 5, 0, width / 5, BAR);
        return cell;
    }

    /** What TikTok lays over one video. */
    void fill(FrameLayout cell, int width, int height) {
        int left = width - 70, top = height - 400;
        FrameLayout avatar = add(cell, box(), feedId("AVATAR_BUTTON_IDS"), left, top, 64, 60);
        add(avatar, picture(), View.NO_ID, 8, 0, 48, 48);
        String[] buttons = {"LIKE", "COMMENT", "FAVORITE", "SHARE"};
        for (int i = 0; i < buttons.length; i++) {
            FrameLayout button = add(cell, box(), feedId(buttons[i] + "_BUTTON_IDS"), left + 7, top + 70 + i * 64, 50, 58);
            add(button, picture(), View.NO_ID, 5, 0, 40, 40);
            add(button, text("12"), feedId(buttons[i] + "_COUNT_ROW_IDS"), 0, 42, 50, 16);
        }
        FrameLayout disc = add(cell, box(), feedId("MUSIC_BUTTON_IDS"), width - 116, height - 72, 116, 60);
        add(disc, picture(), View.NO_ID, 0, 0, 95, 60);
        add(disc, picture(), View.NO_ID, 60, 6, 48, 48);
        add(cell, box(), feedId("SEARCH_BAR_IDS"), 0, height, width, 0);

        FrameLayout info = add(cell, box(), feedId("ANCHOR_IDS"), 0, height - 130, width, 118);
        int name = feedId("CAPTION_TITLE_ID"), date = id(AuthorRegion.class, "POST_TIME_ID");
        nameAndDate(name, date);
        add(info, text("creator"), name, 12, 0, 90, 24);
        add(info, text("1-2"), date, 110, 0, 40, 24);
        add(info, text("What the video is about"), feedId("CAPTION_IDS"), 12, 30, width - 100, 40);
        add(info, text("A song"), feedId("MUSIC_IDS"), 12, 90, 120, 24);
        add(info, box(), View.NO_ID, 0, 0, width, 118);
    }

    /** The open comments, whose panel is at these bounds inside a sheet as big as the window. */
    FrameLayout comments(int left, int top, int width, int height, int rows) {
        FrameLayout sheet = add(window, box(), id(FeedVisibility.class, "COMMENT_SHEET_RESOURCE_NAMES"), 0, 0,
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        sheet.addView(new View(activity));
        FrameLayout panel = add(sheet, box(), View.NO_ID, left, top, width, height);
        add(panel, text("12 comments"), id(FeedVisibility.class, "COMMENT_TITLE_RESOURCE_NAMES"), width / 3, 12, width / 3, 24);
        add(panel, picture(), id(CommentHeaderButtons.class, "EXPAND_BUTTON_ID"), width - 88, 4, 40, 40);
        add(panel, picture(), id(CommentHeaderButtons.class, "CLOSE_BUTTON_ID"), width - 44, 4, 40, 40);
        FrameLayout lines = box();
        ScrollView list = add(panel, new ScrollView(activity), View.NO_ID, 0, BAR, width,
                Math.min(rows * 80, height - BAR - 58));
        list.addView(lines);
        for (int i = 0; i < rows; i++) {
            FrameLayout row = add(lines, box(), View.NO_ID, 0, i * 80, width, 80);
            add(row, picture(), id(CommentTools.class, "AVATAR_IDS"), 12, 8, 36, 36);
            add(row, text("commenter"), feedId("CAPTION_TITLE_ID"), 60, 8, 120, 20);
            FrameLayout like = add(row, box(), id(CommentTools.class, "LIKE_BUTTON_IDS"), width - 90, 40, 40, 24);
            add(like, picture(), View.NO_ID, 0, 0, 20, 20);
            FrameLayout dislike = add(row, box(), id(CommentTools.class, "DISLIKE_BUTTON_IDS"), width - 45, 40, 40, 24);
            add(dislike, picture(), View.NO_ID, 0, 0, 20, 20);
        }
        FrameLayout box = add(panel, box(), View.NO_ID, 0, height - 58, width, 58);
        TextView hint = text("");
        hint.setHint("Add comment...");
        add(box, hint, View.NO_ID, 12, 9, width - 60, 40);
        return panel;
    }
}
