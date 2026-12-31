/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.editmode.EditScreens.Screen;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything the TikTok screen shows now, in the layers it's drawn in. What a tap would reach is one
 * element with all that's in it, and a picture or a text that no tap is about is one by itself.
 */
final class ScreenElements {
    /** As far as Android counts a tap beside a small button as one on it. */
    private static final int TOUCH_DP = 48;
    /** What a section offers as tiles: no dividers, and no more than a strip can show. */
    private static final int LEAST_TILE_DP = 16, MOST_TILES = 12;
    /** A button has an icon and a word or two. With more in it, it's a card or a row. */
    private static final int MOST_IN_BUTTON = 3;
    /** How far from a section's elements a small button still belongs with them, and how small. */
    private static final int BESIDE_DP = 24, SMALL_DP = 64;
    /** How the tags start that Hushfeed puts on its own views. */
    private static final String[] OUR_TAGS = {"hushfeed_", "morphe_", "comment_search_", "comment_export_", "one_commenter_"};

    /** Where Compose draws all of its page. It has no views in it for the parts. */
    private static final String COMPOSE = "androidx.compose.ui.platform.AndroidComposeView";

    /** A view in sight, and the side of the screen it's on. */
    private static final class Seen {
        final Rect at, side;
        /** Its place in the order all of them are drawn in. */
        final int layer;
        /** Still being walked, so whatever covers it is a part of it. */
        boolean open = true;
        /** Whether it has something of its own to show, and how many with that are in it. */
        boolean shows;
        int showing;

        Seen(Rect at, Rect side, int layer) {
            this.at = at;
            this.side = side;
            this.layer = layer;
        }
    }

    /** As they're read, from the top and from the side the language starts on. */
    final List<ScreenElement> all;
    /** Where the video is in sight, which is behind everything else. */
    private final List<Rect> video = new ArrayList<>();
    private final ElementFinder found;
    private final Map<View, Element> known = new HashMap<>();
    /** The views around a known element. A tap on one of them isn't about the other things in it. */
    private final Set<View> around = new HashSet<>();
    /** In the order they're drawn. */
    private final Map<View, Seen> seen = new LinkedHashMap<>();
    private final Map<View, ScreenElement> elements = new LinkedHashMap<>();
    /** The side the walk is on: what the comments leave until it gets to them, then theirs, then all of it. */
    @Nullable private Rect side;
    private int layers;
    private boolean named;

    ScreenElements(ElementFinder found) {
        this.found = found;
        side = found.beside;
        for (Element element : found.views.keySet()) for (View view : found.allOf(element)) known.put(view, element);
        for (View view : known.keySet()) for (View at = parent(view); at != null; at = parent(at)) around.add(at);
        walk(found.window);
        for (Map.Entry<View, Seen> each : seen.entrySet()) {
            if (!each.getValue().shows) continue;
            for (View at = each.getKey(); at != null; at = parent(at)) if (seen.containsKey(at)) seen.get(at).showing++;
        }
        for (Map.Entry<View, Seen> each : seen.entrySet()) if (each.getValue().shows) add(each.getKey());
        for (View view : seen.keySet()) {
            boolean asks = known.containsKey(view) || ScreenElement.canTap(view);
            if (asks && seen.get(view).showing == 0 && !fills(view)) element(view);
        }
        all = new ArrayList<>(elements.values());
        boolean fromRight = found.window.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        Collections.sort(all, (one, other) -> one.at.top != other.at.top ? Integer.compare(one.at.top, other.at.top)
                : fromRight ? Integer.compare(other.at.right, one.at.right) : Integer.compare(one.at.left, other.at.left));
    }

    /** @return whether anything in {@code view} shows */
    private boolean walk(View view) {
        if (ElementFinder.hidden(view) || !known.containsKey(view) && !around.contains(view) && isOurs(view)) return false;
        if (view == found.panel) side = found.comments;
        Rect at = side == null ? null : ElementFinder.shownIn(view, side);
        Seen self = at == null ? null : new Seen(at, side, layers++);
        if (self != null) {
            // A page can lie over another in the same window, and Android calls both visible.
            if (isOpaque(view)) dropBehind(at);
            seen.put(view, self);
        }
        boolean shows = false;
        if (view instanceof ViewGroup) for (View child : asDrawn((ViewGroup) view)) shows |= walk(child);
        if (self != null) {
            self.open = false;
            if (isVideo(view, self)) video.add(at);
            else self.shows = !shows && !fills(view) && shows(view);
            shows |= self.shows;
        }
        // What's drawn after the comments lies over them.
        if (view == found.panel) side = found.area;
        return shows;
    }

    private static List<View> asDrawn(ViewGroup group) {
        List<View> children = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) children.add(group.getChildAt(i));
        Collections.sort(children, (one, other) -> Float.compare(one.getZ(), other.getZ()));
        return children;
    }

    private void dropBehind(Rect cover) {
        for (Iterator<Seen> each = seen.values().iterator(); each.hasNext(); ) {
            Seen behind = each.next();
            if (!behind.open && cover.contains(behind.at)) each.remove();
        }
    }

    @SuppressWarnings("deprecation") // Nothing takes its place, and drawables still answer it.
    private static boolean isOpaque(View view) {
        Drawable background = view.getBackground();
        return view.getAlpha() == 1 && (background != null && background.getOpacity() == PixelFormat.OPAQUE
                || view instanceof ImageView && view.isOpaque());
    }

    /** On a video's own page, also the still that's up before it plays, and the pictures of a photo post. */
    private boolean isVideo(View view, Seen self) {
        if (found.screen != Screen.VIDEO && found.screen != Screen.STORY && found.screen != Screen.LIVE) return false;
        if (view instanceof TextureView || view instanceof SurfaceView) return true;
        return view instanceof ImageView && self.at.width() * 4 >= self.side.width() * 3
                && self.at.height() * 4 >= self.side.height();
    }

    private static boolean shows(View view) {
        if (view instanceof ViewGroup) return isCompose(view) || paints(view);
        return view.getClass() == View.class ? ScreenElement.canTap(view) && paints(view) : ElementFinder.draws(view);
    }

    private static boolean isCompose(View view) {
        return view.getClass().getName().equals(COMPOSE);
    }

    @SuppressWarnings("deprecation")
    static boolean paints(View view) {
        Drawable background = view.getBackground();
        return background != null && !(background instanceof RippleDrawable)
                && background.getOpacity() != PixelFormat.TRANSPARENT;
    }

    private boolean fills(View view) {
        Seen self = seen.get(view);
        return ElementFinder.size(self.at) * 4 > ElementFinder.size(self.side) * 3;
    }

    /** Files a view that shows something under what a tap on it is about, and finds what else it's in. */
    private void add(View leaf) {
        View owner = ownerOf(leaf);
        ScreenElement whole = element(owner);
        whole.leaves.add(leaf);
        // A colored box with nothing in it is worth a tile to no one.
        whole.offered |= !(leaf instanceof ViewGroup) || isCompose(leaf);
        for (View at = leaf; at != owner; at = parent(at)) {
            boolean alone = whole.known == null ? at == leaf && isCard(owner)
                    : ScreenElement.canTap(at) && seen.containsKey(at) && ElementFinder.size(seen.get(at).at) * 2 < ElementFinder.size(whole.at);
            if (!alone) continue;
            ScreenElement part = element(at);
            part.whole = whole;
            part.leaves.add(leaf);
        }
        for (View at = parent(owner); at != null; at = parent(at)) {
            if (!seen.containsKey(at) || fills(at)) continue;
            boolean asks = known.containsKey(at) || ScreenElement.canTap(at);
            if (!asks && !paints(at)) continue;
            // With nothing else in it, it's the same thing with more room around it.
            if (!known.containsKey(at) && seen.get(at).showing == seen.get(owner).showing) whole.reach.union(seen.get(at).at);
            else if (!asks && owner == leaf) element(at).leaves.add(leaf);
            else element(at);
        }
    }

    /** What a tap on {@code leaf} reaches, unless that holds an element of its own as well. */
    private View ownerOf(View leaf) {
        for (View at = leaf; at != null; at = parent(at)) if (known.containsKey(at) && seen.containsKey(at)) return at;
        for (View at = leaf; at != null && !around.contains(at); at = parent(at)) {
            if (ScreenElement.canTap(at) && seen.containsKey(at)) return fills(at) ? leaf : at;
        }
        return leaf;
    }

    private boolean isCard(View view) {
        Rect at = seen.get(view).at;
        return seen.get(view).showing > MOST_IN_BUTTON && Math.min(at.width(), at.height()) > found.dp(TOUCH_DP);
    }

    private ScreenElement element(View view) {
        Element name = known.get(view);
        // The disc's frame, for the notes that float off it.
        if (name != null && !found.views.get(name).contains(view) && seen.containsKey(found.views.get(name).get(0))) {
            view = found.views.get(name).get(0);
        }
        ScreenElement element = elements.get(view);
        if (element == null) {
            Seen self = seen.get(view);
            Rect at = name == null ? null : ElementFinder.placeOf(view, self.side);
            element = new ScreenElement(view, at == null ? self.at : at, self.side, name);
            elements.put(view, element);
        }
        return element;
    }

    @Nullable
    private static View parent(View view) {
        return view.getParent() instanceof View ? (View) view.getParent() : null;
    }

    private static boolean isOurs(View view) {
        if (view.getClass().getName().startsWith(ViewListeners.OURS)) return true;
        String tag = String.valueOf(view.getTag());
        for (String ours : OUR_TAGS) if (tag.startsWith(ours)) return true;
        // Hushfeed listens to some of TikTok's views as well, and those have an id.
        return view.getId() == View.NO_ID && ViewListeners.isOurs(ViewListeners.onClick(view));
    }

    /**
     * What's at a point, the one on top first, then the small buttons it only just misses. Where one
     * shows nothing at the point, a smaller one that does comes before it. {@code set} has the
     * elements that settings are about, which come first among equals.
     */
    List<ScreenElement> at(int x, int y, Set<Element> set) {
        List<ScreenElement> hits = new ArrayList<>(), near = new ArrayList<>(), sorted = new ArrayList<>();
        for (ScreenElement element : all) {
            if (element.reach.contains(x, y) || layerAt(element, x, y) >= 0) hits.add(element);
            else if (isNear(element, x, y)) near.add(element);
        }
        Comparator<ScreenElement> smaller = (one, other) -> {
            int size = Long.compare(ElementFinder.size(one.at), ElementFinder.size(other.at));
            return size != 0 ? size : Boolean.compare(set.contains(other.known), set.contains(one.known));
        };
        Collections.sort(hits, (one, other) -> {
            int layer = Integer.compare(layerOf(other, x, y), layerOf(one, x, y));
            // One of the tabs is in the same layer as all of them, and the settings are about all of them.
            int name = Boolean.compare(other.known != null, one.known != null);
            return layer != 0 ? layer : name != 0 ? name : smaller.compare(one, other);
        });
        for (ScreenElement each : hits) {
            int to = sorted.size();
            while (to > 0 && isClear(sorted.get(to - 1), x, y) && smaller.compare(each, sorted.get(to - 1)) < 0) to--;
            sorted.add(to, each);
        }
        Collections.sort(near, (one, other) -> {
            int away = Long.compare(away(one.reach, x, y), away(other.reach, x, y));
            return away != 0 ? away : smaller.compare(one, other);
        });
        sorted.addAll(near);
        return sorted;
    }

    /** The highest layer {@code element} shows something in at a point, or -1. */
    private int layerAt(ScreenElement element, int x, int y) {
        int layer = -1;
        for (View leaf : element.leaves) {
            if (seen.get(leaf).at.contains(x, y)) layer = Math.max(layer, seen.get(leaf).layer);
        }
        return layer;
    }

    private int layerOf(ScreenElement element, int x, int y) {
        int layer = layerAt(element, x, y);
        return layer >= 0 ? layer : seen.get(element.view).layer;
    }

    /** Whether what's under {@code element} is all there is to see at a point. A view that draws itself may be empty. */
    private boolean isClear(ScreenElement element, int x, int y) {
        for (View leaf : element.leaves) {
            boolean sure = leaf instanceof TextView || leaf instanceof ImageView || paints(leaf);
            if (sure && seen.get(leaf).at.contains(x, y)) return false;
        }
        return !paints(element.view);
    }

    private boolean isNear(ScreenElement element, int x, int y) {
        if (element.known == null && !element.canTap()) return false;
        Rect touch = new Rect(element.reach);
        int least = found.dp(TOUCH_DP);
        touch.inset(-Math.max(0, least - touch.width() + 1) / 2, -Math.max(0, least - touch.height() + 1) / 2);
        return touch.contains(x, y);
    }

    /** Squared, from the edge of {@code rect}. */
    private static long away(Rect rect, int x, int y) {
        long across = Math.max(0, Math.max(rect.left - x, x - rect.right)), down = Math.max(0, Math.max(rect.top - y, y - rect.bottom));
        return across * across + down * down;
    }

    /** Where there's something to see or to tap. */
    List<Rect> places() {
        List<Rect> places = new ArrayList<>();
        for (ScreenElement element : all) places.add(element.at);
        return places;
    }

    /** The same without the empty parts of a view, or of a button around it. */
    List<Rect> drawn() {
        Set<View> views = new LinkedHashSet<>();
        for (ScreenElement element : all) {
            if (paints(element.view)) views.add(element.view);
            views.addAll(element.leaves);
        }
        List<Rect> drawn = new ArrayList<>();
        for (View view : views) drawn.add(DrawnPart.of(view, seen.get(view).at));
        return drawn;
    }

    boolean showsVideoAt(int x, int y) {
        for (Rect at : video) if (at.contains(x, y)) return true;
        return false;
    }

    /** Runs {@code then} once each has its name, which takes looking for TikTok's own words among theirs. */
    void name(Activity activity, Context context, TikTokLabels labels, Runnable then) {
        if (named) {
            then.run();
            return;
        }
        Set<String> texts = new HashSet<>();
        for (ScreenElement element : all) texts.addAll(element.texts());
        labels.find(activity, texts, words -> EditMode.guard(() -> {
            name(context, words);
            then.run();
        }));
    }

    /** Things of one kind share a name, such as the rows of a list. Others get a number where it's taken. */
    void name(Context context, Map<String, TikTokLabels.Label> words) {
        named = true;
        Map<String, List<Object>> kinds = new HashMap<>();
        for (boolean isKnown : new boolean[] {true, false}) {
            for (ScreenElement element : all) {
                if (element.known != null != isKnown) continue;
                element.readLabels(words);
                element.number = 0;
                String name = element.title(context);
                if (!kinds.containsKey(name)) kinds.put(name, new ArrayList<>());
                List<Object> same = kinds.get(name);
                if (!same.contains(element.kind())) same.add(element.kind());
                if (!isKnown) element.number = same.indexOf(element.kind()) + 1;
            }
        }
    }

    Section sectionOf(ScreenElement element, Map<Section, Rect> placed) {
        return element.known != null ? element.known.section
                : found.sectionAt(element.at.centerX(), element.at.centerY(), placed);
    }

    /**
     * What a section shows besides the elements that are {@code set}, once they have their names. The
     * ones that can be tapped come first. One stands for all that look the same, as the rows of a list do.
     */
    List<ScreenElement> besides(Context context, Section section, Map<Section, Rect> placed, Set<Element> set) {
        List<ScreenElement> besides = new ArrayList<>();
        Set<Object> groups = new HashSet<>();
        for (boolean canTap : new boolean[] {true, false}) {
            for (ScreenElement element : all) {
                if (!element.offered || element.canTap() != canTap || set.contains(element.known)
                        || Math.min(element.at.width(), element.at.height()) < found.dp(LEAST_TILE_DP)
                        || sectionOf(element, placed) != section) continue;
                if (groups.add(element.group(context))) besides.add(element);
            }
        }
        return besides.size() > MOST_TILES ? besides.subList(0, MOST_TILES) : besides;
    }

    /** Lets a section's outline take in a small button right beside it, where it can without touching anything else. */
    void join() {
        if (found.screen != Screen.VIDEO) return;
        Map<SectionBounds.Part, Rect> sections = new LinkedHashMap<>();
        for (SectionBounds.Part part : found.all()) {
            if (part.wanted != null && !part.section.isInComments()) sections.put(part, new Rect(part.wanted));
        }
        for (ScreenElement element : all) {
            boolean named = element.known == Element.TAKO || element.known == Element.AUTO_SCROLL;
            if (!named && (element.known != null || !element.canTap() || element.whole != null
                    || Math.max(element.at.width(), element.at.height()) > found.dp(SMALL_DP))) continue;
            SectionBounds.Part closest = null;
            for (SectionBounds.Part part : sections.keySet()) {
                if (named && part.section != element.known.section) continue;
                if (closest == null || away(sections.get(part), element.at) < away(sections.get(closest), element.at)) closest = part;
            }
            if (closest == null || away(sections.get(closest), element.at) > found.dp(BESIDE_DP)) continue;
            int line = found.dp(SectionOutlines.WIDTH_DP);
            Rect grown = new Rect(element.at);
            grown.inset(-line, -line);
            grown.union(closest.wanted);
            if (grown.intersect(closest.pane) && isFree(grown, closest, sections.keySet())) closest.add(element.at, line);
        }
        for (SectionBounds.Part part : found.rest) if (part.section == Section.VIDEO) addLoose(part);
    }

    /** What's in no other section, but for what's too large for the outline to go around. */
    private void addLoose(SectionBounds.Part video) {
        for (ScreenElement element : all) {
            boolean loose = element.at.width() * 2 <= video.pane.width() && element.at.height() * 2 <= video.pane.height();
            for (SectionBounds.Part part : found.all()) {
                if (part.core != null && Rect.intersects(part.core, element.at)) loose = false;
            }
            if (loose) video.elements.add(new Rect(element.at));
        }
    }

    /** From one edge to the other, the longer way of across and down. */
    private static int away(Rect one, Rect other) {
        return Math.max(Math.max(one.left - other.right, other.left - one.right),
                Math.max(one.top - other.bottom, other.top - one.bottom));
    }

    private boolean isFree(Rect grown, SectionBounds.Part part, Set<SectionBounds.Part> sections) {
        int gap = found.dp(SectionBounds.GAP_DP);
        for (SectionBounds.Part other : sections) {
            if (other != part && away(grown, other.wanted) < gap && away(part.wanted, other.wanted) >= gap) return false;
        }
        for (ScreenElement element : all) {
            if (!element.leaves.isEmpty() && Rect.intersects(grown, element.at) && !grown.contains(element.at)
                    && !Rect.intersects(part.wanted, element.at)) return false;
        }
        return true;
    }
}
