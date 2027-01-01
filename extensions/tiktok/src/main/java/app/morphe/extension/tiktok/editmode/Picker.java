/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.content.Context;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.editmode.EditScreens.Screen;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds out what on the screen a tap was about, and asks when it may have been more than one thing.
 * While it's on there are no outlines, and the bar is only the {@link PickerControl}.
 */
final class Picker {
    private final EditModeWindow window;
    private final Activity activity;
    private final Context context;
    private final TikTokLabels labels;
    final PickerControl control;
    @Nullable PickList list;
    private boolean on;
    /** The tap the list is about, or null when it's about everything. */
    @Nullable private Point tapped;
    private long movedAt;

    Picker(EditModeWindow window, Context context, TikTokLabels labels) {
        this.window = window;
        this.activity = window.getActivity();
        this.context = context;
        this.labels = labels;
        control = new PickerControl(context, this::listAll, () -> turn(false));
        control.setVisibility(View.GONE);
    }

    /** Whether the outlines are out of the way. */
    boolean isUp() {
        return on || list != null;
    }

    /** Someone who can't point at a pixel gets everything as a list right away. */
    void turnOn() {
        boolean pointing = window.isTouched() && !PickList.isExploring(context);
        turn(true);
        if (!pointing) listAll();
    }

    private void turn(boolean on) {
        this.on = on;
        window.forgetTap();
        window.arrange(false);
        window.moveFocus();
    }

    /** A tap that hit no outline, in TikTok's window. */
    void tap(int tapX, int tapY) {
        // The second of two quick taps on the list is no tap on the screen when the list moved away under it.
        long since = SystemClock.uptimeMillis();
        if (since - movedAt < ViewConfiguration.getDoubleTapTimeout()) return;
        window.whenRead(() -> tap(tapX, tapY, since));
    }

    private void tap(int tapX, int tapY, long since) {
        window.place();
        ElementFinder found = window.found;
        int x = Math.max(found.area.left, Math.min(found.area.right - 1, tapX));
        int y = Math.max(found.area.top, Math.min(found.area.bottom - 1, tapY));
        found.elements.name(activity, context, labels, () -> {
            if (!window.takesPicks()) return;
            offer(L10n.t(context, "Under your finger"), at(found, x, y), new Point(x, y), since);
        });
    }

    void listAll() {
        long since = SystemClock.uptimeMillis();
        window.whenRead(() -> {
            window.place();
            ElementFinder found = window.found;
            found.elements.name(activity, context, labels, () -> {
                if (window.takesPicks()) offer(L10n.t(context, "Everything on the screen"), all(found), null, since);
            });
        });
    }

    /** From the top layer down. After the small things the tap only just missed come the video, and the section. */
    private List<Pick> at(ElementFinder found, int x, int y) {
        List<Pick> picks = new ArrayList<>();
        for (ScreenElement element : found.elements.at(x, y, window.counts().elements.keySet())) add(picks, of(found, element));
        Section section = found.sectionAt(x, y, window.placed);
        if (section != Section.VIDEO && found.screen == Screen.VIDEO && found.elements.showsVideoAt(x, y)) {
            picks.add(of(found, Section.VIDEO));
        }
        if (section != null) picks.add(of(found, section));
        return picks;
    }

    /** Of two that would look the same, only the one with more to it. */
    private void add(List<Pick> picks, Pick pick) {
        for (int i = 0; i < picks.size(); i++) {
            ScreenElement same = picks.get(i).element;
            if (!same.at.equals(pick.element.at) && !same.group(context).equals(pick.element.group(context))) continue;
            boolean better = pick.settings > 0 && picks.get(i).settings == 0
                    || (pick.settings > 0) == (picks.get(i).settings > 0) && pick.element.canTap() && !same.canTap();
            if (better) picks.set(i, pick);
            return;
        }
        picks.add(pick);
    }

    /** As they're read, with those that look the same together. */
    private List<Pick> all(ElementFinder found) {
        Map<Object, Pick> picks = new LinkedHashMap<>();
        for (ScreenElement element : found.elements.all) {
            // A box around others is nothing to choose by its name.
            if (!element.offered && element.known == null && !element.canTap() && element.whole == null) continue;
            Pick pick = of(found, element), same = picks.get(element.group(context));
            if (same == null) picks.put(element.group(context), pick);
            else same.alike.add(element);
        }
        return new ArrayList<>(picks.values());
    }

    private Pick of(ElementFinder found, ScreenElement element) {
        Section section = found.elements.sectionOf(element, window.placed);
        return new Pick(section, element, SettingCounts.of(window.counts().elements, element.known), outline(found, section));
    }

    private Pick of(ElementFinder found, Section section) {
        return new Pick(section, null, SettingCounts.of(window.counts().sections, section), outline(found, section));
    }

    private Rect outline(ElementFinder found, Section section) {
        Rect outline = window.placed.get(section);
        return outline == null ? found.panes.get(section) : outline;
    }

    private void offer(String title, List<Pick> picks, @Nullable Point tapped, long since) {
        if (picks.isEmpty()) return;
        remove();
        if (picks.size() == 1) {
            open(picks.get(0), since);
            return;
        }
        SettingsUi.syncDarkMode(activity);
        this.tapped = tapped;
        list = new PickList(context, title, picks, pick -> fitList(),
                pick -> open(pick, SystemClock.uptimeMillis()), this::close);
        ((ViewGroup) window.getView()).addView(list);
        window.arrange(false);
        EditModeWindow.moveFocus(list.row(list.picked()), list.title());
        EditMode.logTime("Listing what to pick from", since, list);
        PickList shown = list;
        ElementPictures.read(activity, new Rect(window.found.area), screen -> {
            if (screen != null && shown == list) list.show(screen);
        });
    }

    /** Off what was tapped, or off what's picked now. */
    private void fitList() {
        if (list == null) return;
        List<Rect> places = list.picked().places();
        Point clear = tapped != null ? tapped : places.isEmpty() ? new Point() : new Point(places.get(0).centerX(), places.get(0).centerY());
        if (list.fit(window.getView(), clear.x, clear.y)) movedAt = SystemClock.uptimeMillis();
        window.mark();
    }

    private void open(Pick pick, long since) {
        if (list != null && pick.isReport()) pick.picture = list.pictureOf(pick);
        remove();
        window.open(pick.section, pick, since);
    }

    private void close() {
        remove();
        window.arrange(false);
        window.moveFocus();
    }

    /** What was on the screen isn't where it was, once that has another size. */
    void closeList() {
        if (list != null) close();
    }

    private void remove() {
        if (list == null) return;
        ((ViewGroup) window.getView()).removeView(list);
        list = null;
    }

    /** From the list to the screen, and from the picker to the outlines. */
    boolean back() {
        if (!isUp()) return false;
        if (list != null) close();
        else turn(false);
        return true;
    }

    /** Where the picked one is, with room for the line around it. */
    List<Rect> marks() {
        if (list == null) return Collections.emptyList();
        List<Rect> marks = new ArrayList<>();
        int line = SettingsUi.dp(context, ElementMarks.WIDTH_DP);
        for (Rect at : list.picked().places()) {
            Rect mark = new Rect(at);
            mark.inset(-line, -line);
            if (mark.intersect(window.found.area)) marks.add(mark);
        }
        return marks;
    }

    /** Follows the screen. An open sheet has all of it. */
    void place(boolean sheet) {
        control.setVisibility(on && list == null && !sheet ? View.VISIBLE : View.GONE);
        if (on) control.place(window.found.area, window.found.elements.places());
        fitList();
    }
}
