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
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The section's elements that no setting is about, under the settings. A tap on one opens its report. */
final class LooseStrip extends LinearLayout {
    interface Finder {
        List<LooseElement> find();
    }

    interface OnOpen {
        void open(LooseElement element, @Nullable Bitmap picture);
    }

    /** Time for a new video to put up what comes with it. */
    private static final int SETTLED_MS = 500;

    private final Activity activity;
    private final TikTokLabels labels;
    private final Finder finder;
    private final OnOpen onOpen;
    private final TileStrip strip;
    private final Map<LooseElement, ElementTile> tiles = new LinkedHashMap<>();
    private final Map<LooseElement, Bitmap> pictures = new HashMap<>();
    private boolean looking, released;

    LooseStrip(Context context, Activity activity, TikTokLabels labels, Finder finder, OnOpen onOpen) {
        super(context);
        this.activity = activity;
        this.labels = labels;
        this.finder = finder;
        this.onOpen = onOpen;
        setOrientation(VERTICAL);
        // A list calls its footer disabled. What's in it is read without it.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView title = SettingsUi.sectionTitle(context, L10n.t(context, "Elements without a setting"));
        int side = SettingsUi.dp(context, 16), gap = SettingsUi.dp(context, 8);
        title.setPaddingRelative(side, 2 * gap, side, gap);
        addView(title);
        strip = new TileStrip(context);
        addView(strip);
        showing(false);
        lookSoon(0);
    }

    /** A list gives a hidden row its height all the same, so what's in it is hidden instead. */
    private void showing(boolean show) {
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setVisibility(show ? VISIBLE : GONE);
    }

    /** TikTok can lay its screen out many times a second, and one look answers for all of them. */
    void screenChanged() {
        lookSoon(SETTLED_MS);
    }

    private void lookSoon(int delay) {
        if (looking) return;
        looking = true;
        Utils.runOnMainThreadDelayed(this::look, delay);
    }

    private void look() {
        if (released) return;
        List<LooseElement> elements = finder.find();
        Set<String> texts = new HashSet<>();
        for (LooseElement element : elements) texts.addAll(element.texts);
        labels.find(activity, texts, known -> {
            looking = false;
            if (released) return;
            Map<String, Integer> names = new HashMap<>();
            for (LooseElement element : elements) {
                element.readLabels(known);
                String name = element.title(getContext());
                element.number = names.containsKey(name) ? names.get(name) + 1 : 1;
                names.put(name, element.number);
            }
            if (!areShown(elements)) show(elements);
        });
    }

    private boolean areShown(List<LooseElement> elements) {
        List<LooseElement> shown = new ArrayList<>(tiles.keySet());
        boolean same = shown.size() == elements.size();
        for (int i = 0; same && i < shown.size(); i++) {
            same = shown.get(i).view == elements.get(i).view
                    && shown.get(i).title(getContext()).equals(elements.get(i).title(getContext()));
        }
        return same;
    }

    private void show(List<LooseElement> elements) {
        strip.clear();
        tiles.clear();
        pictures.clear();
        for (LooseElement element : elements) {
            ElementTile tile = new ElementTile(getContext(), element.title(getContext()),
                    () -> onOpen.open(element, pictures.get(element)));
            tiles.put(element, tile);
            strip.add(tile);
        }
        showing(!elements.isEmpty());
        readPictures();
    }

    /** Null when TikTok's screen changed since and {@code element} went with it. */
    @Nullable
    View tileOf(LooseElement element) {
        return tiles.get(element);
    }

    void readPictures() {
        Map<LooseElement, Rect> places = new HashMap<>();
        Rect all = new Rect();
        for (LooseElement element : tiles.keySet()) {
            Rect at = ElementFinder.seenIn(element.view, element.area);
            if (at == null) continue;
            places.put(element, at);
            all.union(at);
        }
        ElementPictures.read(activity, all, screen -> {
            for (Map.Entry<LooseElement, Rect> place : places.entrySet()) {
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
