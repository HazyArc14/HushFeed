/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import app.morphe.extension.shared.ResourceIdCache;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BooleanSetting;
import app.morphe.extension.tiktok.blockauthor.BlockAuthorOverlay;
import app.morphe.extension.tiktok.blockauthor.BlockAuthorPatch;
import app.morphe.extension.tiktok.blockauthor.CurrentVideoAuthor;
import app.morphe.extension.tiktok.blockauthor.FeedVisibility;
import app.morphe.extension.tiktok.captions.CaptionStyle;
import app.morphe.extension.tiktok.comment.CommentHeaderButtons;
import app.morphe.extension.tiktok.comment.CommentTools;
import app.morphe.extension.tiktok.feed.AuthorRegion;
import app.morphe.extension.tiktok.feed.FeedOverlayControls;
import app.morphe.extension.tiktok.feed.VideoOverlayHider;
import app.morphe.extension.tiktok.inbox.InboxFilter;
import app.morphe.extension.tiktok.interaction.CopyIds;
import app.morphe.extension.tiktok.live.LiveChat;
import app.morphe.extension.tiktok.live.LiveRecordChip;
import app.morphe.extension.tiktok.profile.LocalOtherProfiles;
import app.morphe.extension.tiktok.profile.LocalProfileCounts;
import app.morphe.extension.tiktok.profile.ProfileTopBar;

import com.ss.android.ugc.aweme.common.widget.ScrollingPage;
import com.ss.android.ugc.aweme.common.widget.VerticalViewPager;
import com.ss.android.ugc.aweme.feed.TagTap;
import com.ss.android.ugc.profile.business.profile.tab.AwemeListFragmentImpl;

import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * TikTok's screens, laid out as 48.4.2 does. The ids go by the extension's own constants, so a new
 * TikTok version changes nothing here. A dp is a pixel on the screens these tests use.
 */
final class FakeTikTok implements AutoCloseable {
    static final int BAR = 48;
    /** Down to the end of a page's own bar, which starts under the status bar. */
    static final int HEAD = 72;
    private static final String[] TABS = {"HOME", "FRIENDS", "INBOX", "PROFILE"};

    private final Map<String, Integer> ids = new HashMap<>();
    private final List<ResourceIdCache> caches = new ArrayList<>();
    final Activity activity;
    final FrameLayout window;
    private BooleanSetting blockSetting;

    FakeTikTok(Activity activity) {
        this.activity = activity;
        if (activity.getActionBar() != null) activity.getActionBar().hide();
        window = new FrameLayout(activity);
        // TikTok's content is as large as its window.
        activity.findViewById(android.R.id.content).setId(View.NO_ID);
        window.setId(android.R.id.content);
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
        if (blockSetting != null) blockSetting.resetToDefault();
        BlockAuthorOverlay.refresh();
        ReflectionHelpers.callStaticMethod(CurrentVideoAuthor.class, "resetForTests");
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
        FrameLayout pager = add(window, new VerticalViewPager(activity), View.NO_ID, 0, 0, width, height - BAR);
        FrameLayout cell = null;
        for (int i = 1; i >= 0; i--) {
            cell = add(pager, box(), feedId("CELL_ROOT_ID"), 0, i * (height - BAR), width, height - BAR);
            fill(cell, width, height - BAR);
        }
        add(window, box(), feedId("TAB_STRIP_IDS"), 0, 24, width, BAR).addView(text("For You"));
        add(window, picture(), feedId("LIVE_ENTRANCE_IDS"), 8, 24, BAR, BAR);
        tabs(width, height, "HOME");
        return cell;
    }

    /** The main window's tabs along its foot. */
    FrameLayout tabs(int width, int height, String picked) {
        FrameLayout tabs = add(window, box(), feedId("BOTTOM_TABS_IDS"), 0, height - BAR, width, BAR);
        for (int i = 0; i < TABS.length; i++) {
            add(tabs, text(TABS[i]), tabId(TABS[i]), width * i / TABS.length, 0, width / TABS.length, BAR);
        }
        pick(picked);
        return tabs;
    }

    void pick(String picked) {
        for (String tab : TABS) window.findViewById(tabId(tab)).setSelected(tab.equals(picked));
    }

    private int tabId(String tab) {
        return id(FeedVisibility.class, tab + "_TAB_RESOURCE_NAMES");
    }

    /** Leaves {@code fragment} on its view the way AndroidX does, under some id of TikTok's. */
    static <V extends View> V page(V view, Object fragment) {
        view.setTag(0x7f0b0001, fragment);
        return view;
    }

    /** A page over the whole window with a list in it, below {@code top} and above the last {@code bottom}. */
    FrameLayout listPage(Object fragment, int width, int height, int top, int bottom) {
        FrameLayout page = page(add(window, box(), View.NO_ID, 0, 0, width, height), fragment);
        add(page, text("Title"), View.NO_ID, 60, 24, width - 120, top - 24);
        FrameLayout list = add(page, new ScrollingPage(activity), View.NO_ID, 0, top, width, height - top - bottom);
        for (int at = 0; at < height; at += 72) add(list, text("A row"), View.NO_ID, 0, at, width, 72);
        if (bottom > 0) add(page, text("Write something"), View.NO_ID, 12, height - bottom, width - 24, bottom);
        return page;
    }

    /** A profile, whose {@code header} and videos scroll together under its bar. */
    FrameLayout profile(Object fragment, int width, int height, int header, boolean videos) {
        FrameLayout page = page(add(window, box(), View.NO_ID, 0, 0, width, height), fragment);
        FrameLayout column = add(page, new ScrollingPage(activity), View.NO_ID, 0, HEAD, width, height - HEAD);
        add(column, picture(), View.NO_ID, width / 2 - 48, 0, 96, 96);
        add(column, text("@someone"), View.NO_ID, 0, 100, width, 24);
        add(column, text("A row of shortcuts"), View.NO_ID, 0, header - 90, width, 40);
        add(column, text("Videos"), View.NO_ID, 0, header - 40, width, 40);
        FrameLayout tab = page(add(column, box(), View.NO_ID, 0, header, width, height), new AwemeListFragmentImpl(activity));
        if (videos) {
            FrameLayout grid = add(tab, new ScrollingPage(activity), View.NO_ID, 0, 0, width, height);
            for (int i = 0; i < 12; i++) add(grid, picture(), View.NO_ID, i % 3 * width / 3, i / 3 * 160, width / 3, 160);
        } else {
            add(tab, text("No videos yet"), View.NO_ID, 0, 20, width, 24);
        }
        FrameLayout bar = add(page, box(), id(ProfileTopBar.class, "END_ROW_IDS"), width - 144, 24, 144, BAR);
        FrameLayout views = add(bar, box(), View.NO_ID, 0, 0, BAR, BAR);
        add(views, picture(), id(ProfileTopBar.class, "VIEWS_CAPSULE_IDS"), 8, 8, 32, 32);
        add(bar, picture(), View.NO_ID, 48, 0, BAR, BAR);
        add(bar, picture(), View.NO_ID, 96, 0, BAR, BAR);
        return page;
    }

    /** The photo, counts and bio of {@code profile}, as TikTok hands them to Hushfeed when it binds them. */
    void bindProfile(FrameLayout profile) {
        FrameLayout header = (FrameLayout) profile.getChildAt(0);
        LocalOtherProfiles.onHeaderAvatar(header.getChildAt(0), new Author());
        String[] words = {"Following", "Followers", "Likes"};
        for (int i = 0; i < words.length; i++) {
            FrameLayout count = add(header, box(), View.NO_ID, 48 + i * 90, 130, 84, 44);
            TextView number = add(count, text("12"), View.NO_ID, 0, 0, 84, 24);
            add(count, text(words[i]), View.NO_ID, 0, 24, 84, 20);
            LocalProfileCounts.styleCount(number, null);
        }
        CopyIds.onBio(add(header, text("I make videos"), View.NO_ID, 30, 190, 300, 30), "I make videos");
    }

    /** A row of TikTok's own in the Inbox, which is also what TikTok knows about it. */
    public static final class InboxRow {
        public final View itemView;
        public final InboxRow entranceCell = this;
        private final String name;

        InboxRow(View itemView, String name) {
            this.itemView = itemView;
            this.name = name;
        }

        public String itemUniqueId() {
            return "Archive".equals(name) ? "archive_entrance" : name;
        }

        public boolean isActivity() {
            return "Activity".equals(name);
        }
    }

    /** Puts TikTok's own rows in the place of the first chats in {@code inbox}. */
    void bindInbox(FrameLayout inbox, String... names) {
        ViewGroup list = (ViewGroup) inbox.getChildAt(inbox.getChildCount() - 1);
        for (int i = 0; i < names.length; i++) {
            list.getChildAt(i + 1).setVisibility(View.GONE);
            FrameLayout row = add(list, box(), View.NO_ID, 0, 110 + i * 72, list.getLayoutParams().width, 72);
            add(row, text(names[i]), View.NO_ID, 72, 12, 200, 48);
            if ("Message requests".equals(names[i])) {
                add(row, text("3"), id(InboxFilter.class, "MESSAGE_REQUESTS_IDS"), 300, 24, 24, 24);
            }
            InboxFilter.onRowBound(new InboxRow(row, names[i]), i, new InboxRow(row, names[i]));
        }
    }

    /** The chat in {@code room}, and over it Hushfeed's own buttons with the line about the room. */
    void bindLive(FrameLayout room) {
        LiveChat.onLoad(room.getChildAt(1), new Object());
        String[] words = {"Record", "Auto tap", "Room ID 12"};
        int[] ranks = {LiveRecordChip.STACK_RECORD, LiveRecordChip.STACK_AUTO_TAP, LiveRecordChip.STACK_ROOM_INFO};
        for (int i = 0; i < words.length; i++) {
            View button = add(window, text(words[i]), View.NO_ID, 240, 132 + i * 56, 112, 48);
            LiveRecordChip.markStacked(button, ranks[i], 132, 8);
        }
    }

    FrameLayout inbox(Object fragment, int width, int height) {
        FrameLayout page = page(add(window, box(), View.NO_ID, 0, 0, width, height), fragment);
        add(page, picture(), id(InboxFilter.class, "HEADER_ADD_PEOPLE_IDS"), 4, 24, BAR, BAR);
        add(page, text("Inbox"), View.NO_ID, width / 3, 24, width / 3, BAR);
        add(page, picture(), id(InboxFilter.class, "HEADER_SEARCH_IDS"), width - 52, 24, BAR, BAR);
        FrameLayout list = add(page, new ScrollingPage(activity), id(InboxFilter.class, "LIST_IDS"), 0, HEAD, width, height - HEAD);
        FrameLayout stories = add(list, box(), View.NO_ID, 0, 0, width, 110);
        add(stories, text("Create"), id(InboxFilter.class, "STORIES_TITLE_IDS"), 12, 80, 72, 20);
        for (int at = 110; at < height; at += 72) add(list, text("A chat"), View.NO_ID, 0, at, width, 72);
        return page;
    }

    /** A video and what TikTok lays over it. */
    void fill(FrameLayout cell, int width, int height) {
        add(cell, new TextureView(activity), View.NO_ID, 0, 0, width, height);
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

    /** The round button of TikTok's AI chat, which has no words on it and none read out for it. */
    FrameLayout tako(FrameLayout cell, int left, int top) {
        return button(cell, "TAKO_IDS", left, top, 36);
    }

    /** Lies over the video in the window, and not in the video's own cell. */
    FrameLayout autoScroll(int left, int top) {
        return button(window, "AUTO_SCROLL_IDS", left, top, 36);
    }

    FrameLayout searchIcon(int left, int top) {
        return button(window, "SEARCH_ICON_IDS", left, top, BAR);
    }

    private FrameLayout button(ViewGroup parent, String id, int left, int top, int size) {
        FrameLayout button = add(parent, box(), feedId(id), left, top, size, size);
        add(button, picture(), View.NO_ID, 6, 6, size - 12, size - 12);
        button.setOnClickListener(new TagTap());
        return button;
    }

    /** What's said in the video, in a strip as wide as the video that stays when nothing is said. */
    FrameLayout captions(FrameLayout cell, String words, int top) {
        FrameLayout strip = add(cell, box(), id(CaptionStyle.class, "BACKGROUND_IDS"), 0, top, cell.getLayoutParams().width, 32);
        add(strip, text(words), View.NO_ID, 60, 4, 200, 24);
        return strip;
    }

    /** How far the video has played. It lies in the window, not in the video's own cell. */
    FrameLayout progressBar(int top) {
        FrameLayout bar = add(window, box(), feedId("CLEAR_SEEK_BAR_IDS"), 0, top, ViewGroup.LayoutParams.MATCH_PARENT, 18);
        add(bar, picture(), View.NO_ID, 12, 8, 336, 2);
        return bar;
    }

    /** The button under a wide video, which TikTok hands to Hushfeed when it binds it. */
    TextView fullScreen(FrameLayout cell, int left, int top) {
        TextView button = add(cell, text("Full screen"), View.NO_ID, left, top, 110, 32);
        button.setOnClickListener(new TagTap());
        FeedOverlayControls.bindFullscreen(button);
        return button;
    }

    public static final class Params {
        public final Clip aweme = new Clip();
    }

    public static final class Clip {
        public final String aid = "clip";
        public final Author author = new Author();
    }

    public static final class Author {
        public final String uid = "creator", uniqueId = "creator";
    }

    /** Hushfeed's own button to block the creator, once TikTok says whose video plays. {@code setting} is its switch. */
    View blockButton(BooleanSetting setting) {
        Utils.setActivity(activity);
        setting.save(true);
        blockSetting = setting;
        BlockAuthorPatch.setCurrentVideoParams(new Params());
        BlockAuthorPatch.setPlayingAweme("clip");
        EditModeTestScreen.idle(50);
        return BlockAuthorOverlay.controls()[0];
    }

    /** As Hushfeed's own setting for it does. */
    void moveActionsToTheLeft(FrameLayout cell) {
        for (String button : new String[] {"AVATAR", "LIKE", "COMMENT", "FAVORITE", "SHARE", "MUSIC"}) {
            cell.findViewById(feedId(button + "_BUTTON_IDS")).setTranslationX(80 - cell.getLayoutParams().width);
        }
        cell.findViewById(feedId("ANCHOR_IDS")).setTranslationX(76);
    }

    /** Has TikTok listen to every button, picture and text there is, as if there were something behind each. */
    void listenToAll() {
        listen(window, false);
    }

    private static void listen(View view, boolean inButton) {
        boolean words = view instanceof ImageView || view instanceof TextView && ElementFinder.draws(view);
        boolean button = view.getId() != View.NO_ID && view.getLayoutParams().width > 0 && view.getLayoutParams().width <= 120;
        if (button || words && !inButton) view.setOnClickListener(new TagTap());
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) listen(group.getChildAt(i), inButton || view.isClickable());
    }

    /** A chip TikTok puts on some videos. Hushfeed has no setting about it. */
    FrameLayout tag(ViewGroup parent, String words, int left, int top) {
        FrameLayout tag = add(parent, box(), View.NO_ID, left, top, 120, 28);
        add(tag, picture(), View.NO_ID, 4, 4, 20, 20);
        add(tag, text(words), View.NO_ID, 28, 0, 92, 28);
        tag.setOnClickListener(new TagTap());
        return tag;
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
        lines.setTag("rows");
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
