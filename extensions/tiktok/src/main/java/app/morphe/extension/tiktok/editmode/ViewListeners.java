/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.view.View;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.blockauthor.Reflect;

import java.lang.reflect.Field;

/** What a view was told to do on a tap or a hold, which Android keeps to itself. */
final class ViewListeners {
    /** Where Hushfeed's own classes are. */
    static final String OURS = "app.morphe.extension.";

    private ViewListeners() {
    }

    @Nullable
    static Object onClick(View view) {
        return read(view, "mOnClickListener");
    }

    @Nullable
    static Object onLongClick(View view) {
        return read(view, "mOnLongClickListener");
    }

    @Nullable
    private static Object read(View view, String name) {
        Field info = Reflect.field(View.class, "mListenerInfo");
        try {
            return info == null ? null : Reflect.readField(info.get(view), name);
        } catch (IllegalAccessException refused) {
            return null;
        }
    }

    static boolean isOurs(@Nullable Object listener) {
        return listener != null && listener.getClass().getName().startsWith(OURS);
    }

    /** The class of {@code listener}, and of TikTok's own when Hushfeed's listener has it inside. */
    @Nullable
    static String describe(@Nullable Object listener) {
        if (listener == null) return null;
        String name = listener.getClass().getName();
        if (!isOurs(listener)) return name;
        for (Field field : listener.getClass().getDeclaredFields()) {
            Object held = Reflect.readField(listener, field.getName());
            boolean listens = held instanceof View.OnClickListener || held instanceof View.OnLongClickListener;
            if (listens && !isOurs(held)) return held.getClass().getName() + ", wrapped by Hushfeed's " + name;
        }
        return name + ", which is Hushfeed's";
    }
}
