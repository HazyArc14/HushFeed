/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package com.ss.android.ugc.aweme.feed;

import android.view.View;

/** Stands in for the listeners TikTok puts on its views, whose classes aren't Hushfeed's. */
public class TagTap implements View.OnClickListener, View.OnLongClickListener {
    public int taps;

    @Override public void onClick(View view) {
        taps++;
    }

    @Override public boolean onLongClick(View view) {
        taps++;
        return true;
    }

    @Override public String toString() {
        return "what only the listener knows";
    }
}
