/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.graphics.Point;
import android.graphics.Rect;
import android.util.Size;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Finds room on a screen between the things that are already there. */
final class FreeSpace {
    private FreeSpace() {
    }

    /**
     * The largest rectangle inside {@code within} that's {@code apart} from all of {@code taken}, or
     * null. The more of {@code held} is in one the better, and one that's {@code least} on both sides
     * comes before a larger sliver.
     */
    @Nullable
    static Rect largest(Rect within, List<Rect> taken, int apart, int least, List<Rect> held) {
        List<Rect> near = new ArrayList<>();
        for (Rect each : spread(taken, apart)) if (Rect.intersects(each, within)) near.add(each);
        // Each edge of the answer is one of the space or of something in it.
        List<Integer> tops = new ArrayList<>(Collections.singletonList(within.top));
        List<Integer> bottoms = new ArrayList<>(Collections.singletonList(within.bottom));
        for (Rect each : near) {
            if (each.bottom < within.bottom) tops.add(each.bottom);
            if (each.top > within.top) bottoms.add(each.top);
        }
        Rect best = null;
        long most = 0;
        for (int top : tops) for (int bottom : bottoms) {
            if (top >= bottom) continue;
            for (int[] span : spans(within, top, bottom, near)) {
                Rect room = new Rect(span[0], top, span[1], bottom);
                long holds = 0, fits = Math.min(room.width(), room.height()) >= least ? 1 : 0;
                for (Rect each : held) if (room.contains(each)) holds++;
                // No screen has the 2^40 pixels it takes for the size to count for more than the others.
                long worth = (holds << 1 | fits) << 40 | ElementFinder.size(room);
                if (worth <= most) continue;
                most = worth;
                best = room;
            }
        }
        return best;
    }

    /**
     * The place for something of this {@code size} that's {@code apart} from all of {@code taken} and
     * nearest to {@code from}, or null.
     *
     * @param down how many steps to the side one step up or down is worth
     */
    @Nullable
    static Rect nearest(Rect within, Size size, List<Rect> taken, int apart, Point from, int down) {
        List<Rect> all = spread(taken, apart);
        Rect nearest = null;
        for (int top : tops(within, size, all, from)) {
            for (int[] span : spans(within, top, top + size.getHeight(), all)) {
                if (span[1] - span[0] < size.getWidth()) continue;
                Rect at = at(Math.max(span[0], Math.min(from.x, span[1] - size.getWidth())), top, size);
                if (nearest == null || away(at, from, down) < away(nearest, from, down)) nearest = at;
            }
        }
        return nearest;
    }

    /** Where something of this {@code size} covers the least of what's {@code shown}, or null where it's too large. */
    @Nullable
    static Rect leastCovering(Rect within, Size size, List<Rect> shown, Point from, int down) {
        Rect best = null;
        int least = 0;
        for (int top : tops(within, size, shown, from)) {
            List<Rect> near = new ArrayList<>();
            List<Integer> lefts = new ArrayList<>(Arrays.asList(from.x, within.left, within.right - size.getWidth()));
            for (Rect each : shown) {
                if (each.bottom <= top || each.top >= top + size.getHeight()) continue;
                near.add(each);
                Collections.addAll(lefts, each.right, each.left - size.getWidth());
            }
            for (int left : lefts) {
                Rect at = at(left, top, size);
                if (!within.contains(at)) continue;
                int covered = covered(at, near);
                if (best != null && (covered > least || covered == least && away(at, from, down) >= away(best, from, down))) continue;
                best = at;
                least = covered;
            }
        }
        return best;
    }

    /**
     * How much of what's {@code shown} is under {@code over}, in halves of one thing. A button counts as
     * much as a large picture, and a closer look would move the bar down a list for a few pixels less.
     */
    static int covered(Rect over, List<Rect> shown) {
        float covered = 0;
        Rect both = new Rect();
        for (Rect each : shown) {
            if (both.setIntersect(over, each)) covered += ElementFinder.size(both) / (float) ElementFinder.size(each);
        }
        return Math.round(covered * 2);
    }

    static boolean touches(Rect rect, List<Rect> others) {
        for (Rect each : others) if (Rect.intersects(rect, each)) return true;
        return false;
    }

    /** The heights worth a try: the one asked for, the ends, and right above and below everything there is. */
    private static Set<Integer> tops(Rect within, Size size, List<Rect> all, Point from) {
        List<Integer> some = new ArrayList<>(Arrays.asList(from.y, within.top, within.bottom - size.getHeight()));
        for (Rect each : all) Collections.addAll(some, each.bottom, each.top - size.getHeight());
        Set<Integer> tops = new LinkedHashSet<>();
        for (int top : some) if (top >= within.top && top + size.getHeight() <= within.bottom) tops.add(top);
        return tops;
    }

    /** What's free from side to side of a band across {@code within}. The {@code taken} go from left to right. */
    private static List<int[]> spans(Rect within, int top, int bottom, List<Rect> taken) {
        List<int[]> spans = new ArrayList<>();
        int left = within.left;
        for (Rect each : taken) {
            if (each.bottom <= top || each.top >= bottom || each.right <= left) continue;
            if (each.left >= within.right) break;
            if (each.left > left) spans.add(new int[] {left, each.left});
            left = each.right;
        }
        if (left < within.right) spans.add(new int[] {left, within.right});
        return spans;
    }

    /** All of {@code rects} with {@code by} more on every side, from left to right. */
    private static List<Rect> spread(List<Rect> rects, int by) {
        List<Rect> spread = new ArrayList<>();
        for (Rect each : rects) spread.add(new Rect(each.left - by, each.top - by, each.right + by, each.bottom + by));
        Collections.sort(spread, (one, other) -> Integer.compare(one.left, other.left));
        return spread;
    }

    private static Rect at(int left, int top, Size size) {
        return new Rect(left, top, left + size.getWidth(), top + size.getHeight());
    }

    static long away(Rect at, Point from, int down) {
        return (long) Math.abs(at.top - from.y) * down + Math.abs(at.left - from.x);
    }
}
