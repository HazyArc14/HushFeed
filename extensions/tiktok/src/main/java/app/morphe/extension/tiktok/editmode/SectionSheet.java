/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.tiktok.blockauthor.BlockAuthorOverlay;
import app.morphe.extension.tiktok.editmode.SettingMatch.Element;
import app.morphe.extension.tiktok.feed.VideoOverlayHider;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.preference.EditModeRows;
import app.morphe.extension.tiktok.settings.preference.RestartPendingPreference;
import app.morphe.extension.tiktok.settings.preference.SettingsActionBanner;
import app.morphe.extension.tiktok.settings.preference.SettingsPageRows;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The sheet of the section that's open: its elements, and the settings of the one that's picked. */
final class SectionSheet extends LinearLayout implements EditModeRows.Host {
    private static final float MOST_OF_HEIGHT = 0.6f;
    /** From this width the sheet stands beside the section, as the settings' two panes do. */
    private static final int WIDE_DP = 600;
    private static final int PANEL_DP = 400;
    static final int PICTURE_DP = 120;
    /** By then TikTok has drawn a change, and a change that needs a new view has had time for one. */
    private static final int DRAWN_MS = 100, SHOWN_MS = 500;

    private final Activity activity;
    private final EditScreens.Section section;
    private final EditModeRows rows;
    private final Runnable onChange, onClosed;
    private final EditSession session = new EditSession();
    private final List<SettingsPageRows.Row> settings = new ArrayList<>();
    private final Map<Element, ElementTile> tiles = new EnumMap<>(Element.class);
    /** The first view of each element when the pictures were last asked for. */
    private final Map<Element, View> pictured = new EnumMap<>(Element.class);
    private final Map<Element, Bitmap> pictures = new EnumMap<>(Element.class);
    private final Set<Setting<?>> later = new HashSet<>();
    private final Runnable readPictures = () -> EditMode.guard(this::readPictures);
    private final TitleRow top;
    private final TextView save;
    private final LinearLayout head;
    private final ImageView picture;
    final LooseStrip loose;
    private ElementTile everything;
    @Nullable private Element picked;
    /** The element whose report is open instead of the settings, and the page it's on. */
    @Nullable private LooseElement reported;
    @Nullable private ReportPage report;
    private ElementFinder found;
    private Map<EditScreens.Section, Rect> placed;
    private Map<Element, ElementPictures.Look> before = Collections.emptyMap();
    private int windowWidth, windowHeight, tallest;
    private boolean beside, onLeft;
    @Nullable private AlertDialog saveQuestion;
    /** Something is being written, and the sheet closes after it. */
    private boolean busy;

    /**
     * @param placed the outlines on the screen
     * @param onChange something the screen is marked with is different now
     * @param onClosed the section's changes are all saved, or all undone
     */
    SectionSheet(Activity activity, Context context, EditScreens.Section section, ElementFinder found,
            Map<EditScreens.Section, Rect> placed, TikTokLabels labels, EditModeRows rows, Runnable onChange,
            Runnable onClosed) {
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
        save = TitleRow.action(context, L10n.t(context, "Save"), true, this::save);
        save.setEnabled(false);
        top = TitleRow.inSheet(context, EditScreens.title(context, section),
                save, TitleRow.action(context, L10n.t(context, "Close"), false, this::close));
        addView(top);

        rows.open(session, this);
        ListView list = (ListView) rows.getView();
        head = new LinearLayout(context);
        head.setOrientation(VERTICAL);
        // A screen reader goes to what's in it, and not to the list's item around that.
        head.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        picture = ElementTile.picture(context);
        addElements();
        // An item of its own, or a keyboard goes past the tiles, and off them when one is picked.
        list.addHeaderView(head, null, !tiles.isEmpty());
        loose = new LooseStrip(context, activity, labels,
                () -> LooseViews.find(this.found, section, this.placed, tiles.keySet()), this::openReport);
        list.addFooterView(loose, null, false);
        addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        pick(picked);
        readPicturesSoon(0);
    }

    /** The ones in sight first, then those only a setting names, so something hidden can come back. */
    private void addElements() {
        Context context = getContext();
        int side = SettingsUi.dp(context, 16), gap = SettingsUi.dp(context, 8);
        TileStrip strip = new TileStrip(context);
        for (boolean inSight : new boolean[] {true, false}) {
            for (Element element : Element.values()) {
                if (element.section != section || found.views.containsKey(element) != inSight || settingsOf(element).isEmpty()) continue;
                ElementTile tile = new ElementTile(context, SettingMatch.title(context, element), () -> pick(element));
                tiles.put(element, tile);
                strip.add(tile);
                if (inSight && picked == null) picked = element;
            }
        }
        if (settings.isEmpty()) {
            TextView none = SettingsUi.text(context, L10n.t(context, "Nothing here has a Hushfeed setting yet"),
                    SettingsUi.TEXT_BODY, SettingsUi.textSecondary(), Typeface.NORMAL);
            none.setPaddingRelative(side, gap, side, gap);
            head.addView(none);
            save.setVisibility(GONE);
        }
        if (tiles.isEmpty()) return;
        everything = new ElementTile(context, L10n.t(context, "Everything in this section"), () -> pick(null));
        strip.add(everything);
        head.addView(strip);
        LayoutParams below = new LayoutParams(LayoutParams.MATCH_PARENT, SettingsUi.dp(context, PICTURE_DP));
        below.setMargins(side, 0, side, gap);
        head.addView(picture, below);
    }

    private List<SettingsPageRows.Row> settingsOf(@Nullable Element element) {
        if (element == null) return settings;
        List<SettingsPageRows.Row> named = new ArrayList<>();
        for (SettingsPageRows.Row row : settings) if (element.isNamedBy(row)) named.add(row);
        return named;
    }

    private void pick(@Nullable Element element) {
        picked = element;
        for (Map.Entry<Element, ElementTile> tile : tiles.entrySet()) tile.getValue().setPicked(tile.getKey() == element);
        if (everything != null) everything.setPicked(element == null);
        showPicture();
        rows.show(settingsOf(element));
        onChange.run();
    }

    private void showPicture() {
        Bitmap bitmap = picked == null ? null : pictures.get(picked);
        picture.setVisibility(bitmap == null ? GONE : VISIBLE);
        picture.setImageBitmap(bitmap);
        picture.setForeground(picked != null && isGoing(picked) ? ElementMarks.gray(getContext()) : null);
    }

    private void openReport(LooseElement element, @Nullable Bitmap bitmap) {
        reported = element;
        report = new ReportPage(activity, getContext(), element, bitmap,
                ElementReport.of(activity, element, section, found), rows, this::back);
        addView(report);
        showSettings(false);
        EditModeWindow.moveFocus(report, report.title());
    }

    /** From a report to the settings, and from there out of the sheet. */
    void back() {
        if (report == null) {
            close();
            return;
        }
        View tile = loose.tileOf(reported);
        removeView(report);
        report = null;
        reported = null;
        showSettings(true);
        if (tile == null) EditModeWindow.moveFocus(this, title());
        else EditModeWindow.moveFocus(tile, tile);
    }

    View title() {
        return top.title;
    }

    private void showSettings(boolean show) {
        top.setVisibility(show ? VISIBLE : GONE);
        rows.getView().setVisibility(show ? VISIBLE : GONE);
        onChange.run();
    }

    /** Along the bottom of a phone, or where there's room, on the side that covers less of the section. */
    void fit(View window, @Nullable Rect outline) {
        int width = window.getWidth(), panel = SettingsUi.dp(getContext(), PANEL_DP);
        if (width != windowWidth || window.getHeight() != windowHeight) {
            windowWidth = width;
            windowHeight = window.getHeight();
            tallest = 0;
            beside = width >= SettingsUi.dp(getContext(), WIDE_DP);
            boolean endIsLeft = getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int left = covered(outline, 0, panel), right = covered(outline, width - panel, width);
            onLeft = beside && (left == right ? endIsLeft : left < right);
            setLayoutParams(beside ? new FrameLayout.LayoutParams(panel, ViewGroup.LayoutParams.MATCH_PARENT,
                    onLeft ? Gravity.LEFT : Gravity.RIGHT) : new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            GradientDrawable surface = SettingsUi.roundedSurface(getContext(), 0, false);
            surface.setColor(SettingsUi.background());
            float round = beside ? 0 : SettingsUi.dp(getContext(), SettingsUi.RADIUS_OVERLAY);
            surface.setCornerRadii(new float[] {round, round, round, round, 0, 0, 0, 0});
            setBackground(surface);
        }
        Rect bars = SystemBarInsets.current(window);
        setPadding(beside && !onLeft ? 0 : bars.left, beside ? bars.top : 0, onLeft ? 0 : bars.right, 0);
    }

    /** A tap between two rows stays here instead of reaching what's under the sheet. */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return true;
    }

    /** A list lets go of the focus between a tile and a row, and it would end up on the buttons above. */
    @Override
    protected boolean onRequestFocusInDescendants(int direction, Rect from) {
        return report == null && rows.getView().requestFocus(direction, from)
                || super.onRequestFocusInDescendants(direction, from);
    }

    private static int covered(@Nullable Rect outline, int from, int to) {
        return outline == null ? 0 : Math.max(0, Math.min(to, outline.right) - Math.max(from, outline.left));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        if (beside) {
            super.onMeasure(widthSpec, heightSpec);
            return;
        }
        int most = (int) (MeasureSpec.getSize(heightSpec) * MOST_OF_HEIGHT);
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST));
        // It would jump under the finger if it shrank for an element with fewer settings.
        tallest = Math.min(most, Math.max(tallest, getMeasuredHeight()));
        if (getMeasuredHeight() < tallest) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(tallest, MeasureSpec.EXACTLY));
        }
    }

    /** TikTok laid its screen out again, maybe for another video. */
    void update(ElementFinder found, Map<EditScreens.Section, Rect> placed) {
        this.found = found;
        this.placed = placed;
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
        if (moved) readPicturesSoon(DRAWN_MS);
    }

    /** Where Save takes something off the screen. */
    List<Rect> going(@Nullable Rect outline) {
        List<Rect> places = new ArrayList<>();
        for (Element element : found.views.keySet()) {
            if (element.section == section && isGoing(element)) places.addAll(found.placesOf(element));
        }
        if (places.isEmpty() && outline != null && isGoing(null)) places.add(inside(outline));
        return places;
    }

    /** Around each view of the picked element, but not over the outline of its section. */
    List<Rect> picked(@Nullable Rect outline) {
        List<Rect> places = picked == null || reported != null ? new ArrayList<>() : found.placesOf(picked);
        Rect alone = reported == null ? null : ElementFinder.seenIn(reported.view, found.area);
        if (alone != null) places.add(alone);
        int line = SettingsUi.dp(getContext(), ElementMarks.WIDTH_DP);
        for (Rect at : places) {
            at.inset(-line, -line);
            if (outline != null) at.intersect(inside(outline));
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
        for (SettingsPageRows.Row row : settings) {
            if (session.hides(row.setting()) && (SettingMatch.takesAway(row, section.names)
                    || element != null && element.isHiddenBy(row))) return true;
        }
        return false;
    }

    /** Another screen was over TikTok, such as a full settings page. */
    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) readPicturesSoon(SHOWN_MS);
    }

    private void readPicturesSoon(int delay) {
        removeCallbacks(readPictures);
        postDelayed(readPictures, delay);
    }

    private void readPictures() {
        Map<Element, Rect> places = new EnumMap<>(Element.class);
        for (Element element : tiles.keySet()) {
            List<Rect> at = found.placesOf(element);
            if (at.isEmpty()) continue;
            pictured.put(element, found.views.get(element).get(0));
            places.put(element, at.get(0));
        }
        ElementPictures.read(activity, places, parts -> {
            if (!isAttachedToWindow()) return;
            pictures.putAll(parts);
            for (Map.Entry<Element, Bitmap> part : parts.entrySet()) tiles.get(part.getKey()).show(part.getValue());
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
        for (Map.Entry<Element, ElementTile> tile : tiles.entrySet()) tile.getValue().setGray(isGoing(tile.getKey()));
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
        boolean same = !was.isEmpty() && was.keySet().equals(is.keySet());
        for (Element element : about) {
            if (!same || !is.containsKey(element)) continue;
            same = is.get(element) != null && was.get(element) != null && is.get(element).isLike(was.get(element));
        }
        if (same) later.add(setting);
        rows.refreshNotes();
        readPicturesSoon(0);
    }

    @Override
    public boolean showsLater(Setting<?> setting) {
        return later.contains(setting);
    }

    private String saveLabel() {
        return session.needsRestart() ? L10n.t(getContext(), "Save and restart") : L10n.t(getContext(), "Save");
    }

    private void save() {
        if (busy) return;
        busy = true;
        boolean needsRestart = session.needsRestart();
        rows.save(all -> {
            finish(all);
            if (all && needsRestart) restart();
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
                .setPositiveButton(saveLabel(), (dialog, which) -> EditMode.guard(this::save))
                .setNegativeButton(L10n.t(activity, "Discard"), (dialog, which) -> EditMode.guard(this::discard))
                .setNeutralButton(L10n.t(activity, "Keep editing"), null)
                .show();
        SettingsUi.styleStandardAlertDialog(saveQuestion);
    }

    private void discard() {
        busy = true;
        rows.undo(session, this::finish);
    }

    /** Edit mode is going away under the sheet, and what wasn't saved goes with it. */
    void drop() {
        if (saveQuestion != null) saveQuestion.dismiss();
        if (!busy) rows.undo(session, all -> refreshScreen());
    }

    private void finish(boolean all) {
        busy = false;
        if (!all) {
            SettingsActionBanner.showNotice(activity, L10n.t(activity, "Couldn't save the change. Try again."));
            return;
        }
        refreshScreen();
        onClosed.run();
    }

    /** Gives the list back, for the next sheet. */
    void release() {
        removeCallbacks(readPictures);
        loose.release();
        ListView list = (ListView) rows.getView();
        if (list == null) return;
        list.setVisibility(VISIBLE);
        list.removeHeaderView(head);
        list.removeFooterView(loose);
        removeView(list);
        rows.close();
    }
}
