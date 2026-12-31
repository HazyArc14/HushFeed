/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.settings.L10n;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The tiles of the section's elements that no setting is about, after the others. A tap on one opens its report. */
final class LooseTiles {
    interface Reader {
        void read(List<ScreenElement> elements);
    }

    interface Finder {
        /** Hands them over once they have their names. */
        void find(Reader reader);
    }

    interface OnOpen {
        void open(ScreenElement element, @Nullable Bitmap picture);
    }

    /** Time for a new video to put up what comes with it. */
    private static final int SETTLED_MS = 500;

    private final Activity activity;
    private final TileStrip strip;
    private final Finder finder;
    private final OnOpen onOpen;
    private final Runnable onChange;
    final Map<ScreenElement, ElementTile> tiles = new LinkedHashMap<>();
    private final Map<ScreenElement, Bitmap> pictures = new HashMap<>();
    private boolean looking, released;

    /** {@code onChange} runs when there are other ones in the {@code strip}. */
    LooseTiles(Activity activity, TileStrip strip, Finder finder, OnOpen onOpen, Runnable onChange) {
        this.activity = activity;
        this.strip = strip;
        this.finder = finder;
        this.onOpen = onOpen;
        this.onChange = onChange;
    }

    /** TikTok can lay its screen out many times a second, and one look answers for all of them. */
    void screenChanged() {
        lookSoon(SETTLED_MS);
    }

    void lookSoon(int delay) {
        if (looking) return;
        looking = true;
        Utils.runOnMainThreadDelayed(() -> EditMode.guard(this::look), delay);
    }

    private void look() {
        if (released) return;
        finder.find(elements -> {
            looking = false;
            if (!released && !areShown(elements)) show(elements);
        });
    }

    private boolean areShown(List<ScreenElement> elements) {
        List<ScreenElement> shown = new ArrayList<>(tiles.keySet());
        Context context = strip.getContext();
        boolean same = shown.size() == elements.size();
        for (int i = 0; same && i < shown.size(); i++) {
            same = shown.get(i).view == elements.get(i).view
                    && shown.get(i).title(context).equals(elements.get(i).title(context));
        }
        return same;
    }

    private void show(List<ScreenElement> elements) {
        for (ElementTile tile : tiles.values()) strip.remove(tile);
        tiles.clear();
        pictures.clear();
        Context context = strip.getContext();
        for (ScreenElement element : elements) {
            ElementTile tile = new ElementTile(context, element.title(context), L10n.t(context, "No setting"),
                    () -> onOpen.open(element, pictures.get(element)));
            tiles.put(element, tile);
            strip.add(tile);
        }
        onChange.run();
        readPictures();
    }

    /** Null when TikTok's screen changed since and {@code element} went with it. */
    @Nullable
    View tileOf(ScreenElement element) {
        return tiles.get(element);
    }

    void readPictures() {
        Map<ScreenElement, Rect> places = new HashMap<>();
        Rect all = new Rect();
        for (ScreenElement element : tiles.keySet()) {
            Rect at = ElementFinder.seenIn(element.view, element.area);
            if (at == null) continue;
            places.put(element, at);
            all.union(at);
        }
        ElementPictures.read(activity, all, screen -> {
            for (Map.Entry<ScreenElement, Rect> place : places.entrySet()) {
                Bitmap picture = screen == null ? null : screen.of(place.getValue());
                if (picture == null || !tiles.containsKey(place.getKey())) continue;
                pictures.put(place.getKey(), picture);
                tiles.get(place.getKey()).show(picture);
            }
        });
    }

    void release() {
        released = true;
    }
}
