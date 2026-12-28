/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.feed;

import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Moves or shrinks TikTok's whole button column by offset and scale, with no layout.
 * Its view is as wide as the screen, so its place comes from the buttons in it.
 */
final class VideoButtonSide {
    /** Every view moved, with the offset and the scale written to it. */
    private static final Map<View, float[]> MOVED = new WeakHashMap<>();

    private VideoButtonSide() {
    }

    static boolean holdsAny() {
        return !MOVED.isEmpty();
    }

    /** Moves and scales every column in {@code rails}, and puts back what no longer is. */
    static void apply(View root, List<View> rails, List<View> discs, List<View> music, boolean across, float scale) {
        Map<View, float[]> wanted = new WeakHashMap<>();
        if (across || scale != 1f) {
            for (View rail : rails) {
                if (!(rail.getParent() instanceof ViewGroup box) || rail.getVisibility() == View.GONE
                        || rail.getWidth() == 0 || box.getWidth() == 0) continue;
                int[] ends = {Integer.MAX_VALUE, Integer.MIN_VALUE};
                buttonEnds(rail, rail.getLeft(), box.getWidth() / 3, music, ends);
                if (ends[0] >= ends[1]) continue;
                boolean onRight = ends[0] + ends[1] > box.getWidth();
                wanted.put(rail, place(rail, box, ends[0], ends[1], across, onRight, scale));
                int room = Math.round(scale * (onRight ? box.getWidth() - ends[0] : ends[1]));
                int top = rail.getTop();
                for (int i = 0; i < box.getChildCount(); i++) {
                    View view = box.getChildAt(i);
                    if (view == rail || view.getVisibility() == View.GONE) continue;
                    if (discs.contains(view)) {
                        wanted.put(view, place(view, box, view.getLeft(), view.getRight(), across, onRight, scale));
                    } else if (across && view.getBottom() > top
                            && (view.getWidth() < box.getWidth() || view.getHeight() < box.getHeight())) {
                        wanted.put(view, new float[] {aside(view, box, onRight, room), 1f});
                    }
                }
            }
        }
        for (View view : new ArrayList<>(MOVED.keySet())) {
            if (view != null && !wanted.containsKey(view) && view.getRootView() == root.getRootView()) {
                write(view, 0f, 1f);
                MOVED.remove(view);
            }
        }
        for (Map.Entry<View, float[]> entry : wanted.entrySet()) {
            float[] to = entry.getValue();
            write(entry.getKey(), to[0], to[1]);
            MOVED.put(entry.getKey(), to);
        }
    }

    /** The left and right ends of what {@code view} draws, without the music row or anything wide. */
    private static void buttonEnds(View view, int left, int widest, List<View> music, int[] ends) {
        if (view.getVisibility() != View.VISIBLE || music.contains(view)) return;
        if (view instanceof ViewGroup group && group.getChildCount() > 0) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                buttonEnds(child, left + child.getLeft(), widest, music, ends);
            }
        } else if (view.getWidth() > 0 && view.getWidth() <= widest) {
            ends[0] = Math.min(ends[0], left);
            ends[1] = Math.max(ends[1], left + view.getWidth());
        }
    }

    /**
     * How far {@code view} makes way: {@code room}, or less where that would push what it draws
     * out of {@code box}, as with an ad's strip as wide as the video.
     */
    private static float aside(View view, View box, boolean toRight, int room) {
        int[] ends = {Integer.MAX_VALUE, Integer.MIN_VALUE};
        buttonEnds(view, view.getLeft(), box.getWidth() - 1, List.of(), ends);
        if (ends[0] >= ends[1]) return toRight ? room : -room;
        return toRight ? Math.max(0, Math.min(room, box.getWidth() - ends[1])) : -Math.max(0, Math.min(room, ends[0]));
    }

    /**
     * The offset and scale for {@code view}, shrunk toward its edge and its foot.
     * Other passes go by its laid-out place, so it must never end up lower than that.
     */
    private static float[] place(View view, View box, int left, int right, boolean across, boolean onRight, float scale) {
        float offset = across ? box.getWidth() - right - left : 0f;
        if (scale != 1f) {
            float pivotX = (onRight != across ? box.getWidth() : 0) - view.getLeft() - offset;
            float pivotY = view.getHeight();
            if (view.getPivotX() != pivotX) view.setPivotX(pivotX);
            if (view.getPivotY() != pivotY) view.setPivotY(pivotY);
        }
        return new float[] {offset, scale};
    }

    /** Leaves a view alone where TikTok wrote an offset or a scale of its own since. */
    private static void write(View view, float offset, float scale) {
        float[] ours = MOVED.get(view);
        float at = view.getTranslationX();
        if (at != offset && (at == 0f || ours != null && at == ours[0])) view.setTranslationX(offset);
        float size = view.getScaleX();
        if (size != scale && (size == 1f || ours != null && size == ours[1])) {
            view.setScaleX(scale);
            view.setScaleY(scale);
        }
    }
}
