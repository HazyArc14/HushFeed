/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.blockauthor.Reflect;
import app.morphe.extension.tiktok.wellbeing.SessionPlaybackHold;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps TikTok quiet under edit mode, and gives back on the way out only what edit mode took. The
 * feed and every opened video go through {@link SessionPlaybackHold}. Other players, such as search
 * previews, are paused one by one, and a LIVE is muted, since a pause would skip part of it.
 */
public final class EditModePlayback {
    /** TikTok can start something by itself, such as the next preview. */
    private static final long CHECK_MS = 500L;
    private static final String ENGINE = "com.ss.android.ugc.aweme.player.sdk.impl.SimplifyAsyncPlayer";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Every player TikTok made and still keeps. */
    private static final List<WeakReference<Object>> PLAYERS = new ArrayList<>();

    /** Stands in for TikTok's LIVE players in tests. */
    interface Lives {
        Map<?, ?> all();
        void mute(Object live, boolean mute);
    }

    static volatile Lives livesForTests;

    private final Set<Object> pausedBefore = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Object> paused = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Object> muted = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Runnable check = () -> EditMode.guard(this::check);
    private boolean on;

    /** Called with each player as TikTok makes it, on whichever thread that is. */
    public static void made(Object player) {
        try {
            if (player == null) return;
            synchronized (PLAYERS) {
                for (Iterator<WeakReference<Object>> each = PLAYERS.iterator(); each.hasNext(); ) {
                    Object known = each.next().get();
                    if (known == player) return;
                    if (known == null) each.remove();
                }
                PLAYERS.add(new WeakReference<>(player));
            }
        } catch (Throwable ex) {
            Logger.printException(() -> "Could not keep track of a player for edit mode", ex);
        }
    }

    /** Edit mode's screen is in sight, for the first time or again. */
    void start() {
        if (!on) {
            on = true;
            for (Object player : players()) if (is(stateOf(player), "isPaused")) pausedBefore.add(player);
            SessionPlaybackHold.pauseForEditMode();
        }
        check();
    }

    /** Edit mode's screen went out of sight, behind the settings or with all of TikTok. */
    void stop() {
        MAIN.removeCallbacks(check);
        if (on) SessionPlaybackHold.leaveForEditMode();
    }

    /** Edit mode closed. Without {@code resume} what it paused stays so. */
    void end(boolean resume) {
        if (!on) return;
        on = false;
        MAIN.removeCallbacks(check);
        boolean free = SessionPlaybackHold.releaseForEditMode(resume);
        paused.removeAll(pausedBefore);
        for (Object player : paused) {
            Object state = stateOf(player);
            // Still playing means its pause is only on the way, and this goes in behind it.
            if (resume && free && (is(state, "isPaused") || is(state, "isPlaying"))) Reflect.invoke(player, "resume");
        }
        EditMode.whenUncovered(this::unmute);
    }

    private void check() {
        for (Object player : players()) {
            if (!is(stateOf(player), "isPlaying") || isTheHolds(player)) continue;
            Reflect.invoke(player, "pause");
            paused.add(player);
        }
        for (Object live : nativeLives().values()) {
            if (!is(live, "isPlaying") || !Boolean.FALSE.equals(Reflect.invoke(live, "isMute"))) continue;
            muteNative(live, true);
            muted.add(live);
        }
        MAIN.removeCallbacks(check);
        MAIN.postDelayed(check, CHECK_MS);
    }

    private void unmute() {
        for (Object live : muted) if (is(live, "isMute")) muteNative(live, false);
        muted.clear();
    }

    private static List<Object> players() {
        List<Object> players = new ArrayList<>();
        synchronized (PLAYERS) {
            for (WeakReference<Object> each : PLAYERS) {
                Object player = each.get();
                if (player != null) players.add(player);
            }
        }
        return players;
    }

    /** What knows whether {@code player} plays: its play state, or the engine it holds. */
    @Nullable
    private static Object stateOf(Object player) {
        Object state = Reflect.invoke(player, "getPlayState");
        if (state != null) return state;
        for (Field field : player.getClass().getDeclaredFields()) {
            if (field.getType().getName().equals(ENGINE)) return Reflect.readField(player, field.getName());
        }
        return null;
    }

    /** The feed's player manager has its player from the same factory. */
    private static boolean isTheHolds(Object player) {
        Object manager = Reflect.invoke(SessionPlaybackHold.currentController(), "getPlayerManager");
        if (manager == null) return false;
        for (Field field : manager.getClass().getDeclaredFields()) {
            if (!field.getType().isPrimitive() && Reflect.readField(manager, field.getName()) == player) return true;
        }
        return false;
    }

    private static boolean is(@Nullable Object target, String question) {
        return Boolean.TRUE.equals(Reflect.invoke(target, question));
    }

    // The patch rewrites these two to read TikTok's own pool of LIVE players, which holds rooms and
    // the previews in the feed alike, and to call their mute.
    static Map<?, ?> nativeLives() {
        Lives lives = livesForTests;
        return lives == null ? Collections.emptyMap() : lives.all();
    }

    static void muteNative(Object live, boolean mute) {
        Lives lives = livesForTests;
        if (lives != null) lives.mute(live, mute);
    }

    static void resetForTests() {
        livesForTests = null;
        synchronized (PLAYERS) {
            PLAYERS.clear();
        }
    }
}
