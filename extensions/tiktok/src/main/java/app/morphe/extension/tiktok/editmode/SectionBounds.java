/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.graphics.Rect;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Places the section outlines so that no two of them touch, with a strip kept for edit mode's own bar. */
final class SectionBounds {
    static final int GAP_DP = 6;
    static final int LEAST_DP = 48;

    /** A section to outline, in the order they're placed. */
    static final class Part {
        final EditScreens.Section section;
        final Rect pane;
        /** What the section's elements cover, or null for the largest room the others leave. */
        @Nullable final Rect wanted;

        Part(EditScreens.Section section, Rect pane, @Nullable Rect wanted) {
            this.section = section;
            this.pane = pane;
            this.wanted = wanted;
        }
    }

    /** A section too small to tap, with no room to grow, isn't in here. */
    final Map<EditScreens.Section, Rect> outlines = new EnumMap<>(EditScreens.Section.class);
    final Rect bar = new Rect();
    private final List<Rect> taken = new ArrayList<>();
    private final int gap;
    private final int least;

    /**
     * @param edges sections along the top and bottom of a pane. The bar goes under the top one, so it
     *              covers none of them.
     * @param rest  the sections between those
     * @param least the smallest side an outline may have
     */
    SectionBounds(List<Part> edges, List<Part> rest, int barHeight, int gap, int least) {
        this.gap = gap;
        this.least = least;
        place(edges);
        boolean held = false;
        for (Part part : rest) held = held || holdBar(part.pane, barHeight);
        if (!held && !rest.isEmpty()) {
            // Too little height for all of it, so the edges get what the bar leaves.
            taken.clear();
            outlines.clear();
            holdBar(rest.get(0).pane, barHeight);
            place(edges);
        }
        place(rest);
    }

    private void place(List<Part> parts) {
        for (Part part : parts) {
            Rect room = room(part.wanted == null ? part.pane : part.wanted, part.pane);
            if (room == null) continue;
            taken.add(room);
            outlines.put(part.section, room);
        }
    }

    private boolean holdBar(Rect pane, int height) {
        List<Integer> tops = new ArrayList<>();
        tops.add(pane.top);
        for (Rect each : taken) tops.add(each.bottom + gap);
        int top = Integer.MAX_VALUE;
        for (int each : tops) {
            if (each >= pane.top && each < top && each + height <= pane.bottom
                    && free(pane.left, each, pane.right, each + height)) {
                top = each;
            }
        }
        if (top == Integer.MAX_VALUE) return false;
        bar.set(pane.left, top, pane.right, top + height);
        taken.add(new Rect(bar));
        return true;
    }

    @Nullable
    private Rect room(Rect wanted, Rect pane) {
        Rect within = new Rect(wanted);
        if (!within.intersect(pane)) return null;
        Rect largest = largestFree(within, taken, gap, least);
        return largest == null ? null : grown(largest, pane);
    }

    /**
     * The largest rectangle inside {@code within} that keeps {@code gap} from every one of
     * {@code taken}, or null. One that's {@code least} on both sides comes before a larger sliver.
     */
    @Nullable
    static Rect largestFree(Rect within, List<Rect> taken, int gap, int least) {
        List<Rect> near = new ArrayList<>();
        for (Rect each : taken) {
            Rect kept = new Rect(each);
            kept.inset(-gap, -gap);
            if (Rect.intersects(kept, within)) near.add(kept);
        }
        // An edge of the answer is an edge of the space or of something in it.
        List<Integer> lefts = new ArrayList<>(), tops = new ArrayList<>();
        List<Integer> rights = new ArrayList<>(), bottoms = new ArrayList<>();
        lefts.add(within.left);
        tops.add(within.top);
        rights.add(within.right);
        bottoms.add(within.bottom);
        for (Rect each : near) {
            if (each.right > within.left && each.right < within.right) lefts.add(each.right);
            if (each.bottom > within.top && each.bottom < within.bottom) tops.add(each.bottom);
            if (each.left > within.left && each.left < within.right) rights.add(each.left);
            if (each.top > within.top && each.top < within.bottom) bottoms.add(each.top);
        }
        Rect best = null, tried = new Rect();
        boolean bestFits = false;
        long bestArea = 0;
        for (int left : lefts) for (int right : rights) for (int top : tops) for (int bottom : bottoms) {
            if (left >= right || top >= bottom) continue;
            boolean fits = right - left >= least && bottom - top >= least;
            long area = (long) (right - left) * (bottom - top);
            if (bestFits && !fits || bestFits == fits && area <= bestArea) continue;
            tried.set(left, top, right, bottom);
            boolean clear = true;
            for (Rect each : near) clear = clear && !Rect.intersects(each, tried);
            if (!clear) continue;
            best = new Rect(tried);
            bestFits = fits;
            bestArea = area;
        }
        return best;
    }

    /** {@code small} stretched to {@code least} on both sides where there's room, or null. */
    @Nullable
    private Rect grown(Rect small, Rect pane) {
        for (int first = 0; first < 2; first++) {
            Rect grown = new Rect(small);
            boolean fits = first == 0 ? widen(grown, pane) && heighten(grown, pane)
                    : heighten(grown, pane) && widen(grown, pane);
            if (fits) return grown;
        }
        return null;
    }

    private boolean widen(Rect rect, Rect pane) {
        if (rect.width() >= least) return true;
        int from = pane.left, to = pane.right;
        for (Rect each : taken) {
            if (each.bottom + gap <= rect.top || each.top - gap >= rect.bottom) continue;
            if (each.right + gap <= rect.left) from = Math.max(from, each.right + gap);
            else to = Math.min(to, each.left - gap);
        }
        if (to - from < least) return false;
        rect.left = Math.max(from, Math.min(rect.centerX() - least / 2, to - least));
        rect.right = rect.left + least;
        return true;
    }

    private boolean heighten(Rect rect, Rect pane) {
        if (rect.height() >= least) return true;
        int from = pane.top, to = pane.bottom;
        for (Rect each : taken) {
            if (each.right + gap <= rect.left || each.left - gap >= rect.right) continue;
            if (each.bottom + gap <= rect.top) from = Math.max(from, each.bottom + gap);
            else to = Math.min(to, each.top - gap);
        }
        if (to - from < least) return false;
        rect.top = Math.max(from, Math.min(rect.centerY() - least / 2, to - least));
        rect.bottom = rect.top + least;
        return true;
    }

    private boolean free(int left, int top, int right, int bottom) {
        for (Rect each : taken) {
            if (left < each.right + gap && right > each.left - gap
                    && top < each.bottom + gap && bottom > each.top - gap) return false;
        }
        return true;
    }
}
