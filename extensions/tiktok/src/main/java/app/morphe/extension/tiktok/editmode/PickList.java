/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.SystemBarInsets;
import app.morphe.extension.tiktok.settings.preference.SettingsUi;

import java.util.ArrayList;
import java.util.List;

/**
 * What a tap on the screen may have been about, or all there is on it. One of them is picked and
 * marked where it is, so a second tap opens it.
 */
final class PickList extends LinearLayout {
    interface OnPick {
        void run(Pick pick);
    }

    private static final float MOST_OF_HEIGHT = 0.45f;
    private static final int WIDE_DP = 600, PANEL_DP = 400;
    private static final int PICTURE_WIDTH_DP = 56, PICTURE_HEIGHT_DP = 40;

    final List<Pick> picks;
    private final OnPick onPick, onOpen;
    private final TitleRow top;
    private final List<View> rows = new ArrayList<>();
    private final List<ImageView> pictures = new ArrayList<>(), marks = new ArrayList<>();
    @Nullable private ElementPictures screen;
    private Pick picked;
    private boolean beside, atStart;

    PickList(Context context, String title, List<Pick> picks, OnPick onPick, OnPick onOpen, Runnable onClose) {
        super(context);
        this.picks = picks;
        this.onPick = onPick;
        this.onOpen = onOpen;
        setOrientation(VERTICAL);
        top = TitleRow.inSheet(context, title,
                TitleRow.action(context, L10n.t(context, "Open"), true, () -> onOpen.run(picked)),
                TitleRow.action(context, L10n.t(context, "Close"), false, onClose));
        addView(top);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(VERTICAL);
        for (Pick pick : picks) column.addView(build(pick));
        ScrollView scroll = new ScrollView(context);
        scroll.addView(column);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        pick(picks.get(0));
    }

    private View build(Pick pick) {
        Context context = getContext();
        int side = SettingsUi.dp(context, 16), gap = SettingsUi.dp(context, 8);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(SettingsUi.dp(context, 56));
        row.setPaddingRelative(side, gap / 2, side, gap / 2);
        ImageView picture = ElementTile.picture(context);
        picture.setVisibility(VISIBLE);
        row.addView(picture, new LayoutParams(SettingsUi.dp(context, PICTURE_WIDTH_DP), SettingsUi.dp(context, PICTURE_HEIGHT_DP)));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(VERTICAL);
        String name = pick.title(context), about = pick.about(context);
        for (TextView line : new TextView[] {
                SettingsUi.text(context, name, SettingsUi.TEXT_BODY, SettingsUi.textPrimary(), Typeface.NORMAL),
                SettingsUi.text(context, about, SettingsUi.TEXT_LABEL, SettingsUi.textSecondary(), Typeface.NORMAL)}) {
            line.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
            words.addView(line);
        }
        LayoutParams middle = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        middle.setMarginStart(side);
        middle.setMarginEnd(gap);
        row.addView(words, middle);
        ImageView mark = new ImageView(context);
        mark.setImageDrawable(SettingsUi.checkMark(context));
        row.addView(mark);
        row.setBackground(SettingsUi.listRow(context, SettingsUi.background()));
        row.setForeground(ElementTile.focusRing(context, SettingsUi.RADIUS_CONTROL));
        row.setFocusable(true);
        row.setContentDescription(L10n.f(context, "%1$s. %2$s", name, about));
        // A screen reader asks for a second tap itself.
        row.setOnClickListener(tapped -> EditMode.guard(() -> {
            if (pick == picked || isExploring(context)) onOpen.run(pick);
            else pick(pick);
        }));
        row.setOnFocusChangeListener((view, has) -> EditMode.guard(() -> {
            if (has && pick != picked) pick(pick);
        }));
        SettingsUi.markAsButton(row);
        rows.add(row);
        pictures.add(picture);
        marks.add(mark);
        return row;
    }

    static boolean isExploring(Context context) {
        AccessibilityManager reader = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return reader != null && reader.isTouchExplorationEnabled();
    }

    private void pick(Pick pick) {
        picked = pick;
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).setSelected(picks.get(i) == pick);
            marks.get(i).setVisibility(picks.get(i) == pick ? VISIBLE : INVISIBLE);
        }
        onPick.run(pick);
    }

    Pick picked() {
        return picked;
    }

    View title() {
        return top.title;
    }

    View row(Pick pick) {
        return rows.get(picks.indexOf(pick));
    }

    void show(ElementPictures screen) {
        this.screen = screen;
        int width = SettingsUi.dp(getContext(), PICTURE_WIDTH_DP), height = SettingsUi.dp(getContext(), PICTURE_HEIGHT_DP);
        for (int i = 0; i < picks.size(); i++) {
            List<Rect> places = picks.get(i).places();
            if (!places.isEmpty()) pictures.get(i).setImageBitmap(screen.of(places.get(0), width, height));
        }
    }

    @Nullable
    Bitmap pictureOf(Pick pick) {
        List<Rect> places = pick.places();
        return screen == null || places.isEmpty() ? null : screen.of(places.get(0));
    }

    /**
     * In the half of {@code window} that doesn't have {@code x} and {@code y} in it.
     *
     * @return whether it was in the other one until now
     */
    boolean fit(View window, int x, int y) {
        Context context = getContext();
        boolean wasShown = isLaidOut(), wasAtStart = atStart;
        beside = window.getWidth() >= SettingsUi.dp(context, WIDE_DP);
        atStart = beside ? x > window.getWidth() / 2 : y > window.getHeight() / 2;
        setLayoutParams(beside ? new FrameLayout.LayoutParams(Math.min(SettingsUi.dp(context, PANEL_DP), window.getWidth() / 2),
                ViewGroup.LayoutParams.MATCH_PARENT, atStart ? Gravity.LEFT : Gravity.RIGHT)
                : new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                atStart ? Gravity.TOP : Gravity.BOTTOM));
        GradientDrawable surface = SettingsUi.roundedSurface(context, 0, false);
        surface.setColor(SettingsUi.background());
        float round = beside ? 0 : SettingsUi.dp(context, SettingsUi.RADIUS_OVERLAY), above = atStart ? 0 : round, below = atStart ? round : 0;
        surface.setCornerRadii(new float[] {above, above, above, above, below, below, below, below});
        setBackground(surface);
        Rect bars = SystemBarInsets.current(window);
        setPadding(beside && !atStart ? 0 : bars.left, beside || atStart ? bars.top : 0,
                beside && atStart ? 0 : bars.right, beside || !atStart ? bars.bottom : (int) round);
        return wasShown && atStart != wasAtStart;
    }

    /** A tap between two rows stays here instead of picking what's under the list. */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return true;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int most = (int) (MeasureSpec.getSize(heightSpec) * MOST_OF_HEIGHT);
        super.onMeasure(widthSpec, beside ? heightSpec : MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST));
    }
}
