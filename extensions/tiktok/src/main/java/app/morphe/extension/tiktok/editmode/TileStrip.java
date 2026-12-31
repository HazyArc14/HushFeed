/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import app.morphe.extension.tiktok.settings.preference.SettingsUi;

/** Tiles in a row that scrolls when it's wider than the sheet. */
final class TileStrip extends HorizontalScrollView {
    private static final int GAP_DP = 8, SIDE_DP = 16;

    private final LinearLayout tiles;

    TileStrip(Context context) {
        super(context);
        int side = SettingsUi.dp(context, SIDE_DP), gap = SettingsUi.dp(context, GAP_DP);
        tiles = new LinearLayout(context);
        tiles.setPaddingRelative(side, 0, side - gap, gap);
        setHorizontalScrollBarEnabled(false);
        addView(tiles);
    }

    void add(ElementTile tile) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                SettingsUi.dp(getContext(), ElementTile.WIDTH_DP), LayoutParams.MATCH_PARENT);
        params.setMarginEnd(SettingsUi.dp(getContext(), GAP_DP));
        tiles.addView(tile, params);
    }

    void clear() {
        tiles.removeAllViews();
    }
}
