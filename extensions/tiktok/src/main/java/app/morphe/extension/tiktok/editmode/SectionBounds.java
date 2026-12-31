/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.graphics.Point;
import android.graphics.Rect;
import android.util.Size;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Places the section outlines, their names and edit mode's own bar. None of them is over another, and
 * the bar and the names cover something of TikTok's only where there's no place that doesn't.
 */
final class SectionBounds {
    static final int GAP_DP = 6;
    static final int LEAST_DP = 48;
    /** Between the bar and the sides of the screen. */
    private static final int SIDE_DP = 8;
    /** The bar goes as high as it can, and only then to the middle. */
    private static final int HIGH_FIRST = 10_000;

    /** A section to outline, in the order they're placed. */
    static final class Part {
        final Section section;
        final Rect pane;
        /** What the outline goes around, or null for the largest room the others leave. */
        @Nullable final Rect core;
        /** The same with room for the outline's line, which it only gets where no other section is that close. */
        @Nullable final Rect wanted;
        /** What the outline has all of or nothing of, where there's a choice. */
        final List<Rect> elements = new ArrayList<>();

        Part(Section section, Rect pane, @Nullable Rect core) {
            this.section = section;
            this.pane = pane;
            this.core = core;
            wanted = core == null ? null : new Rect(core);
        }

        void add(Rect element, int line) {
            Rect padded = new Rect(element);
            padded.inset(-line, -line);
            core.union(element);
            wanted.union(padded);
            if (!core.intersect(pane)) core.setEmpty();
            if (!wanted.intersect(pane)) wanted.setEmpty();
            elements.add(new Rect(element));
        }
    }

    /** How large edit mode's own things are with their words in them, the size to use where it fits first. */
    interface Sizes {
        List<Size> ofBar(int most);

        List<Size> ofName(Section section, int most);
    }

    /** A section too small to tap, with no room to grow, isn't in here. */
    final Map<Section, Rect> outlines = new EnumMap<>(Section.class);
    /** In each outline, or on its edge. */
    final Map<Section, Rect> names = new EnumMap<>(Section.class);
    /** Empty where there's no room for any of this. */
    final Rect bar = new Rect();
    private final List<Part> all = new ArrayList<>();
    private final List<Rect> taken = new ArrayList<>();
    private final List<Rect> shown;
    private final Sizes sizes;
    private final boolean fromRight;
    private final int gap, least, line, side, hair;

    /**
     * The {@code edges} run along the top and bottom of a pane, and the {@code rest} lie between them.
     *
     * @param shown everything there is to see on the screen, whether or not it's in a section
     */
    SectionBounds(List<Part> edges, List<Part> rest, List<Rect> shown, Sizes sizes, float density, boolean fromRight) {
        this.shown = shown;
        this.sizes = sizes;
        this.fromRight = fromRight;
        gap = Math.round(GAP_DP * density);
        least = Math.round(LEAST_DP * density);
        line = Math.round(SectionOutlines.WIDTH_DP * density);
        side = Math.round(SIDE_DP * density);
        hair = Math.max(1, Math.round(density));
        all.addAll(edges);
        all.addAll(rest);
        place(edges);
        Map<Rect, List<Size>> rooms = new LinkedHashMap<>();
        for (Part part : rest) {
            Rect room = new Rect(part.pane);
            room.inset(side, 0);
            if (!rooms.containsKey(room)) rooms.put(room, sizes.ofBar(room.width()));
        }
        placeBar(rooms);
        if (bar.isEmpty()) return;
        if (FreeSpace.touches(bar, taken)) {
            // Too little height for all of it, so the edges get what the bar leaves.
            taken.clear();
            outlines.clear();
            names.clear();
            taken.add(bar);
            place(edges);
        } else {
            taken.add(bar);
        }
        place(rest);
    }

    private void place(List<Part> parts) {
        for (Part part : parts) {
            Rect outline = part.core == null ? rest(part) : around(part);
            if (outline == null) continue;
            Rect name = name(part, outline);
            outlines.put(part.section, outline);
            names.put(part.section, name);
            taken.add(outline);
            if (!outline.contains(name)) taken.add(name);
        }
    }

    /** The largest room the others leave that runs through nothing loose. */
    @Nullable
    private Rect rest(Part part) {
        Rect room = uncut(part, part.pane, gap);
        if (room == null || Math.min(room.width(), room.height()) < least) {
            room = FreeSpace.largest(part.pane, taken, gap, least, Collections.emptyList());
        }
        return room == null ? null : grown(room, part.pane, taken, gap);
    }

    /** Around the section's elements. Where another section is close, the two share the room between them. */
    @Nullable
    private Rect around(Part part) {
        Rect within = new Rect(part.wanted);
        if (!within.intersect(part.pane)) return null;
        for (Part other : all) if (other != part && isAround(other)) endHalfway(within, part.core, other.core);
        Rect outline = uncut(part, within, 0);
        // With each of them in part under something else, a piece of one is better than none.
        if (outline == null) outline = FreeSpace.largest(within, taken, 0, least, Collections.emptyList());
        if (outline == null) return null;
        List<Rect> kept = new ArrayList<>(taken);
        for (Part other : all) {
            if (other == part || !isAround(other)) continue;
            kept.add(Rect.intersects(other.wanted, outline) ? other.core : other.wanted);
        }
        for (Rect each : part.elements) if (!outline.contains(each)) kept.add(each);
        Rect grown = grown(outline, part.pane, kept, gap);
        return grown == null ? grown(outline, part.pane, kept, 0) : grown;
    }

    private static boolean isAround(Part part) {
        return part.core != null && !part.core.isEmpty();
    }

    private void endHalfway(Rect within, Rect core, Rect other) {
        int across = Math.max(other.left - core.right, core.left - other.right);
        int down = Math.max(other.top - core.bottom, core.top - other.bottom);
        if (Math.max(across, down) < 0) return;
        int half = Math.max(0, Math.max(across, down) - hair) / 2;
        if (across > down && other.left >= core.right) within.right = Math.min(within.right, core.right + half);
        else if (across > down) within.left = Math.max(within.left, core.left - half);
        else if (other.top >= core.bottom) within.bottom = Math.min(within.bottom, core.bottom + half);
        else within.top = Math.max(within.top, core.top - half);
    }

    /** The largest free room that cuts none of the section's elements, or null when it can't hold any that it has to. */
    @Nullable
    private Rect uncut(Part part, Rect within, int apart) {
        List<Rect> kept = new ArrayList<>(), held = part.core == null ? Collections.emptyList() : part.elements;
        for (Rect each : taken) kept.add(new Rect(each.left - apart, each.top - apart, each.right + apart, each.bottom + apart));
        while (true) {
            Rect room = FreeSpace.largest(within, kept, 0, least, held);
            if (room == null) return null;
            int before = kept.size();
            boolean holds = held.isEmpty();
            for (Rect each : part.elements) {
                if (Rect.intersects(room, each) && !room.contains(each)) kept.add(each);
                else holds |= room.contains(each);
            }
            if (kept.size() == before) return holds ? room : null;
        }
    }

    private void placeBar(Map<Rect, List<Size>> rooms) {
        List<Rect> placed = new ArrayList<>(shown);
        placed.addAll(taken);
        for (List<Rect> kept : Arrays.asList(placed, shown)) {
            for (int apart : new int[] {gap, 0}) {
                for (Rect room : rooms.keySet()) if (placeBar(room, rooms.get(room), kept, apart)) return;
            }
        }
        int least = Integer.MAX_VALUE;
        for (Rect room : rooms.keySet()) {
            for (Size size : rooms.get(room)) {
                Rect at = FreeSpace.leastCovering(room, size, shown, middle(room, size), HIGH_FIRST);
                if (at == null || FreeSpace.covered(at, shown) >= least) continue;
                least = FreeSpace.covered(at, shown);
                bar.set(at);
            }
        }
    }

    /** In the place nearest the top. The size that ends higher wins, since it leaves more to the sections. */
    private boolean placeBar(Rect room, List<Size> fitting, List<Rect> kept, int apart) {
        Rect best = null;
        for (Size size : fitting) {
            Rect at = FreeSpace.nearest(room, size, kept, apart, middle(room, size), HIGH_FIRST);
            if (at != null && (best == null || at.bottom < best.bottom)) best = at;
        }
        if (best != null) bar.set(best);
        return best != null;
    }

    private static Point middle(Rect room, Size size) {
        return new Point(room.centerX() - size.getWidth() / 2, room.top);
    }

    /** In a free spot in the outline or on its edge, the nearest to the corner it's read from. */
    private Rect name(Part part, Rect outline) {
        Rect inside = new Rect(outline);
        inside.inset(line, line);
        List<Rect> kept = new ArrayList<>(shown);
        kept.addAll(taken);
        for (Part other : all) if (other != part && isAround(other)) kept.add(other.core);
        List<Size> fitting = sizes.ofName(part.section, inside.width());
        Rect best = null;
        for (int apart : new int[] {hair, 0}) {
            long least = Long.MAX_VALUE;
            for (Size size : fitting) {
                // As far out as still touches the line.
                Rect room = new Rect(inside.left, outline.top + hair - size.getHeight(),
                        inside.right, outline.bottom - hair + size.getHeight());
                Point corner = corner(inside, size);
                Rect at = room.intersect(part.pane) ? FreeSpace.nearest(room, size, kept, apart, corner, 1) : null;
                if (at == null || FreeSpace.away(at, corner, 1) >= least) continue;
                least = FreeSpace.away(at, corner, 1);
                best = at;
            }
            if (best != null) return best;
        }
        for (Size size : fitting) {
            Rect at = FreeSpace.leastCovering(inside, size, shown, corner(inside, size), 1);
            if (at == null || best != null && FreeSpace.covered(at, shown) >= FreeSpace.covered(best, shown)) continue;
            best = at;
        }
        return best == null ? inside : best;
    }

    private Point corner(Rect inside, Size size) {
        return new Point(fromRight ? inside.right - size.getWidth() : inside.left, inside.top);
    }

    /** {@code small} stretched to the least size on both sides, {@code apart} from what's {@code kept}, or null. */
    @Nullable
    private Rect grown(Rect small, Rect pane, List<Rect> kept, int apart) {
        for (boolean wideFirst : new boolean[] {true, false}) {
            Rect grown = new Rect(small);
            boolean fits = wideFirst ? widen(grown, pane, kept, apart) && heighten(grown, pane, kept, apart)
                    : heighten(grown, pane, kept, apart) && widen(grown, pane, kept, apart);
            if (fits) return grown;
        }
        return null;
    }

    private boolean widen(Rect rect, Rect pane, List<Rect> kept, int apart) {
        if (rect.width() >= least) return true;
        int from = pane.left, to = pane.right;
        for (Rect each : kept) {
            if (each.bottom + apart <= rect.top || each.top - apart >= rect.bottom) continue;
            // What's closer than that already stays that close.
            if (each.right <= rect.left) from = Math.max(from, Math.min(rect.left, each.right + apart));
            else if (each.left >= rect.right) to = Math.min(to, Math.max(rect.right, each.left - apart));
        }
        if (to - from < least) return false;
        rect.left = Math.max(from, Math.min(rect.centerX() - least / 2, to - least));
        rect.right = rect.left + least;
        return true;
    }

    private boolean heighten(Rect rect, Rect pane, List<Rect> kept, int apart) {
        if (rect.height() >= least) return true;
        int from = pane.top, to = pane.bottom;
        for (Rect each : kept) {
            if (each.right + apart <= rect.left || each.left - apart >= rect.right) continue;
            if (each.bottom <= rect.top) from = Math.max(from, Math.min(rect.top, each.bottom + apart));
            else if (each.top >= rect.bottom) to = Math.min(to, Math.max(rect.bottom, each.top - apart));
        }
        if (to - from < least) return false;
        rect.top = Math.max(from, Math.min(rect.centerY() - least / 2, to - least));
        rect.bottom = rect.top + least;
        return true;
    }
}
