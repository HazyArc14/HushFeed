/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.diagnostics.ScreenLayout;
import app.morphe.extension.tiktok.blockauthor.Reflect;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.ProblemReport;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the code behind an element can be found by, for someone to add a setting for it. In English
 * and under the headings of the project's feature request form, so it can be pasted into one.
 */
final class ElementReport {
    private static final String MISSING = "not found";
    private static final int MOST_STRINGS = 4, MOST_CHILDREN = 40, LONGEST_NAME = 40;

    private interface Lookup {
        /** Null when there's nothing to say. Never what a view or a listener prints about itself. */
        @Nullable String find() throws Exception;
    }

    private final Activity activity;
    private final ScreenElement element;
    private final Section section;
    private final ElementFinder found;
    private final Resources resources;
    private final StringBuilder text = new StringBuilder();
    private int children;

    private ElementReport(Activity activity, ScreenElement element, Section section, ElementFinder found) {
        this.activity = activity;
        this.element = element;
        this.section = section;
        this.found = found;
        resources = element.view.getResources();
    }

    static String of(Activity activity, ScreenElement element, Section section, ElementFinder found) {
        ElementReport report = new ElementReport(activity, element, section, found);
        report.write();
        return report.text.toString();
    }

    /** A file name that says what {@code name} does, as far as every phone's storage takes it. */
    static String fileName(String name) {
        String words = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        words = words.substring(0, Math.min(LONGEST_NAME, words.length())).replaceAll("^-|-$", "");
        return "hushfeed-element" + (words.isEmpty() ? "" : "-" + words) + ".txt";
    }

    private void write() {
        Context english = L10n.inEnglish(activity);
        View view = element.view;
        text.append("### Requested behavior and trigger\n\nA Hushfeed setting for \"")
                .append(element.englishTitle(activity)).append("\" in the section \"")
                .append(EditScreens.title(english, section)).append("\".\nWhat it should do:\n\n")
                .append("### Affected surface\n\n").append(surface()).append("\n\n")
                .append("### Current behavior\n\nTikTok shows it, and edit mode found no Hushfeed setting for it.")
                .append(element.known == null ? "" : " A patch that isn't in this build may have one.").append("\n\n")
                .append("### Technical details\n\n```\n");
        addLine("App: ", () -> ProblemReport.versions(ProblemReport.collect(activity, null)));
        addLine("Phone: ", () -> ProblemReport.device(ProblemReport.collect(activity, null)));
        addLine("Screen: ", () -> found.screen == null ? "comments" : found.screen.name().toLowerCase(Locale.ROOT));
        addLine("Section: ", () -> EditScreens.title(english, section));
        addLine("Split view: ", this::splitView);
        addLine("Window: ", () -> size(activity.getWindow().getDecorView().getWidth(),
                activity.getWindow().getDecorView().getHeight()));
        addLine("Activity: ", () -> activity.getClass().getName());
        addLine("Page: ", this::page);
        addLine("List adapter: ", this::adapter);
        text.append('\n');
        addLine("Named by: ", () -> element.known != null ? "edit mode" : !element.labels.isEmpty() ? "TikTok's own label"
                : element.resource() != null ? "the resource name " + element.resource() : "its kind and place");
        addLine("Text: ", this::texts);
        addLine("Icon: ", element::iconName);
        addLine("Place: ", this::place);
        addLine("Can be tapped: ", () -> view.isClickable() ? "yes" : "no");
        addLine("Tap listener: ", () -> ViewListeners.describe(ViewListeners.onClick(view)));
        addLine("Hold listener: ", () -> ViewListeners.describe(ViewListeners.onLongClick(view)));
        addLine("View: ", () -> describe(view));
        text.append("\nInside of, closest first:\n");
        for (View parent : parents()) addLine("- ", () -> describe(parent));
        if (view instanceof ViewGroup) {
            text.append("\nHolds:\n");
            addChildren((ViewGroup) view, "- ");
            if (children > MOST_CHILDREN) text.append("- ").append(children - MOST_CHILDREN).append(" more\n");
        }
        text.append("```\n");
    }

    /** A lookup that fails costs its own line and nothing else. */
    private void addLine(String start, Lookup lookup) {
        String value = null;
        try {
            value = lookup.find();
        } catch (Throwable ex) {
            Logger.printInfo(() -> "A report goes without \"" + start.trim() + "\": " + ex);
        }
        text.append(start).append(value == null ? MISSING : value).append('\n');
    }

    /** The answer the form offers for where this is. */
    private String surface() {
        switch (section) {
            case VIDEO_ACTIONS: case VIDEO_INFO: case TOP_BAR: case BOTTOM_BAR: case VIDEO:
                return "Feed";
            case COMMENT_HEADER: case COMMENT_LIST: case COMMENT_BOX:
                return "Comments";
            case PROFILE_HEADER: case PROFILE_VIDEOS:
                return "Profile";
            case INBOX_TOP: case INBOX_STORIES: case INBOX_MESSAGES: case CHAT_TOP: case CHAT_MESSAGES: case CHAT_BOX:
                return "Inbox";
            case SEARCH_TOP: case SEARCH_RESULTS:
                return "Search";
            default:
                return "Other";
        }
    }

    private String splitView() {
        Rect comments = found.panes.get(Section.COMMENT_LIST), other = null;
        for (Map.Entry<Section, Rect> each : found.panes.entrySet()) {
            if (!each.getKey().isInComments()) other = each.getValue();
        }
        if (comments == null || other == null || comments.left < other.right && other.left < comments.right) return "no";
        return "yes, with the comments on the " + (comments.left < other.left ? "left" : "right");
    }

    @Nullable
    private String page() {
        for (Object at = element.view; at instanceof View; at = ((View) at).getParent()) {
            Object page = Pages.of((View) at);
            if (page != null) return page.getClass().getName();
        }
        return null;
    }

    @Nullable
    private String adapter() {
        for (ViewParent at = element.view.getParent(); at instanceof View; at = at.getParent()) {
            Object adapter = Reflect.invoke(at, "getAdapter");
            if (adapter != null) return adapter.getClass().getName() + " in " + ScreenLayout.className(at.getClass());
        }
        return null;
    }

    /** TikTok's own words. Anything else may be a person's, and only counts as being there. */
    private String texts() {
        if (element.texts().isEmpty()) return "none";
        List<String> parts = new ArrayList<>();
        for (TikTokLabels.Label label : element.labels) {
            String english = label.english == null || label.english.equals(label.text) ? "" : ", in English \"" + label.english + "\"";
            parts.add("\"" + label.text + "\"" + english + ", string " + strings(label.ids));
        }
        if (parts.size() < element.texts().size()) parts.add(parts.isEmpty() ? "has text, left out" : "has other text, left out");
        return TextUtils.join("; ", parts).replace('\n', ' ');
    }

    private String strings(List<Integer> ids) {
        List<String> parts = new ArrayList<>();
        String name = "name " + MISSING;
        for (int id : ids.subList(0, Math.min(MOST_STRINGS, ids.size()))) {
            parts.add(hex(id));
            try {
                name = resources.getResourceEntryName(id);
            } catch (Resources.NotFoundException unnamed) {
                // Most of TikTok's strings have only a number.
            }
        }
        if (ids.size() > MOST_STRINGS) parts.add(ids.size() - MOST_STRINGS + " more");
        parts.add(name);
        return TextUtils.join(", ", parts);
    }

    private String place() {
        Rect now = ElementFinder.seenIn(element.view, found.area), at = now == null ? element.at : now;
        return size(at.width(), at.height()) + ", " + dp(at.left) + " dp from the left and " + dp(at.top) + " dp from the top";
    }

    private String size(int width, int height) {
        return dp(width) + " x " + dp(height) + " dp";
    }

    private int dp(int pixels) {
        return Math.round(pixels / resources.getDisplayMetrics().density);
    }

    /** Up to the first that's as large as the section. */
    private List<View> parents() {
        List<View> parents = new ArrayList<>();
        for (ViewParent at = element.view.getParent(); at instanceof View; at = at.getParent()) {
            parents.add((View) at);
            if (element.area.equals(ElementFinder.seenIn((View) at, element.area))) break;
        }
        return parents;
    }

    private void addChildren(ViewGroup group, String start) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (++children <= MOST_CHILDREN) addLine(start, () -> describe(child));
            if (child instanceof ViewGroup) addChildren((ViewGroup) child, "  " + start);
        }
    }

    private String describe(View view) {
        StringBuilder line = new StringBuilder(ScreenLayout.className(view.getClass()));
        if (view.getId() == View.NO_ID) {
            line.append(", no id");
        } else {
            String name = ScreenLayout.entryName(view, resources);
            line.append(", id ").append(hex(view.getId())).append(' ').append(name == null ? "name " + MISSING : name);
        }
        String tap = ViewListeners.describe(ViewListeners.onClick(view));
        String hold = ViewListeners.describe(ViewListeners.onLongClick(view));
        if (tap != null) line.append(", tap ").append(tap);
        if (hold != null) line.append(", hold ").append(hold);
        return line.toString();
    }

    private static String hex(int id) {
        return String.format(Locale.ROOT, "0x%08x", id);
    }
}
