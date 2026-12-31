/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewStub;
import android.widget.ImageView;
import android.widget.Space;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.blockauthor.BlockAuthorOverlay;
import app.morphe.extension.tiktok.blockauthor.FeedVisibility;
import app.morphe.extension.tiktok.comment.CommentHeaderButtons;
import app.morphe.extension.tiktok.comment.CommentTools;
import app.morphe.extension.tiktok.editmode.EditScreens.Screen;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.feed.InvisibleControls;
import app.morphe.extension.tiktok.feed.PageUnderBar;
import app.morphe.extension.tiktok.feed.VideoOverlayHider;
import app.morphe.extension.tiktok.feed.VideoOverlayHider.Part;
import app.morphe.extension.tiktok.inbox.InboxFilter;
import app.morphe.extension.tiktok.interaction.PausedVideoButtons;
import app.morphe.extension.tiktok.live.LiveChat;
import app.morphe.extension.tiktok.live.LiveRecordChip;
import app.morphe.extension.tiktok.profile.ProfileParts;
import app.morphe.extension.tiktok.profile.ProfileTopBar;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The sections of the TikTok screen under edit mode and the views that are their elements, read off
 * the screen as it is now. Every position is in the coordinates of the screen's window.
 */
final class ElementFinder {
    /** The disc's own frame is twice as wide, for the notes that float off it. */
    private static final int DISC_DP = 64;
    /** Rows of one screen may overlap by a hairline. */
    private static final int SLOP_DP = 2;
    /** A shorter list is a row of shortcuts. */
    private static final int LIST_DP = 96;

    /** What {@link SectionBounds} places along the edges of its panes, then between them. */
    final List<SectionBounds.Part> edges = new ArrayList<>();
    final List<SectionBounds.Part> rest = new ArrayList<>();
    /** The sections a screen like this one has, even with nothing in sight in them now, each with its side of it. */
    final Map<Section, Rect> panes = new EnumMap<>(Section.class);
    /** Only elements in sight are in here. */
    final Map<Element, List<View>> views = new EnumMap<>(Element.class);
    /** The window without the system bars. */
    final Rect area;
    /** What's in front, or null when the comments leave no room for it. */
    @Nullable final Screen screen;
    /** Whether the profile in front is the user's. */
    boolean ownProfile;
    /** All of TikTok's views on this screen. */
    final View window;
    /** The open comments, and where they are. */
    @Nullable final View panel;
    @Nullable final Rect comments;
    /** What the comments leave of the screen, however little that is. */
    @Nullable final Rect beside;
    /** All there is to see on the screen, whether or not edit mode knows what it is. */
    final ScreenElements elements;
    private final Activity activity;
    private final List<View> discFrames;

    ElementFinder(Activity activity) {
        this.activity = activity;
        window = activity.getWindow().getDecorView();
        Rect bars = SystemBarInsets.behindKeyboard(window);
        area = new Rect(bars.left, bars.top, window.getWidth() - bars.right, window.getHeight() - bars.bottom);
        Map<Part, List<View>> parts = VideoOverlayHider.parts(activity);
        discFrames = parts.get(Part.DISC);
        panel = commentPanel();
        comments = panel == null ? null : seenIn(panel, area);
        int least = dp(SectionBounds.LEAST_DP);
        beside = comments == null ? area
                : FreeSpace.largest(area, Collections.singletonList(comments), 0, least, Collections.emptyList());
        boolean room = beside != null && (comments == null || beside.width() >= least && beside.height() >= least);
        screen = room ? screen(beside) : null;
        if (screen == Screen.VIDEO) addVideo(parts, beside);
        else if (screen != null) addPage(parts, beside, screen);
        if (comments != null) addComments(parts, comments);
        elements = new ScreenElements(this);
        elements.join();
    }

    /** Every section on the screen, whether or not there's room for its outline. */
    List<SectionBounds.Part> all() {
        List<SectionBounds.Part> parts = new ArrayList<>(edges);
        parts.addAll(rest);
        return parts;
    }

    /** The section a point belongs to. Between the outlines that's the one that takes the rest. */
    @Nullable
    Section sectionAt(int x, int y, Map<Section, Rect> placed) {
        for (Map.Entry<Section, Rect> each : placed.entrySet()) if (each.getValue().contains(x, y)) return each.getKey();
        Section section = null;
        for (SectionBounds.Part part : all()) {
            // Where the comments leave a strip too narrow for a section, theirs are the closest.
            if (section != null && !part.pane.contains(x, y)) continue;
            if (part.wanted != null && part.wanted.contains(x, y)) return part.section;
            if (section == null || part.wanted == null) section = part.section;
        }
        return section;
    }

    private Screen screen(Rect pane) {
        if (FeedVisibility.isStoryVisible(activity)) return Screen.STORY;
        List<String> pages = Pages.inFront(window, pane);
        pages.add(activity.getClass().getName());
        // Comes first, since an opened video's window still says it's on the feed on its creator's profile.
        Screen known = Screen.of(pages);
        if (known != null) return known;
        if (showsVideo()) return Screen.VIDEO;
        if (isPicked(FeedVisibility.inboxTabView(activity))) return Screen.INBOX;
        if (isPicked(FeedVisibility.profileTabView(activity))) return Screen.PROFILE;
        return Screen.OTHER;
    }

    private boolean showsVideo() {
        if (FeedVisibility.isFeedWindow(activity) && FeedVisibility.isOnFeed(activity)
                && !FeedVisibility.onTopTabWithoutVideos(activity)) return true;
        // The Friends tab at the bottom and playlists play theirs in the same kind of pager.
        return FeedVisibility.playbackPage(activity) instanceof View;
    }

    private boolean isPicked(@Nullable View tab) {
        return tab != null && tab.isSelected() && seenIn(tab, area) != null;
    }

    /** The sheet spans the whole window, with a plain view over the video and the comments in the rest. */
    @Nullable
    private View commentPanel() {
        View sheet = FeedVisibility.openCommentSheet(activity);
        if (!(sheet instanceof ViewGroup)) return sheet;
        View panel = sheet;
        long largest = 0;
        for (int i = 0; i < ((ViewGroup) sheet).getChildCount(); i++) {
            View child = ((ViewGroup) sheet).getChildAt(i);
            Rect at = child instanceof ViewGroup ? seenIn(child, area) : null;
            if (at == null || size(at) <= largest) continue;
            largest = size(at);
            panel = child;
        }
        return panel;
    }

    private void addVideo(Map<Part, List<View>> parts, Rect pane) {
        for (Section section : new Section[] {Section.VIDEO_ACTIONS, Section.VIDEO_INFO, Section.TOP_BAR,
                Section.BOTTOM_BAR, Section.VIDEO}) panes.put(section, pane);
        for (Part part : new Part[] {Part.AVATAR, Part.LIKE, Part.COMMENT, Part.FAVORITES, Part.SHARE}) {
            put(Element.valueOf(part.name()), parts.get(part));
        }
        List<View> disc = new ArrayList<>();
        for (View leaf : leaves(discFrames, null)) {
            if (Math.max(leaf.getWidth(), leaf.getHeight()) <= dp(DISC_DP)) disc.add(leaf);
        }
        put(Element.DISC, disc);
        List<View> counts = new ArrayList<>(parts.get(Part.LIKE_COUNT));
        counts.addAll(parts.get(Part.COMMENT_COUNT));
        counts.addAll(parts.get(Part.FAVORITES_COUNT));
        counts.addAll(parts.get(Part.SHARE_COUNT));
        put(Element.COUNTS, counts);

        List<View> info = parts.get(Part.INFO);
        List<View> names = within(info, parts.get(Part.TITLE));
        // A photo post's own title comes after the name and has the same id.
        put(Element.CREATOR, names.subList(0, Math.min(1, names.size())));
        put(Element.DATE, within(info, parts.get(Part.DATE)));
        put(Element.CAPTION, within(info, parts.get(Part.CAPTION)));
        put(Element.MUSIC, parts.get(Part.MUSIC));

        add(edges, Section.BOTTOM_BAR, pane, bottomBar(parts));
        add(edges, Section.TOP_BAR, pane, topBar(parts));
        List<View> actions = new ArrayList<>();
        for (Element element : Element.values()) {
            if (element.section == Section.VIDEO_ACTIONS && views.containsKey(element)) actions.addAll(views.get(element));
        }
        add(rest, Section.VIDEO_ACTIONS, pane, actions);
        // Not always right above the others, so it's in their outline only where it fits there.
        put(Element.TAKO, parts.get(Part.TAKO));
        // The info's frame is as wide as the screen, so only what's written in it counts.
        add(rest, Section.VIDEO_INFO, pane, leaves(info, null));
        rest.add(new SectionBounds.Part(Section.VIDEO, pane, null));
        List<View> captions = new ArrayList<>();
        // TikTok leaves their strip standing where nothing is said.
        for (View strip : parts.get(Part.CAPTIONS)) {
            if (!leaves(Collections.singletonList(strip), null).isEmpty()) captions.add(strip);
        }
        put(Element.CAPTIONS, captions);
        put(Element.PROGRESS_BAR, parts.get(Part.SEEK_BAR));
        put(Element.FULL_SCREEN, parts.get(Part.FULL_SCREEN));
        List<View> buttons = new ArrayList<>(Arrays.asList(BlockAuthorOverlay.controls()));
        buttons.addAll(Arrays.asList(PausedVideoButtons.buttons()));
        buttons.add(InvisibleControls.button());
        put(Element.VIDEO_BUTTONS, here(buttons));
    }

    /** Hushfeed remembers its own buttons from the last screen that had them, too. */
    private List<View> here(List<View> views) {
        List<View> here = new ArrayList<>();
        for (View view : views) if (view != null && view.getRootView() == window) here.add(view);
        return here;
    }

    private List<View> topBar(Map<Part, List<View>> parts) {
        put(Element.TABS, parts.get(Part.TABS));
        put(Element.LIVE_BUTTON, parts.get(Part.LIVE_BUTTON));
        put(Element.SEARCH, parts.get(Part.SEARCH_ICON));
        List<View> opened = parts.get(Part.OPENED_TOP_BAR);
        put(Element.OPENED_BACK, within(opened, parts.get(Part.OPENED_BACK)));
        put(Element.OPENED_SEARCH, within(opened, parts.get(Part.OPENED_SEARCH)));
        put(Element.AUTO_SCROLL, parts.get(Part.AUTO_SCROLL));
        List<View> following = new ArrayList<>(parts.get(Part.STORIES));
        following.addAll(parts.get(Part.STORY_COUNT));
        put(Element.FOLLOWING_ROW, following);
        List<View> top = new ArrayList<>(parts.get(Part.TABS));
        top.addAll(parts.get(Part.LIVE_BUTTON));
        top.addAll(parts.get(Part.SEARCH_ICON));
        top.addAll(opened);
        top.addAll(following);
        return top;
    }

    private List<View> bottomBar(Map<Part, List<View>> parts) {
        put(Element.HOME_TAB, Collections.singletonList(FeedVisibility.homeTabView(activity)));
        put(Element.INBOX_TAB, Collections.singletonList(FeedVisibility.inboxTabView(activity)));
        List<View> bars = new ArrayList<>(parts.get(Part.COMMENT_BAR));
        bars.addAll(parts.get(Part.MESSAGE_BAR));
        put(Element.COMMENT_BAR, bars);
        put(Element.SEARCH_BAR, parts.get(Part.SEARCH_BAR));
        List<View> bottom = new ArrayList<>(bars);
        bottom.addAll(parts.get(Part.BOTTOM_TABS));
        bottom.addAll(parts.get(Part.SOUND_BAR));
        bottom.addAll(parts.get(Part.SEARCH_BAR));
        return bottom;
    }

    /** A screen that isn't the feed's or an opened video's. The feed's own bars stay around some of them. */
    private void addPage(Map<Part, List<View>> parts, Rect pane, Screen screen) {
        if (screen.top == null) {
            panes.put(screen.content, pane);
            rest.add(new SectionBounds.Part(screen.content, pane, null));
            if (screen != Screen.LIVE) return;
            put(Element.LIVE_CHAT, here(LiveChat.chats()));
            ViewGroup content = window.findViewById(android.R.id.content);
            put(Element.LIVE_BUTTONS, LiveRecordChip.stackedIn(content, false));
            put(Element.ROOM_ID, LiveRecordChip.stackedIn(content, true));
            return;
        }
        Rect page = new Rect(pane);
        if (inSight(parts.get(Part.BOTTOM_TABS), pane)) {
            panes.put(Section.BOTTOM_BAR, pane);
            // The page can go on under a see-through bar.
            page.bottom = add(edges, Section.BOTTOM_BAR, pane, bottomBar(parts)).top;
        }
        if (screen == Screen.OTHER && inSight(parts.get(Part.TABS), page)) {
            panes.put(Section.TOP_BAR, new Rect(page));
            page.top = add(edges, Section.TOP_BAR, new Rect(page), topBar(parts)).bottom;
        }
        addAround(window, page, screen.top, screen.content, screen.bottom);
        if (screen == Screen.PROFILE) {
            put(Element.PROFILE_PHOTO, ProfileParts.in(window, ProfileParts.Part.PHOTO));
            put(Element.PROFILE_COUNTS, ProfileParts.in(window, ProfileParts.Part.COUNT));
            put(Element.PROFILE_BIO, ProfileParts.in(window, ProfileParts.Part.BIO));
            View[] buttons = ProfileTopBar.buttons(window);
            ownProfile = buttons[0] != null;
            put(Element.PROFILE_VIEWS, Collections.singletonList(buttons[0]));
            put(Element.ADD_FRIENDS, Collections.singletonList(buttons[1]));
        } else if (screen == Screen.INBOX) {
            View[] buttons = InboxFilter.headerButtons(activity);
            put(Element.ADD_PEOPLE, Collections.singletonList(buttons[0]));
            put(Element.INBOX_SEARCH, Collections.singletonList(buttons[1]));
            put(Element.ACTIVITY_STATUS, Collections.singletonList(buttons[2]));
            View[] rows = InboxFilter.namedRows(activity);
            put(Element.INBOX_ACTIVITY, Collections.singletonList(rows[0]));
            put(Element.MESSAGE_REQUESTS, Collections.singletonList(rows[1]));
            put(Element.ARCHIVE, Collections.singletonList(rows[2]));
            panes.put(Section.INBOX_STORIES, page);
            View stories = InboxFilter.storiesTray(activity);
            if (stories != null) add(edges, Section.INBOX_STORIES, page, Collections.singletonList(stories));
        }
    }

    private static boolean inSight(List<View> views, Rect pane) {
        for (View view : views) if (seenIn(view, pane) != null) return true;
        return false;
    }

    private void addComments(Map<Part, List<View>> parts, Rect pane) {
        addAround(panel, pane, Section.COMMENT_HEADER, Section.COMMENT_LIST, Section.COMMENT_BOX);
        List<View> sheet = Collections.singletonList(panel);
        int[] buttons = CommentHeaderButtons.buttonIds(activity), controls = CommentTools.controlIds(activity);
        put(Element.COMMENT_CLOSE, withId(panel, buttons[0]));
        put(Element.COMMENT_EXPAND, withId(panel, buttons[1]));
        put(Element.COMMENT_AVATAR, withId(panel, controls[0]));
        put(Element.COMMENT_LIKE, withId(panel, controls[1]));
        put(Element.COMMENT_DISLIKE, withId(panel, controls[2]));
        put(Element.COMMENT_NAME, within(sheet, parts.get(Part.TITLE)));
    }

    /** Splits a pane by its largest list: what's above it, the list, and what's below. */
    private void addAround(View root, Rect pane, Section top, Section content, @Nullable Section bottom) {
        for (Section section : new Section[] {top, content, bottom}) if (section != null) panes.put(section, pane);
        ViewGroup list = largestList(root, pane);
        if (list == null && top == Section.PROFILE_HEADER) {
            // One with no videos, or none in sight yet.
            rest.add(new SectionBounds.Part(top, pane, null));
            return;
        }
        if (list != null) {
            Rect middle = seenIn(list, pane);
            Rect above = new Rect(pane.left, pane.top, pane.right, pane.top);
            Rect below = new Rect(pane.left, pane.bottom, pane.right, pane.bottom);
            List<Rect> aboveList = new ArrayList<>(), belowList = new ArrayList<>();
            for (View leaf : leaves(Collections.singletonList(root), list)) {
                Rect at = seenIn(leaf, pane);
                if (at == null) continue;
                if (at.bottom <= middle.top + dp(SLOP_DP)) {
                    above.bottom = Math.max(above.bottom, at.bottom);
                    aboveList.add(at);
                } else if (at.top >= middle.bottom - dp(SLOP_DP)) {
                    below.top = Math.min(below.top, at.top);
                    belowList.add(at);
                }
            }
            if (bottom != null && !below.isEmpty()) addStrip(edges, bottom, pane, below, belowList);
            // Edit mode's bar goes between the parts of one as tall as a profile's, and not under all of it.
            boolean tall = above.height() > pane.height() / 4;
            if (!above.isEmpty()) addStrip(tall ? rest : edges, top, pane, above, aboveList);
        }
        rest.add(new SectionBounds.Part(content, pane, null));
    }

    private static void addStrip(List<SectionBounds.Part> parts, Section section, Rect pane, Rect strip, List<Rect> elements) {
        SectionBounds.Part part = new SectionBounds.Part(section, pane, strip);
        part.elements.addAll(elements);
        parts.add(part);
    }

    private void put(Element element, List<View> found) {
        List<View> shown = new ArrayList<>();
        for (View view : found) if (view != null && seenIn(view, panes.get(element.section)) != null) shown.add(view);
        if (!shown.isEmpty()) views.put(element, shown);
    }

    /** Its views, and around the disc the frame that also holds the notes that float off it. */
    List<View> allOf(Element element) {
        List<View> all = new ArrayList<>(views.get(element));
        if (element == Element.DISC) all.addAll(discFrames);
        return all;
    }

    /** Where {@code element} is now, once for each of its views still in sight. */
    List<Rect> placesOf(Element element) {
        List<Rect> places = new ArrayList<>();
        if (!views.containsKey(element)) return places;
        for (View view : views.get(element)) {
            Rect at = placeOf(view, panes.get(element.section));
            if (at != null) places.add(at);
        }
        return places;
    }

    /** Where {@code view} is, or for one laid out over the whole page only what shows of it. */
    @Nullable
    static Rect placeOf(View view, Rect pane) {
        Rect at = seenIn(view, pane);
        if (at == null || at.height() <= pane.height() / 2) return at;
        Rect drawn = new Rect();
        for (View leaf : leaves(Collections.singletonList(view), null)) {
            Rect each = seenIn(leaf, pane);
            if (each != null) drawn.union(each);
        }
        return drawn.isEmpty() ? null : drawn;
    }

    /** @return what the section covers, which is nothing when none of {@code covered} is in sight */
    private Rect add(List<SectionBounds.Part> parts, Section section, Rect pane, List<View> covered) {
        SectionBounds.Part part = new SectionBounds.Part(section, pane, new Rect());
        for (View view : covered) {
            // An opened video's comment bar is laid out over the whole page, with the bar at its foot.
            Rect at = placeOf(view, pane);
            if (at != null) part.add(at, dp(SectionOutlines.WIDTH_DP));
        }
        if (!part.elements.isEmpty()) parts.add(part);
        return part.wanted;
    }

    /** The part of {@code view} in sight within {@code pane}, or null. */
    @Nullable
    static Rect seenIn(View view, Rect pane) {
        for (ViewParent at = view.getParent(); at instanceof View; at = at.getParent()) if (hidden((View) at)) return null;
        return shownIn(view, pane);
    }

    /** The same for a view that nothing around it hides. */
    @Nullable
    static Rect shownIn(View view, Rect pane) {
        Rect rect = new Rect();
        return !hidden(view) && view.getGlobalVisibleRect(rect) && rect.intersect(pane) ? rect : null;
    }

    static boolean hidden(View view) {
        return view.getVisibility() != View.VISIBLE || view.getAlpha() == 0;
    }

    /** The views under {@code roots} that draw something of their own, without those in {@code except}. */
    static List<View> leaves(List<View> roots, @Nullable View except) {
        List<View> found = new ArrayList<>();
        for (View root : roots) collectLeaves(root, except, found);
        return found;
    }

    private static void collectLeaves(View view, @Nullable View except, List<View> found) {
        if (view == except || hidden(view)) return;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectLeaves(group.getChildAt(i), except, found);
        } else if (draws(view)) {
            found.add(view);
        }
    }

    static boolean draws(View view) {
        if (view instanceof TextView) return ((TextView) view).length() > 0 || ((TextView) view).getHint() != null;
        if (view instanceof ImageView) return ((ImageView) view).getDrawable() != null || view.getBackground() != null;
        return view.getClass() != View.class && !(view instanceof Space) && !(view instanceof ViewStub);
    }

    /**
     * The list that covers the most of {@code pane}, the one in front if two do. A page that scrolls
     * with pages of its own in it, as a profile does with its videos, is never the list.
     */
    @Nullable
    private ViewGroup largestList(View view, Rect pane) {
        if (!(view instanceof ViewGroup) || hidden(view)) return null;
        Rect own = seenIn(view, pane);
        if (own == null || own.height() < dp(LIST_DP)) return null;
        ViewGroup group = (ViewGroup) view, largest = null;
        long most = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup list = largestList(group.getChildAt(i), pane);
            if (list == null || size(seenIn(list, pane)) < most) continue;
            largest = list;
            most = size(seenIn(list, pane));
        }
        return most * 2 < size(own) && PageUnderBar.isList(group) && !Pages.areIn(group) ? group : largest;
    }

    static long size(Rect rect) {
        return (long) rect.width() * rect.height();
    }

    private static List<View> within(List<View> roots, List<View> views) {
        List<View> inside = new ArrayList<>();
        for (View view : views) {
            for (ViewParent at = view.getParent(); at instanceof View; at = at.getParent()) {
                if (!roots.contains(at)) continue;
                inside.add(view);
                break;
            }
        }
        return inside;
    }

    private static List<View> withId(View root, int id) {
        List<View> found = new ArrayList<>();
        if (id != 0) collectId(root, id, found);
        return found;
    }

    private static void collectId(View view, int id, List<View> found) {
        if (view.getId() == id) found.add(view);
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) collectId(((ViewGroup) view).getChildAt(i), id, found);
    }

    int dp(int dp) {
        return SettingsUi.dp(activity, dp);
    }
}
