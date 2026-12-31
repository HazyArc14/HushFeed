package com.ss.android.ugc.aweme.player.sdk.impl;

/** The engine inside TikTok's player view, as far as edit mode asks it. */
public class SimplifyAsyncPlayer {
    public boolean playing;
    public boolean paused;

    public boolean isPlaying() {
        return playing;
    }

    public boolean isPaused() {
        return paused;
    }
}
