/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.profile;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Which views TikTok shows a profile's photo, counts and bio in, for edit mode to point at. */
public final class ProfileParts {
    public enum Part { PHOTO, COUNT, BIO }

    private static final Map<View, Part> BOUND = new WeakHashMap<>();

    private ProfileParts() {
    }

    /** From TikTok's bind of {@code view}. */
    public static void bound(@Nullable View view, Part part) {
        if (view == null) return;
        synchronized (BOUND) {
            BOUND.put(view, part);
        }
    }

    /** The ones in {@code window}, left to right, shown or not. A count comes with its word, such as Followers. */
    public static List<View> in(View window, Part part) {
        List<View> views = new ArrayList<>();
        synchronized (BOUND) {
            for (Map.Entry<View, Part> each : BOUND.entrySet()) {
                View view = each.getKey();
                if (view == null || each.getValue() != part || view.getRootView() != window) continue;
                boolean hasWord = part == Part.COUNT && FollowStatus.statWord((TextView) view) != null;
                ViewGroup box = hasWord ? (ViewGroup) view.getParent() : null;
                // One layout has all the numbers in the same box.
                views.add(box != null && box.getChildCount() == 2 ? box : view);
            }
        }
        Collections.sort(views, (one, other) -> Float.compare(one.getX(), other.getX()));
        return views;
    }
}
