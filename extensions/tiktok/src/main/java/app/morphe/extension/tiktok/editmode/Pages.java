/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.graphics.Rect;
import android.util.SparseArray;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The fragments TikTok's pages are made of, which keep readable class names. AndroidX leaves each one
 * as a tag on its page's view, under an id TikTok scrambles, so they're told by their type.
 */
final class Pages {
    private static final String FRAGMENT = "androidx.fragment.app.Fragment";
    private static Field tagsField;
    private static boolean unreadable;

    private Pages() {
    }

    /** The fragment {@code view} is the whole page of, or null. */
    @Nullable
    static Object of(View view) {
        if (unreadable) return null;
        try {
            if (tagsField == null) {
                Field field = View.class.getDeclaredField("mKeyedTags");
                field.setAccessible(true);
                tagsField = field;
            }
            SparseArray<?> tags = (SparseArray<?>) tagsField.get(view);
            for (int i = 0; tags != null && i < tags.size(); i++) {
                if (isFragment(tags.valueAt(i))) return tags.valueAt(i);
            }
        } catch (Throwable error) {
            unreadable = true;
            Logger.printInfo(() -> "Can't read which page a view belongs to on this Android: " + error);
        }
        return null;
    }

    private static boolean isFragment(Object tag) {
        for (Class<?> type = tag == null ? null : tag.getClass(); type != null; type = type.getSuperclass()) {
            if (FRAGMENT.equals(type.getName())) return true;
        }
        return false;
    }

    /** The class names of the pages in {@code activity}'s window, also where they can't be told apart by place. */
    static List<String> names(Activity activity) {
        List<String> names = new ArrayList<>();
        try {
            addNames(activity.getWindow().getDecorView(), names);
        } catch (Throwable error) {
            names.add("and more, unreadable: " + error.getClass().getName());
        }
        return names;
    }

    private static void addNames(View view, List<String> names) {
        if (view.getVisibility() != View.VISIBLE) return;
        Object page = of(view);
        if (page != null) names.add(page.getClass().getName());
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) addNames(((ViewGroup) view).getChildAt(i), names);
    }

    /** Whether a page of its own is somewhere inside {@code group}. */
    static boolean areIn(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (of(child) != null || child instanceof ViewGroup && areIn((ViewGroup) child)) return true;
        }
        return false;
    }

    /** The class names of the page in front in {@code pane} and of those around it, innermost first. */
    static List<String> inFront(View window, Rect pane) {
        List<String> names = new ArrayList<>();
        View view = front(window, pane);
        while (view != null) {
            Object page = of(view);
            if (page != null) names.add(page.getClass().getName());
            view = view.getParent() instanceof View ? (View) view.getParent() : null;
        }
        return names;
    }

    /** TikTok lays pages with next to nothing on them over the others, and those don't count. */
    @Nullable
    private static View front(View view, Rect pane) {
        Rect seen = ElementFinder.seenIn(view, pane);
        if (seen == null || ElementFinder.size(seen) * 2 < ElementFinder.size(pane)) return null;
        if (view instanceof ViewGroup) {
            for (int i = ((ViewGroup) view).getChildCount() - 1; i >= 0; i--) {
                View page = front(((ViewGroup) view).getChildAt(i), pane);
                if (page != null) return page;
            }
        }
        if (of(view) == null) return null;
        Rect drawn = new Rect();
        for (View leaf : ElementFinder.leaves(Collections.singletonList(view), null)) {
            Rect at = ElementFinder.seenIn(leaf, pane);
            if (at != null) drawn.union(at);
        }
        return ElementFinder.size(drawn) * 4 < ElementFinder.size(pane) ? null : view;
    }
}
