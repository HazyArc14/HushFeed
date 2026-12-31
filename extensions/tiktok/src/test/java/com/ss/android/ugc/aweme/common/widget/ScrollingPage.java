/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package com.ss.android.ugc.aweme.common.widget;

import android.content.Context;
import android.widget.FrameLayout;

/** Stands in for TikTok's own scrolling layouts and its lists, whose rows are their children. */
public class ScrollingPage extends FrameLayout {
    public ScrollingPage(Context context) {
        super(context);
    }

    @Override public boolean canScrollVertically(int direction) {
        return true;
    }
}
