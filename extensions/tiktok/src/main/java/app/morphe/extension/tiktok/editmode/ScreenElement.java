/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Rect;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.diagnostics.ScreenLayout;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.editmode.TikTokLabels.Label;
import app.morphe.extension.tiktok.feed.RailOutlineIcons;
import app.morphe.extension.tiktok.settings.L10n;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Something on the screen a person could mean, and what edit mode can tell it is. */
final class ScreenElement {
    /** TikTok's build gives most resources a name of three characters that says nothing. */
    private static final int READABLE = 4;
    /** Parts of a resource's name that are about how it's built. */
    private static final Set<String> BUILD_WORDS = new HashSet<>(Arrays.asList(("tv iv ic ll fl rl cl vs vg vw v "
            + "btn img txt tiv view layout container root content wrapper group stub icon text image bitmap bg "
            + "color fill filled shadow alt ltr").split(" ")));

    final View view;
    /** The views in it with something of their own to show, without those of an element inside it. */
    final List<View> leaves = new ArrayList<>();
    /** Where it is, and the side of the screen it's on. */
    final Rect at, area;
    /** Where a tap gets to it. Some have a larger view around them for that. */
    final Rect reach;
    /** What it is, when edit mode has a name for it. */
    @Nullable final Element known;
    /** TikTok's own words among {@link #texts}. */
    final List<Label> labels = new ArrayList<>();
    /** The element it's a part of, or null. */
    @Nullable ScreenElement whole;
    /** Whether a section offers it by itself. What's only around or inside another has to be pointed at. */
    boolean offered;
    /** Set past 1 when others on the screen have the same name. */
    int number;
    @Nullable private Set<String> texts;
    /** Its first resource name that TikTok left readable, or null. Empty until it's asked for. */
    private String resource = "";

    ScreenElement(View view, Rect at, Rect area, @Nullable Element known) {
        this.view = view;
        this.at = at;
        this.area = area;
        this.known = known;
        reach = new Rect(at);
    }

    /** Everything written on it or read out for it. Only what's in {@link #labels} may leave the app. */
    Set<String> texts() {
        if (texts != null) return texts;
        texts = new LinkedHashSet<>();
        for (View leaf : leaves) {
            if (!(leaf instanceof TextView)) continue;
            addText(((TextView) leaf).getText());
            addText(((TextView) leaf).getHint());
        }
        addText(view.getContentDescription());
        for (View leaf : leaves) addText(leaf.getContentDescription());
        return texts;
    }

    private void addText(@Nullable CharSequence text) {
        String trimmed = text == null ? "" : text.toString().trim();
        if (!trimmed.isEmpty()) texts.add(trimmed);
    }

    void readLabels(Map<String, Label> known) {
        labels.clear();
        for (String text : texts()) if (known.containsKey(text)) labels.add(known.get(text));
    }

    /** The first resource name around it that TikTok left readable, or null. */
    @Nullable
    String resource() {
        if (resource == null || !resource.isEmpty()) return resource;
        resource = null;
        for (String name : resourceNames()) if (resource == null && wordsOf(name) != null) resource = name;
        return resource;
    }

    boolean canTap() {
        return canTap(view);
    }

    static boolean canTap(View view) {
        return view.isClickable() || view.isLongClickable();
    }

    /** What the rows of a list have in common. Some of TikTok's lists have another icon in each. */
    Object kind() {
        if (known != null || view.getId() == View.NO_ID) return known != null ? known : view;
        return labels.isEmpty() ? Arrays.asList(view.getId(), resource()) : (Object) view.getId();
    }

    /** The same for all that go by one name. Without a name of its own, a row goes with the other rows. */
    Object group(Context context) {
        return known != null || labels.isEmpty() ? kind() : title(context);
    }

    /** Its own, its picture's, then those of the views around it with nothing else in them. */
    private List<String> resourceNames() {
        Resources resources = view.getResources();
        List<String> names = new ArrayList<>();
        names.add(ScreenLayout.entryName(view, resources));
        for (View leaf : leaves) {
            if (leaves.size() == 1 || leaf instanceof ImageView) names.add(ScreenLayout.entryName(leaf, resources));
        }
        names.add(iconName());
        for (ViewParent at = view.getParent(); at instanceof View; at = at.getParent()) {
            if (ElementFinder.leaves(Collections.singletonList((View) at), null).size() > leaves.size()) break;
            names.add(ScreenLayout.entryName((View) at, resources));
        }
        return names;
    }

    /** TikTok's name for the icon on it, or null. */
    @Nullable
    String iconName() {
        for (View leaf : leaves) {
            String name = leaf instanceof ImageView
                    ? RailOutlineIcons.nameOf(leaf.getResources(), ((ImageView) leaf).getDrawable()) : null;
            if (name != null) return name;
        }
        return null;
    }

    /** "tv_music_name" says "Music name". Null for a name that's scrambled or says nothing. */
    @Nullable
    static String wordsOf(@Nullable String name) {
        if (name == null || name.length() < READABLE) return null;
        StringBuilder words = new StringBuilder();
        for (String part : name.split("_|(?<=[a-z])(?=[A-Z])")) {
            String word = part.toLowerCase(Locale.ROOT);
            if (BUILD_WORDS.contains(word) || !word.matches("[a-z]{2,}")) continue;
            words.append(words.length() == 0 ? "" : " ").append(word);
        }
        if (words.length() == 0) return null;
        words.setCharAt(0, Character.toUpperCase(words.charAt(0)));
        return words.toString();
    }

    /** Never a resource's name, which is a word of TikTok's builders and not of its users. */
    String title(Context context) {
        return numbered(context, known != null ? SettingMatch.title(context, known)
                : labels.isEmpty() ? kindAndPlace(context) : labels.get(0).text);
    }

    /** The same name in English, for the report. */
    String englishTitle(Context context) {
        Context english = L10n.inEnglish(context);
        return numbered(english, known == null && labels.isEmpty() ? kindAndPlace(english) : meaning(context));
    }

    private String numbered(Context context, String name) {
        return number > 1 ? L10n.f(context, "%1$s (%2$s)", name, number) : name;
    }

    /** What it is in English, from the best clue there is, or null when only its kind and place can be told. */
    @Nullable
    String meaning(Context context) {
        if (known != null) return SettingMatch.title(L10n.inEnglish(context), known);
        if (labels.isEmpty()) return resource() == null ? null : wordsOf(resource());
        Label label = labels.get(0);
        return label.english == null ? label.text : label.english;
    }

    private String kindAndPlace(Context context) {
        return L10n.f(context, "%1$s, %2$s", kind(context), place(context));
    }

    private String kind(Context context) {
        if (canTap()) return L10n.t(context, "Button");
        for (View leaf : leaves) {
            if (leaf instanceof TextView) return L10n.t(context, "Text");
            if (leaf instanceof TextureView || leaf instanceof SurfaceView) return L10n.t(context, "Video");
        }
        return L10n.t(context, "Picture");
    }

    private String place(Context context) {
        switch (3 * third(at.centerY(), area.top, area.bottom) + third(at.centerX(), area.left, area.right)) {
            case 0: return L10n.t(context, "top left");
            case 1: return L10n.t(context, "at the top");
            case 2: return L10n.t(context, "top right");
            case 3: return L10n.t(context, "on the left");
            case 5: return L10n.t(context, "on the right");
            case 6: return L10n.t(context, "bottom left");
            case 7: return L10n.t(context, "at the bottom");
            case 8: return L10n.t(context, "bottom right");
            default: return L10n.t(context, "in the middle");
        }
    }

    private static int third(int at, int from, int to) {
        return Math.max(0, Math.min(2, 3 * (at - from) / Math.max(1, to - from)));
    }
}
