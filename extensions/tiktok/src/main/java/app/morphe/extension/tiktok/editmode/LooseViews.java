/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds what a section shows besides the elements the sheet has settings for. */
final class LooseViews {
    private static final int MOST = 12;
    private static final int LEAST_DP = 16;
    /** How the tags start that Hushfeed puts on its own views. */
    private static final String[] OUR_TAGS = {"hushfeed_", "morphe_", "comment_search_", "comment_export_", "one_commenter_"};

    private final Set<View> taken = new HashSet<>();
    /** The views of elements whose settings are in patches this build doesn't have. */
    private final Map<View, Element> known = new HashMap<>();
    /** The views with something of their own to show, and where that's in sight. */
    private final Map<View, Rect> drawn = new LinkedHashMap<>();

    private LooseViews(ElementFinder found, Section section, Set<Element> offered) {
        for (Element element : found.views.keySet()) {
            for (View view : found.allOf(element)) {
                if (element.section == section && !offered.contains(element)) known.put(view, element);
                else taken.add(view);
            }
        }
    }

    /**
     * @param placed the outlines on the screen
     * @param offered the elements the sheet has settings for
     * @return the ones that can be tapped first, then in the order they're read
     */
    static List<LooseElement> find(ElementFinder found, Section section, Map<Section, Rect> placed, Set<Element> offered) {
        boolean takesRest = false;
        for (SectionBounds.Part part : found.rest) takesRest |= part.section == section && part.wanted == null;
        Rect pane = found.panes.get(section), area = takesRest ? pane : placed.get(section);
        List<LooseElement> elements = new ArrayList<>();
        if (area == null) return elements;

        View root = found.rootOf(section);
        LooseViews loose = new LooseViews(found, section, offered);
        loose.walk(root, pane);
        Set<Object> kinds = new HashSet<>();
        for (Map.Entry<View, List<View>> each : loose.leavesByElement(area).entrySet()) {
            View view = each.getKey();
            Rect at = ElementFinder.seenIn(view, pane);
            if (at == null || Math.min(at.width(), at.height()) < found.dp(LEAST_DP) || fills(at, area)) continue;
            Section owner = ownerOf(at, placed);
            if (owner != section && (owner != null || !takesRest)) continue;
            Element known = loose.known.get(view);
            // The rows of a list are all alike, so one of them stands for the others.
            if (view.getId() != View.NO_ID && !kinds.add(known != null ? known : view.getId())) continue;
            elements.add(new LooseElement(view, each.getValue(), at, area, known));
        }
        boolean fromRight = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        Collections.sort(elements, (one, other) -> {
            if (canTap(one.view) != canTap(other.view)) return canTap(one.view) ? -1 : 1;
            if (one.at.top != other.at.top) return Integer.compare(one.at.top, other.at.top);
            return fromRight ? Integer.compare(other.at.right, one.at.right) : Integer.compare(one.at.left, other.at.left);
        });
        return elements.size() > MOST ? elements.subList(0, MOST) : elements;
    }

    /** The section whose outline has the middle of {@code at} in it, or null between them. */
    @Nullable
    private static Section ownerOf(Rect at, Map<Section, Rect> placed) {
        for (Map.Entry<Section, Rect> each : placed.entrySet()) {
            if (each.getValue().contains(at.centerX(), at.centerY())) return each.getKey();
        }
        return null;
    }

    private void walk(View view, Rect pane) {
        Rect at = taken.contains(view) || isOurs(view) ? null : ElementFinder.seenIn(view, pane);
        if (at == null) return;
        if (view instanceof ViewGroup) {
            // A page can lie over another in the same window, and Android calls both visible.
            if (isOpaque(view)) dropBehind(at);
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) walk(((ViewGroup) view).getChildAt(i), pane);
        } else if (ElementFinder.draws(view) && !(view instanceof TextureView) && !(view instanceof SurfaceView)) {
            drawn.put(view, at);
        }
    }

    @SuppressWarnings("deprecation") // Nothing takes its place, and drawables still answer it.
    private static boolean isOpaque(View view) {
        Drawable background = view.getBackground();
        return background != null && view.getAlpha() == 1 && background.getOpacity() == PixelFormat.OPAQUE;
    }

    private void dropBehind(Rect cover) {
        for (Iterator<Rect> each = drawn.values().iterator(); each.hasNext(); ) {
            if (cover.contains(each.next())) each.remove();
        }
    }

    private Map<View, List<View>> leavesByElement(Rect area) {
        Set<View> around = new HashSet<>(), elsewhere = new HashSet<>(taken);
        elsewhere.addAll(known.keySet());
        for (View view : elsewhere) {
            for (ViewParent at = view.getParent(); at instanceof View; at = at.getParent()) around.add((View) at);
        }
        Map<View, List<View>> elements = new LinkedHashMap<>();
        for (View leaf : drawn.keySet()) {
            View element = elementOf(leaf, around, area);
            if (!elements.containsKey(element)) elements.put(element, new ArrayList<>());
            elements.get(element).add(leaf);
        }
        return elements;
    }

    /** What a tap on {@code leaf} would reach, unless that holds more than one element. */
    private View elementOf(View leaf, Set<View> around, Rect area) {
        for (Object at = leaf; at instanceof View; at = ((View) at).getParent()) if (known.containsKey(at)) return (View) at;
        for (View at = leaf; !around.contains(at); at = (View) at.getParent()) {
            Rect seen = canTap(at) ? ElementFinder.seenIn(at, area) : null;
            if (seen != null) return fills(seen, area) ? leaf : at;
            if (!(at.getParent() instanceof View)) break;
        }
        return leaf;
    }

    static boolean canTap(View view) {
        return view.isClickable() || view.isLongClickable();
    }

    private static boolean fills(Rect at, Rect area) {
        return ElementFinder.size(at) * 4 > ElementFinder.size(area) * 3;
    }

    private static boolean isOurs(View view) {
        if (view.getClass().getName().startsWith(ViewListeners.OURS)) return true;
        String tag = String.valueOf(view.getTag());
        for (String ours : OUR_TAGS) if (tag.startsWith(ours)) return true;
        // Hushfeed listens to some of TikTok's views as well, and those have an id.
        return view.getId() == View.NO_ID && ViewListeners.isOurs(ViewListeners.onClick(view));
    }
}
