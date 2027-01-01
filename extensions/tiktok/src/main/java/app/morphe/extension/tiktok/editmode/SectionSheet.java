/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BulletSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.shared.settings.preference.AbstractPreferenceFragment;
import app.morphe.extension.tiktok.blockauthor.BlockAuthorOverlay;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.feed.VideoOverlayHider;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.preference.AccountSettingsPreference;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.RestartPendingPreference;
import app.morphe.extension.tiktok.settings.preference.SettingsActionBanner;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The sheet of the section that's open: its elements, and the settings of the one that's picked. */
final class SectionSheet extends LinearLayout implements EditModeRows.Host, SheetHandle.Sheet {
    private static final float MOST_OF_HEIGHT = 0.6f;
    private static final int LEAST_SETTINGS_DP = 120;
    /** From this width the sheet stands beside the section, as the settings' two panes do. */
    private static final int WIDE_DP = 600;
    private static final int PANEL_DP = 400;
    /** What the pinned picture shows around an element, so there's room for it to grow. */
    private static final int AROUND_DP = 12;
    /** By then TikTok has drawn a change, and a change that needs a new view has had time for one. */
    private static final int DRAWN_MS = 100, SHOWN_MS = 500;
    /** How many changes are named before the rest is only counted, in the question and over the settings. */
    private static final int MOST_NAMES = 5, MOST_RESTARTS = 2;

    private final Activity activity;
    private final EditScreens.Section section;
    private final EditModeRows rows;
    private final Runnable onChange, onClosed;
    private final EditSession session = new EditSession();
    private final List<SettingsPageRows.Row> settings = new ArrayList<>();
    private final Map<Element, ElementTile> tiles = new EnumMap<>(Element.class);
    /** The first view of each element when the screen was last read. */
    private final Map<Element, View> pictured = new EnumMap<>(Element.class);
    private final Set<Setting<?>> later = new HashSet<>();
    private final Runnable readPictures = () -> EditMode.guard(this::readPictures);
    private final SheetHandle handle;
    private final TitleRow top;
    private final TextView save;
    /** Up while Save restarts TikTok, and says what for. */
    private final TextView restartFor;
    /** Up while the settings that Save changes belong to another account than the one signed in. */
    private final TextView otherAccount;
    private final PinnedPreview preview;
    private final LinearLayout head;
    private final TileStrip strip;
    final LooseTiles loose;
    /** Null in a section that's short enough without it. */
    @Nullable private final SectionSearch search;
    @Nullable private ElementTile everything;
    /** Whether a keyboard stops at what's above the settings. */
    private boolean hasTiles;
    /** The list was laid out, and a keyboard has its place in it. */
    private boolean started;
    @Nullable private Element picked;
    /** The screen as it was last read, and where things were on it then. */
    @Nullable private ElementPictures screen;
    private Map<Element, List<Rect>> at;
    /** All of the screen from before the first change, or null when that couldn't be read. */
    @Nullable private ElementPictures unchanged;
    private boolean unreadable;
    /** What the pinned picture showed of the picked element at first. It keeps showing that much. */
    @Nullable private Rect atFirst;
    /** When the screen is read next, or 0, and the latest time a change asked for. */
    private long nextRead, lastAsked;
    /** The element whose report is open instead of the settings, and the page it's on. */
    @Nullable private ScreenElement reported;
    @Nullable private ReportPage report;
    /** The picker opened a report, and there's nothing behind it to go back to. */
    private final boolean reportOnly;
    private ElementFinder found;
    private Map<EditScreens.Section, Rect> placed;
    private Map<Element, ElementPictures.Look> before = Collections.emptyMap();
    private Rect bars = new Rect();
    private int windowWidth, windowHeight, keyboard, tallest;
    private boolean beside, onLeft;
    @Nullable private AlertDialog saveQuestion;
    /** Something is being written, and the sheet closes after it. */
    private boolean busy;
    /** TikTok starts again once the sheet is closed. */
    private boolean restarting;
    /** The window is gone. */
    private boolean dropped;

    /**
     * {@code start} is what the picker chose, or null from a section's outline. {@code onChange} runs
     * when something the screen is marked with is different, and {@code onClosed} once the section's
     * changes are all saved or all undone.
     */
    SectionSheet(Activity activity, Context context, EditScreens.Section section, @Nullable Pick start,
            ElementFinder found, Map<EditScreens.Section, Rect> placed, TikTokLabels labels, EditModeRows rows,
            Runnable onChange, Runnable onClosed) {
        super(context);
        this.activity = activity;
        this.section = section;
        this.found = found;
        this.placed = placed;
        this.rows = rows;
        this.onChange = onChange;
        this.onClosed = onClosed;
        for (SettingsPageRows.Row row : rows.all()) if (EditScreens.place(row) == section) settings.add(row);

        setOrientation(VERTICAL);
        handle = new SheetHandle(this, this);
        addView(handle);
        save = TitleRow.action(context, L10n.t(context, "Save"), true, this::save);
        save.setEnabled(false);
        top = TitleRow.inSheet(context, EditScreens.title(context, section),
                save, TitleRow.action(context, L10n.t(context, "Close"), false, this::close));
        // The handle has its own room above the title.
        top.setPaddingRelative(top.getPaddingStart(), 0, top.getPaddingEnd(), 0);
        addView(top);
        int side = SettingsUi.dp(context, 16);
        restartFor = SettingsUi.text(context, "", SettingsUi.TEXT_LABEL, SettingsUi.textSecondary(), Typeface.NORMAL);
        restartFor.setPaddingRelative(side, 0, side, SettingsUi.dp(context, 8));
        restartFor.setVisibility(GONE);
        addView(restartFor);
        otherAccount = RestartPendingPreference.button(context, pressed -> EditMode.guard(this::restartForAccount));
        otherAccount.setForeground(SettingsUi.focusRing(context, SettingsUi.RADIUS_SETTINGS_CARD));
        otherAccount.setVisibility(GONE);
        LayoutParams room = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        room.setMargins(side, 0, side, SettingsUi.dp(context, 8));
        addView(otherAccount, room);
        preview = new PinnedPreview(context);
        addView(preview);

        rows.open(session, this);
        ListView list = (ListView) rows.getView();
        head = new LinearLayout(context);
        head.setOrientation(VERTICAL);
        // A screen reader goes to what's in it, and not to the list's item around that.
        head.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        strip = new TileStrip(context);
        addElements();
        hasTiles = !tiles.isEmpty();
        search = EditModeRows.isLong(settings) ? new SectionSearch(context, new Finder()) : null;
        if (search != null) list.addHeaderView(search);
        list.addHeaderView(head, null, hasTiles);
        loose = new LooseTiles(activity, strip, reader -> {
            ElementFinder now = this.found;
            Map<EditScreens.Section, Rect> outlines = this.placed;
            now.elements.name(activity, context, labels,
                    () -> reader.read(now.elements.besides(context, section, outlines, tiles.keySet())));
        }, this::openReport, this::showTiles);
        showTiles();
        addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        at = places();
        showAccount();
        reportOnly = start != null && start.isReport();
        if (reportOnly) {
            openReport(start.element, start.picture);
            return;
        }
        pick(start == null ? picked : start.element == null ? null : start.element.known);
        // The last section may have left it scrolled.
        toTop();
        loose.lookSoon(0);
        readPicturesSoon(0);
    }

    /** The ones in sight first, then those only a setting names, so something hidden can come back. */
    private void addElements() {
        Context context = getContext();
        int side = SettingsUi.dp(context, 16), gap = SettingsUi.dp(context, 8);
        boolean everythingFirst = isMostlyAboutNoElement();
        if (!settings.isEmpty()) {
            everything = new ElementTile(context, L10n.t(context, "Everything in this section"), () -> pick(null));
        }
        if (everythingFirst) strip.add(everything);
        for (boolean inSight : new boolean[] {true, false}) {
            for (Element element : Element.values()) {
                if (element.section != section || found.views.containsKey(element) != inSight || settingsOf(element).isEmpty()) continue;
                ElementTile tile = new ElementTile(context, SettingMatch.title(context, element), () -> pick(element));
                tiles.put(element, tile);
                strip.add(tile);
                if (inSight && picked == null && !everythingFirst) picked = element;
            }
        }
        if (settings.isEmpty()) {
            TextView none = SettingsUi.text(context, L10n.t(context, "Nothing here has a Hushfeed setting yet"),
                    SettingsUi.TEXT_BODY, SettingsUi.textSecondary(), Typeface.NORMAL);
            none.setPaddingRelative(side, gap, side, gap);
            head.addView(none);
            save.setVisibility(GONE);
        } else if (!everythingFirst) {
            strip.add(everything);
        }
        head.addView(strip);
    }

    /** Then it opens on all of its settings, since starting at one element would leave most of them out. */
    private boolean isMostlyAboutNoElement() {
        List<SettingsPageRows.Row> others = new ArrayList<>(settings);
        for (Element element : Element.values()) if (element.section == section) others.removeAll(settingsOf(element));
        return others.size() * 2 > settings.size();
    }

    /** The list takes what's above it for an item of its own only while there's something in it to go to. */
    private void showTiles() {
        boolean some = !isSearching() && !(tiles.isEmpty() && loose.tiles.isEmpty());
        strip.setVisibility(some ? VISIBLE : GONE);
        if (some == hasTiles) return;
        hasTiles = some;
        ListView list = (ListView) rows.getView();
        list.removeHeaderView(head);
        list.addHeaderView(head, null, some);
    }

    private boolean isSearching() {
        return search != null && !search.isEmpty();
    }

    private void toTop() {
        ListView list = (ListView) rows.getView();
        list.setSelection(0);
        // New rows reach the list a moment later, and it would go back to where it was with them.
        list.post(() -> list.setSelection(0));
    }

    private final class Finder implements SectionSearch.Settings {
        @Override
        public int find(String query) {
            showTiles();
            int found = 0;
            if (isSearching()) found = rows.search(settings, query);
            else rows.show(settingsOf(picked));
            toTop();
            return found;
        }

        @Override
        public void findInAll(String query) {
            rows.searchAll(query);
        }
    }

    private List<SettingsPageRows.Row> settingsOf(@Nullable Element element) {
        if (element == null) return settings;
        List<SettingsPageRows.Row> named = new ArrayList<>();
        for (SettingsPageRows.Row row : settings) if (element.isNamedBy(row)) named.add(row);
        return named;
    }

    private void pick(@Nullable Element element) {
        picked = element;
        atFirst = null;
        for (Map.Entry<Element, ElementTile> tile : tiles.entrySet()) tile.getValue().setPicked(tile.getKey() == element);
        if (everything != null) everything.setPicked(element == null);
        preview.showNow();
        showPicture();
        rows.show(settingsOf(element));
        onChange.run();
    }

    private void showPicture() {
        if (settings.isEmpty()) return;
        showPicture(preview, session.isChanged() ? unchanged : null);
        showParts();
    }

    private void showPicture(PinnedPreview in, @Nullable ElementPictures unchanged) {
        Rect frame = unreadable ? null : frame();
        boolean goes = isGoing(picked);
        // The section's own name is the sheet's title already.
        if (frame == null) in.showName(picked == null ? "" : SettingMatch.title(getContext(), picked), goes);
        else in.showPart(picked == null ? EditScreens.title(getContext(), section)
                : SettingMatch.title(getContext(), picked), goes, screen, unchanged, frame, going(at));
    }

    @Override
    public View picture(Context context) {
        if (unreadable || frame() == null) return null;
        PinnedPreview picture = new PinnedPreview(context);
        showPicture(picture, null);
        return new DialogPicture(picture);
    }

    /** Around what's picked, wherever it was and is, so a change of its size or place shows. */
    @Nullable
    private Rect frame() {
        if (!at.containsKey(picked)) return null;
        Rect frame = new Rect();
        for (Rect each : at.get(picked)) frame.union(each);
        if (picked == null) return frame;
        if (atFirst == null) {
            int around = SettingsUi.dp(getContext(), AROUND_DP);
            atFirst = new Rect(frame);
            atFirst.inset(-around, -around);
        }
        frame.union(atFirst);
        return frame.intersect(found.area) ? frame : null;
    }

    /** Where this section's elements are now, and under null all of it. */
    private Map<Element, List<Rect>> places() {
        Map<Element, List<Rect>> places = new HashMap<>();
        Rect all = new Rect();
        if (placed.containsKey(section)) all.set(placed.get(section));
        for (Element element : found.views.keySet()) {
            List<Rect> of = element.section == section ? found.placesOf(element) : Collections.emptyList();
            if (of.isEmpty()) continue;
            places.put(element, of);
            for (Rect each : of) all.union(each);
        }
        if (!all.isEmpty()) places.put(null, Collections.singletonList(all));
        return places;
    }

    private void openReport(ScreenElement element, @Nullable Bitmap bitmap) {
        reported = element;
        report = new ReportPage(activity, getContext(), element, bitmap,
                ElementReport.of(activity, element, section, found), matches(element), rows, this::back);
        addView(report);
        showParts();
        showAccount();
        onChange.run();
        EditModeWindow.moveFocus(report, report.title());
    }

    /**
     * The settings the search finds for what {@code element} is. With none, the hides for what this
     * section can have and edit mode doesn't see, since that may be what it is.
     */
    private List<SettingsPageRows.Row> matches(ScreenElement element) {
        String meaning = element.meaning(getContext());
        List<SettingsPageRows.Row> matches = meaning == null ? new ArrayList<>()
                : SettingsPageRows.matching(rows.all(), meaning);
        if (!matches.isEmpty() || element.known != null) return matches;
        for (Element missing : Element.values()) {
            if (missing.section != section || found.views.containsKey(missing)) continue;
            for (SettingsPageRows.Row row : settings) {
                if (row.hides && missing.isHiddenBy(row) && !matches.contains(row)) matches.add(row);
            }
        }
        return matches;
    }

    /** From a report or a search to all of the settings, and from there out of the sheet. */
    void back() {
        if (report == null && !handle.isDown() && isSearching()) {
            search.clear();
            return;
        }
        if (report == null || reportOnly) {
            close();
            return;
        }
        View tile = loose.tileOf(reported);
        removeView(report);
        report = null;
        reported = null;
        showParts();
        showAccount();
        onChange.run();
        if (tile == null) EditModeWindow.moveFocus(this, title());
        else EditModeWindow.moveFocus(tile, tile);
    }

    View title() {
        return top.title;
    }

    /** A report covers all of the rest, and of that the strip has only the picture and the buttons. */
    private void showParts() {
        boolean strip = handle.isDown(), inTitle = strip && !preview.isEmpty();
        if (inTitle != (preview.getParent() == top)) {
            ((ViewGroup) preview.getParent()).removeView(preview);
            top.setInstead(inTitle ? preview : null);
            if (!inTitle) addView(preview, indexOfChild(otherAccount) + 1, generateDefaultLayoutParams());
            preview.setInStrip(inTitle ? handle::performClick : null);
        }
        int shown = report == null ? VISIBLE : GONE;
        handle.setVisibility(shown);
        top.setVisibility(shown);
        preview.setVisibility(shown);
        rows.getView().setVisibility(strip ? GONE : shown);
        restartFor.setVisibility(strip || !session.needsRestart() ? GONE : shown);
    }

    /** Down to the strip, which has nothing to type in, or back up. */
    @Override
    public void setDown(boolean down) {
        InputMethodManager typing = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (down && typing != null) typing.hideSoftInputFromWindow(getWindowToken(), 0);
        showParts();
        settle();
    }

    @Override
    public int way() {
        int strip = top.getTop() + (preview.isEmpty() ? top.getHeight() : top.heightInstead());
        if (otherAccount.getVisibility() == VISIBLE) {
            strip += otherAccount.getHeight() + ((MarginLayoutParams) otherAccount.getLayoutParams()).bottomMargin;
        }
        return getHeight() - strip - barUnder();
    }

    /** What of the sheet's height is behind the navigation bar, which the keyboard covers. */
    private int barUnder() {
        return keyboard == 0 ? bars.bottom : 0;
    }

    private void showAccount() {
        AccountSettingsPreference.refreshOwed(activity);
        boolean owed = AbstractPreferenceFragment.restartPending.contains(AccountSettingsPreference.RESTART_KEY);
        if (owed) RestartPendingPreference.refresh(otherAccount);
        otherAccount.setVisibility(owed && report == null ? VISIBLE : GONE);
    }

    private void restartForAccount() {
        restarting = true;
        close();
    }

    /**
     * Along the bottom of a phone, or where there's room, on the side that covers less of the section,
     * and above {@code keyboard}, which is how much of the window that takes.
     */
    void fit(View window, @Nullable Rect outline, int keyboard) {
        int width = window.getWidth(), panel = SettingsUi.dp(getContext(), PANEL_DP);
        if (width != windowWidth || window.getHeight() != windowHeight) {
            windowWidth = width;
            windowHeight = window.getHeight();
            tallest = 0;
            unchanged = null;
            beside = width >= SettingsUi.dp(getContext(), WIDE_DP);
            boolean endIsLeft = getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int left = covered(outline, 0, panel), right = covered(outline, width - panel, width);
            onLeft = beside && (left == right ? endIsLeft : left < right);
            setLayoutParams(new FrameLayout.LayoutParams(beside ? panel : ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | (onLeft ? Gravity.LEFT : Gravity.RIGHT)));
            GradientDrawable surface = SettingsUi.roundedSurface(getContext(), 0, false);
            surface.setColor(SettingsUi.background());
            float round = beside ? 0 : SettingsUi.dp(getContext(), SettingsUi.RADIUS_OVERLAY);
            surface.setCornerRadii(new float[] {round, round, round, round, 0, 0, 0, 0});
            setBackground(surface);
        }
        bars = SystemBarInsets.current(window);
        this.keyboard = keyboard;
        settle();
    }

    /** Clear of the bars and the keyboard. The strip is at the bottom of the side it's on. */
    private void settle() {
        boolean strip = handle.isDown(), tall = beside && !strip;
        setPadding(beside && !onLeft ? 0 : bars.left, tall ? bars.top : 0, onLeft ? 0 : bars.right, strip ? barUnder() : 0);
        MarginLayoutParams place = (MarginLayoutParams) getLayoutParams();
        int height = tall ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT;
        int above = bars.top - getPaddingTop();
        if (place.height == height && place.bottomMargin == keyboard && place.topMargin == above) return;
        place.height = height;
        place.bottomMargin = keyboard;
        place.topMargin = above;
        setLayoutParams(place);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return handle.pull(event, isAboveSettings(event));
    }

    /** A tap between two rows stays here instead of reaching what's under the sheet. */
    @SuppressLint("ClickableViewAccessibility") // The handle is a button for everyone who can't pull it.
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        handle.pull(event, isAboveSettings(event));
        return true;
    }

    /** Where the sheet can be pulled. A finger on the settings scrolls them. */
    private boolean isAboveSettings(MotionEvent event) {
        return report == null && (handle.isDown() || event.getY() < rows.getView().getTop());
    }

    /** A list lets go of the focus between a tile and a row, and it would end up on the buttons above. */
    @Override
    protected boolean onRequestFocusInDescendants(int direction, Rect from) {
        // Only the search would take it from a finger, and nobody asked to type yet.
        if (isInTouchMode()) return false;
        return rows.getView().isShown() && rows.getView().requestFocus(direction, from)
                || super.onRequestFocusInDescendants(direction, from);
    }

    private static int covered(@Nullable Rect outline, int from, int to) {
        return outline == null ? 0 : Math.max(0, Math.min(to, outline.right) - Math.max(from, outline.left));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int most = MeasureSpec.getSize(heightSpec), room = most;
        // A keyboard lifts the sheet, and only takes from it what the screen hasn't got.
        if (!beside) most = Math.min(most, (int) (windowHeight * MOST_OF_HEIGHT));
        if (handle.isDown()) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST));
            return;
        }
        int above = getPaddingTop();
        for (View view : new View[] {handle, top, restartFor, otherAccount}) {
            if (view.getVisibility() == GONE) continue;
            measureChildWithMargins(view, widthSpec, 0, heightSpec, 0);
            above += view.getMeasuredHeight() + ((LayoutParams) view.getLayoutParams()).bottomMargin;
        }
        // Large text in a split screen would leave them nothing.
        most = Math.min(room, Math.max(most, above + SettingsUi.dp(getContext(), LEAST_SETTINGS_DP)));
        // The settings keep half of the sheet, and what's above them shares the rest.
        preview.setMost(most / 2 - above);
        measureChildWithMargins(preview, widthSpec, 0, heightSpec, 0);
        // With nothing between them, a row's undo would touch Save and Close.
        ((LayoutParams) rows.getView().getLayoutParams()).topMargin =
                preview.getMeasuredHeight() == 0 ? SettingsUi.dp(getContext(), TitleRow.ACTION_GAP_DP) : 0;
        if (beside) {
            super.onMeasure(widthSpec, heightSpec);
            return;
        }
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST));
        // It would jump under the finger if it shrank for an element with fewer settings.
        tallest = Math.min(most, Math.max(tallest, getMeasuredHeight()));
        if (getMeasuredHeight() < tallest) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(tallest, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        handle.place();
        if (started) return;
        started = true;
        if (search == null || !hasTiles || isInTouchMode()) return;
        // At the tiles, with the search in sight over them.
        ListView list = (ListView) rows.getView();
        list.post(() -> {
            // It has no height yet while the list is still where the last section left it.
            search.measure(MeasureSpec.makeMeasureSpec(list.getWidth(), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
            list.setSelectionFromTop(1, search.getMeasuredHeight());
        });
    }

    /** TikTok laid its screen out again, maybe for another video. */
    void update(ElementFinder found, Map<EditScreens.Section, Rect> placed) {
        this.found = found;
        this.placed = placed;
        if (reportOnly) return;
        loose.screenChanged();
        boolean moved = false;
        for (Element element : tiles.keySet()) {
            if (!found.views.containsKey(element)) continue;
            View now = found.views.get(element).get(0), last = pictured.get(element);
            if (now == last) continue;
            moved = true;
            // What didn't show on the last video shows on this one.
            if (last != null && !later.isEmpty()) {
                later.clear();
                rows.refreshNotes();
            }
        }
        // Something may look different in the same place, but that can wait.
        readPicturesSoon(moved || !places().equals(at) ? DRAWN_MS : SHOWN_MS);
    }

    /** Where Save takes something off the screen. */
    List<Rect> going() {
        return going(places());
    }

    private List<Rect> going(Map<Element, List<Rect>> places) {
        List<Rect> going = new ArrayList<>();
        for (Map.Entry<Element, List<Rect>> place : places.entrySet()) {
            if (place.getKey() != null && isGoing(place.getKey())) going.addAll(place.getValue());
        }
        if (going.isEmpty() && places.containsKey(null) && isGoing(null)) going.add(inside(places.get(null).get(0)));
        return going;
    }

    /** Around each view of the picked element, but not over the outline of its section. */
    List<Rect> picked(@Nullable Rect outline) {
        List<Rect> places = picked == null || reported != null ? new ArrayList<>() : found.placesOf(picked);
        Rect alone = reported == null ? null : ElementFinder.placeOf(reported.view, found.area);
        if (alone != null) places.add(alone);
        int line = SettingsUi.dp(getContext(), ElementMarks.WIDTH_DP);
        for (Rect at : places) {
            boolean within = outline != null && outline.contains(at);
            at.inset(-line, -line);
            // One that reaches out of the outline, such as the progress bar, keeps all of its line.
            if (within) at.intersect(inside(outline));
        }
        return places;
    }

    private Rect inside(Rect outline) {
        Rect inside = new Rect(outline);
        int line = SettingsUi.dp(getContext(), SectionOutlines.WIDTH_DP);
        inside.inset(line, line);
        return inside;
    }

    /** Whether Save hides {@code element}, or the section it's in. Null asks about the section alone. */
    private boolean isGoing(@Nullable Element element) {
        // Someone else's photo stays when you hide your own.
        if (element == Element.PROFILE_PHOTO && !found.ownProfile) return false;
        for (SettingsPageRows.Row row : settings) {
            if (session.hides(row.setting()) && (SettingMatch.isAbout(row, section.names)
                    || element != null && element.isHiddenBy(row))) return true;
        }
        return false;
    }

    /** Another screen was over TikTok, such as a full settings page. */
    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) return;
        EditMode.guard(this::showAccount);
        if (!reportOnly) readPicturesSoon(SHOWN_MS);
    }

    /** Changes that keep coming don't put off the reading that's due already. They get one after it. */
    private void readPicturesSoon(int delay) {
        long due = SystemClock.uptimeMillis() + delay;
        lastAsked = Math.max(lastAsked, due);
        if (nextRead != 0 && nextRead <= due) return;
        removeCallbacks(readPictures);
        nextRead = due;
        postDelayed(readPictures, delay);
    }

    private void readPictures() {
        nextRead = 0;
        long left = lastAsked - SystemClock.uptimeMillis();
        if (left > 0) readPicturesSoon((int) left);
        for (Element element : tiles.keySet()) {
            if (found.views.containsKey(element)) pictured.put(element, found.views.get(element).get(0));
        }
        Map<Element, List<Rect>> places = places();
        Rect part = new Rect(atFirst == null ? new Rect() : atFirst);
        for (List<Rect> of : places.values()) for (Rect each : of) part.union(each);
        int around = SettingsUi.dp(getContext(), AROUND_DP);
        part.inset(-around, -around);
        // What's picked may grow into any of what's around it.
        if (!session.isTouched()) part.set(found.area);
        else if (!part.intersect(found.area)) part.setEmpty();
        ElementPictures.read(activity, part, screen -> {
            if (!isAttachedToWindow()) return;
            this.screen = screen;
            if (!session.isTouched()) unchanged = screen;
            at = places;
            unreadable = screen == null;
            for (Map.Entry<Element, ElementTile> tile : tiles.entrySet()) {
                Bitmap picture = unreadable || !places.containsKey(tile.getKey()) ? null
                        : screen.of(places.get(tile.getKey()).get(0));
                if (picture != null) tile.getValue().show(picture);
            }
            showPicture();
        });
        loose.readPictures();
    }

    @Override
    public void changing() {
        EditMode.guard(() -> before = looks());
    }

    @Override
    public void changed(Setting<?> setting) {
        EditMode.guard(() -> showChange(setting));
    }

    private void showChange(Setting<?> setting) {
        later.remove(setting);
        save.setEnabled(session.isChanged());
        save.setText(saveLabel());
        restartFor.setText(restarts(MOST_RESTARTS));
        for (Map.Entry<Element, ElementTile> tile : tiles.entrySet()) tile.getValue().setGray(isGoing(tile.getKey()));
        everything.setGray(isGoing(null));
        preview.showNow();
        showPicture();
        onChange.run();
        if (session.waits(setting)) return;
        refreshScreen();
        Map<Element, ElementPictures.Look> was = before;
        postDelayed(() -> EditMode.guard(() -> checkShown(setting, was)), SHOWN_MS);
        readPicturesSoon(DRAWN_MS);
    }

    /** What the settings screen leaves to the feed's next layout, since the feed is right there. */
    private void refreshScreen() {
        VideoOverlayHider.refresh();
        BlockAuthorOverlay.refresh();
        activity.getWindow().getDecorView().requestLayout();
    }

    private Map<Element, ElementPictures.Look> looks() {
        Map<Element, ElementPictures.Look> looks = new EnumMap<>(Element.class);
        for (Element element : found.views.keySet()) {
            if (element.section == section) looks.put(element, ElementPictures.Look.of(found.views.get(element)));
        }
        return looks;
    }

    /** Says when a change will show, if the elements it's about still look the way they did. */
    private void checkShown(Setting<?> setting, Map<Element, ElementPictures.Look> was) {
        if (!isAttachedToWindow()) return;
        Map<Element, ElementPictures.Look> is = looks();
        Set<Element> about = new HashSet<>();
        for (SettingsPageRows.Row row : settings) {
            if (row.setting() != setting) continue;
            for (Element element : tiles.keySet()) if (element.isNamedBy(row)) about.add(element);
        }
        if (about.isEmpty()) about.addAll(is.keySet());
        // Nothing of the video itself can be looked at, but it stands still, so nothing new shows on it.
        boolean same = was.isEmpty() ? section == EditScreens.Section.VIDEO : was.keySet().equals(is.keySet());
        for (Element element : about) {
            if (!same || !is.containsKey(element)) continue;
            same = is.get(element) != null && was.get(element) != null && is.get(element).isLike(was.get(element));
        }
        if (same) later.add(setting);
        rows.refreshNotes();
        readPicturesSoon(0);
    }

    @Override
    public String showsLater(Setting<?> setting) {
        if (!later.contains(setting) || !session.isChanged(setting)) return null;
        for (SettingsPageRows.Row row : settings) {
            if (row.setting() == setting) return SettingMatch.showsLater(getContext(), row);
        }
        return null;
    }

    @Override
    public String hiddenBy(Setting<?> setting) {
        for (SettingsPageRows.Row row : settings) {
            if (row.setting() != setting) continue;
            if (SettingMatch.isAbout(row, section.names)) return EditScreens.title(getContext(), section);
            for (Element element : tiles.keySet()) {
                if (element.isHiddenBy(row)) return SettingMatch.title(getContext(), element);
            }
        }
        return null;
    }

    private String saveLabel() {
        return restarting || session.needsRestart() ? L10n.t(getContext(), "Save and restart") : L10n.t(getContext(), "Save");
    }

    /** Which of the changes TikTok has to restart for. */
    private String restarts(int most) {
        List<String> names = rows.changes(true);
        String some = TextUtils.join(", ", names.subList(0, Math.min(most, names.size())));
        if (names.size() > most) some += " " + more(names.size() - most);
        return L10n.f(getContext(), "Restart needed for: %1$s", some);
    }

    private String more(int count) {
        return L10n.quantity(getContext(), count, "and 1 more", "and %1$d more");
    }

    /** The changes by name, one a line. */
    private CharSequence changes() {
        SpannableStringBuilder text = new SpannableStringBuilder();
        List<String> names = rows.changes(false);
        for (String name : names.subList(0, Math.min(MOST_NAMES, names.size()))) {
            if (text.length() > 0) text.append('\n');
            text.append(name, new BulletSpan(SettingsUi.dp(getContext(), 8)), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (names.size() > MOST_NAMES) text.append('\n').append(more(names.size() - MOST_NAMES));
        if (session.needsRestart()) text.append("\n\n").append(restarts(MOST_NAMES));
        return text;
    }

    private void save() {
        if (busy) return;
        busy = true;
        restarting |= session.needsRestart();
        // A restart is seen without a word.
        boolean tells = !restarting;
        rows.save(all -> {
            finish(all);
            if (all && tells && EditMode.isOpen()) Utils.showToastShort(L10n.t(activity, "Saved"));
        });
    }

    private void restart() {
        try {
            RestartPendingPreference.restartTo(activity, null);
        } catch (RuntimeException ex) {
            Logger.printException(() -> "Could not restart TikTok from edit mode", ex);
            SettingsActionBanner.showNotice(activity,
                    L10n.t(activity, "Couldn't restart TikTok. Close it and open it again."));
        }
    }

    void close() {
        if (busy || saveQuestion != null && saveQuestion.isShowing()) return;
        if (!session.isChanged()) {
            discard();
            return;
        }
        saveQuestion = new AlertDialog.Builder(activity)
                .setCustomTitle(SettingsUi.dialogTitle(activity, L10n.t(activity, "Save your changes?")))
                .setMessage(changes())
                .setPositiveButton(saveLabel(), (dialog, which) -> EditMode.guard(this::save))
                .setNegativeButton(L10n.t(activity, "Discard"), (dialog, which) -> EditMode.guard(this::discard))
                .setNeutralButton(L10n.t(activity, "Keep editing"), null)
                .setOnDismissListener(gone -> {
                    if (!busy) restarting = false;
                })
                .show();
        SettingsUi.styleStandardAlertDialog(saveQuestion);
    }

    private void discard() {
        busy = true;
        rows.undo(session, this::finish);
    }

    /** Edit mode is going away under the sheet, and what wasn't saved goes with it. */
    void drop() {
        dropped = true;
        if (saveQuestion != null) saveQuestion.dismiss();
        // What's being written goes through, and comes back here if it can't.
        if (busy) return;
        boolean changed = session.isChanged();
        rows.undo(session, all -> {
            refreshScreen();
            if (session.replaced().isEmpty()) {
                if (changed) UnsavedNotice.owe(UnsavedNotice.Outcome.DROPPED);
                return;
            }
            // The user takes over from here, and the next start mustn't undo what they do about it.
            session.end();
            UnsavedNotice.owe(UnsavedNotice.Outcome.KEPT);
        });
    }

    private void finish(boolean all) {
        boolean restarts = restarting;
        busy = false;
        restarting = false;
        if (!all) {
            if (dropped) drop();
            else if (EditMode.isOpen()) SettingsActionBanner.showNotice(activity, L10n.t(activity, "Couldn't save the change. Try again."));
            return;
        }
        refreshScreen();
        onClosed.run();
        if (restarts) restart();
    }

    /** Gives the list back, for the next sheet. */
    void release() {
        removeCallbacks(readPictures);
        loose.release();
        ListView list = (ListView) rows.getView();
        if (list == null) return;
        list.setVisibility(VISIBLE);
        if (search != null) list.removeHeaderView(search);
        list.removeHeaderView(head);
        removeView(list);
        rows.close();
    }
}
