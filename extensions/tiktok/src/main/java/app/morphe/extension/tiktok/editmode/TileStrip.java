/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** Tiles in a row that scrolls when it's wider than the sheet. */
final class TileStrip extends HorizontalScrollView {
    private static final int GAP_DP = 8, SIDE_DP = 16;

    private final LinearLayout tiles;
    /** The tile a keyboard was on last. */
    @Nullable private View last;

    TileStrip(Context context) {
        super(context);
        int side = SettingsUi.dp(context, SIDE_DP), gap = SettingsUi.dp(context, GAP_DP);
        tiles = new LinearLayout(context);
        tiles.setPaddingRelative(side, 0, side - gap, gap);
        setHorizontalScrollBarEnabled(false);
        addView(tiles);
    }

    void add(ElementTile tile) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(tile.width(), LayoutParams.MATCH_PARENT);
        params.setMarginEnd(SettingsUi.dp(getContext(), GAP_DP));
        tiles.addView(tile, params);
    }

    void remove(ElementTile tile) {
        tiles.removeView(tile);
        if (last == tile) last = null;
    }

    @Override
    public void requestChildFocus(View child, View focused) {
        super.requestChildFocus(child, focused);
        last = focused;
    }

    /** The list it's in takes the focus while it lays its rows out, then has the row take it back. */
    @Override
    protected boolean onRequestFocusInDescendants(int direction, Rect from) {
        return last != null && last.requestFocus(direction, from) || super.onRequestFocusInDescendants(direction, from);
    }

    /** The list it's in selects it as a row, which says nothing about the tile that's picked. */
    @Override
    public void dispatchSetSelected(boolean selected) {
    }
}
