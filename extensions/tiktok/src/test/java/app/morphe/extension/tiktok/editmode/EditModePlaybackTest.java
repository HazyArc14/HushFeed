/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

import app.morphe.extension.shared.settings.preference.AbstractPreferenceFragment;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.privacy.AppLock;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.RestartPendingPreference;
import app.morphe.extension.tiktok.wellbeing.FakeFeedPlayer;
import app.morphe.extension.tiktok.wellbeing.SessionPlaybackHold;

import com.ss.android.ugc.aweme.detail.ui.DetailActivity;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.aweme.player.sdk.impl.SimplifyAsyncPlayer;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What plays on TikTok's screen is quiet while edit mode is over it, and only that plays on after. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
public class EditModePlaybackTest {
    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private ActivityController<MainActivity> controller;
    private Activity screen;
    private final Map<String, Live> lives = new LinkedHashMap<>();

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        controller = EditModeTestScreen.show(MainActivity.class);
        screen = controller.get();
        EditModePlayback.livesForTests = new EditModePlayback.Lives() {
            @Override public Map<?, ?> all() {
                return lives;
            }

            @Override public void mute(Object live, boolean mute) {
                ((Live) live).muted = mute;
            }
        };
    }

    @After public void tearDown() {
        ReflectionHelpers.setStaticField(AppLock.class, "locked", false);
        EditModeTestScreen.reset();
        FakeFeedPlayer.remove();
        RestartPendingPreference.setRestarterForTests(null);
        Settings.HIDE_FEED_SAVE_BUTTON.resetToDefault();
        AbstractPreferenceFragment.restartPending.clear();
    }

    private void open() {
        assertTrue(EditModeTestScreen.open(screen));
        assertTrue(EditMode.isOpen());
        EditModeTestScreen.idle(50);
    }

    @Test public void theVideoStopsUnderEditModeAndPlaysOnAfterEveryWayOut() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        List<Runnable> waysOut = new ArrayList<>(List.of(EditModeTestScreen::done,
                () -> EditModeWindow.shown().getDialog().onBackPressed(),
                () -> EditModeTestScreen.press(KeyEvent.KEYCODE_ESCAPE)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            waysOut.add(() -> EditModeWindow.shown().onPictureInPictureModeChanged(true, new Configuration()));
        }
        for (Runnable leave : waysOut) {
            open();
            assertFalse("it plays on behind edit mode", video.isPlaying());
            leave.run();
            EditModeTestScreen.idle(0);
            assertFalse(EditMode.isOpen());
            assertTrue("it stayed stopped", video.isPlaying());
        }
        assertEquals(waysOut.size(), video.resumes());
        assertTrue("nothing holds it anymore", video.play());
    }

    @Test public void aVideoThatWasPausedStaysPausedEvenIfTikTokStartsIt() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        video.pause();
        open();
        EditModeTestScreen.done();
        assertFalse(video.isPlaying());

        open();
        video.play();
        EditModeTestScreen.idle(0);
        assertFalse("TikTok's own play ran behind edit mode", video.isPlaying());
        EditModeTestScreen.done();
        assertFalse(video.isPlaying());
        assertEquals(0, video.resumes());
    }

    @Test public void aVideoTheCommentsKeepStoppedIsTheirsToPlayOn() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        SessionPlaybackHold.pauseForSwitch();
        open();
        EditModeTestScreen.done();
        assertFalse("the comments are still open", video.isPlaying());
        SessionPlaybackHold.releaseForSwitch(true);
        assertTrue(video.isPlaying());

        open();
        SessionPlaybackHold.pauseForSwitch();
        EditModeTestScreen.done();
        assertFalse("the comments opened meanwhile", video.isPlaying());
        SessionPlaybackHold.releaseForSwitch(true);
        assertTrue(video.isPlaying());

        SessionPlaybackHold.pauseForSwitch();
        open();
        SessionPlaybackHold.releaseForSwitch(true);
        assertFalse("edit mode is still open", video.isPlaying());
        EditModeTestScreen.done();
        assertTrue("both are gone", video.isPlaying());
    }

    @Test public void aLockThatLiftsLeavesItStoppedUnderEditMode() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        open();
        SessionPlaybackHold.pauseForLock();
        SessionPlaybackHold.releaseForLock(true);
        assertFalse("edit mode is still open", video.isPlaying());
        EditModeTestScreen.done();
        assertTrue(video.isPlaying());
    }

    @Test public void savingKeepsItStoppedAndARestartDoesntPlayIt() throws Exception {
        FakeTikTok tikTok = new FakeTikTok(screen);
        View window = screen.getWindow().getDecorView();
        tikTok.feed(window.getWidth(), window.getHeight());
        EditModeTestScreen.idle(50);
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        open();
        EditModeTestScreen.idle(300);
        SectionSheetTest.outline(Section.VIDEO_ACTIONS).performClick();
        EditModeTestScreen.idle(300);
        SectionSheetTest.pick("Favorites");
        SectionSheetTest.tap(Settings.HIDE_FEED_SAVE_BUTTON);
        List<Boolean> playedAtTheRestart = new ArrayList<>();
        RestartPendingPreference.setRestarterForTests(context -> playedAtTheRestart.add(video.isPlaying()));
        SectionSheetTest.button("Save and restart").performClick();
        SectionSheetTest.settle();
        assertEquals(List.of(false), playedAtTheRestart);
        assertTrue(EditMode.isOpen());
        assertFalse("edit mode is still open", video.isPlaying());
        EditModeTestScreen.done();
        assertTrue(video.isPlaying());
        tikTok.close();
    }

    @Test public void anotherVideoUnderneathIsStoppedToo() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        open();
        video.show("second");
        EditModeTestScreen.done();
        assertFalse("the first one is gone, and nothing stopped the second", video.isPlaying());
        assertEquals(0, video.resumes());

        video.play();
        EditModeTestScreen.idle(0);
        open();
        video.show("third");
        assertTrue(video.play());
        EditModeTestScreen.idle(0);
        assertFalse("the third played behind edit mode", video.isPlaying());
        EditModeTestScreen.done();
        assertTrue("edit mode stopped it", video.isPlaying());
    }

    @Test public void aScreenOnTopAndTheWayBackKeepItStoppedWithItsPicture() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        open();
        controller.pause();
        video.pause();
        controller.stop();
        EditModeTestScreen.idle(5_000);
        controller.restart().start().resume();
        assertTrue("without one frame there's no picture to edit", video.play());
        EditModeTestScreen.idle(0);
        assertTrue(EditMode.isOpen());
        assertFalse(video.isPlaying());
        assertFalse("only that once", video.play());
        EditModeTestScreen.done();
        assertTrue(video.isPlaying());
    }

    @Test public void itPlaysOnWhenEditModeCantOpenAndStaysStoppedUnderAnotherScreen() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        View unreadable = new View(screen) {
            @Override public boolean getGlobalVisibleRect(Rect rect, Point offset) {
                throw new IllegalStateException("unreadable");
            }
        };
        screen.addContentView(unreadable, new ViewGroup.LayoutParams(200, 200));
        EditModeTestScreen.idle(50);
        EditModeTestScreen.open(screen);
        EditModeTestScreen.idle(1_000);
        assertFalse(EditMode.isOpen());
        assertTrue(video.isPlaying());
        ((ViewGroup) unreadable.getParent()).removeView(unreadable);

        open();
        EditMode.resumed(EditModeTestScreen.show(DetailActivity.class).get());
        EditModeTestScreen.idle(0);
        assertFalse(EditMode.isOpen());
        assertFalse(video.isPlaying());
        assertTrue("its own screen's way back plays it", video.play());
    }

    @Test public void aRebuiltScreenPlaysNothingAndHoldsNothing() {
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        open();
        controller.recreate();
        EditModeTestScreen.idle(1_000);
        assertFalse(EditMode.isOpen());
        assertEquals(0, video.resumes());
        assertTrue(video.play());
        EditModeTestScreen.idle(1_000);
        assertTrue(video.isPlaying());
    }

    /** A player from TikTok's factory, which answers for itself through its play state. */
    public static final class Preview {
        boolean playing = true, paused;
        int resumes;

        public Object getPlayState() {
            return new State(this);
        }

        public void pause() {
            playing = false;
            paused = true;
        }

        public void resume() {
            playing = true;
            paused = false;
            resumes++;
        }
    }

    public static final class State {
        private final Preview of;

        State(Preview of) {
            this.of = of;
        }

        public boolean isPlaying() {
            return of.playing;
        }

        public boolean isPaused() {
            return of.paused;
        }
    }

    /** TikTok's other player, which only its engine answers for. */
    public static final class PlayerView {
        @SuppressWarnings("FieldMayBeFinal") private SimplifyAsyncPlayer engine = new SimplifyAsyncPlayer();

        PlayerView() {
            resume();
        }

        public void pause() {
            engine.playing = false;
            engine.paused = true;
        }

        public void resume() {
            engine.playing = true;
            engine.paused = false;
        }
    }

    @Test public void everyOtherPlayerStopsAndOnlyThosePlayOn() {
        Preview search = new Preview(), stopped = new Preview(), over = new Preview();
        PlayerView place = new PlayerView();
        stopped.pause();
        for (Object player : new Object[] {search, stopped, over, place}) EditModePlayback.made(player);
        EditModePlayback.made(null);
        FakeFeedPlayer video = new FakeFeedPlayer("first");
        open();
        assertFalse(search.playing || over.playing || place.engine.playing || video.isPlaying());

        Preview next = new Preview();
        EditModePlayback.made(next);
        stopped.resume();
        over.playing = over.paused = false;
        EditModeTestScreen.idle(600);
        assertFalse("TikTok moved on to the next preview", next.playing);
        assertFalse(stopped.playing);

        EditModeTestScreen.done();
        assertTrue(search.playing && place.engine.playing && next.playing && video.isPlaying());
        assertFalse("it was paused before", stopped.playing);
        assertFalse("it had ended", over.playing);
        search.resumes = 0;
        EditModeTestScreen.idle(2_000);
        assertTrue("nothing looks at them anymore", search.playing && search.resumes == 0);
    }

    @Test public void theFeedsOwnPlayerIsLeftToItsManager() {
        Preview player = new Preview();
        EditModePlayback.made(player);
        FakeFeedPlayer video = new FakeFeedPlayer("first", player);
        open();
        assertFalse(video.isPlaying());
        assertTrue("paused past its manager, which then doesn't know", player.playing);
    }

    @Test public void previewsStayStoppedWhileTheCommentsOrAnotherScreenHoldTheVideo() {
        Preview preview = new Preview();
        EditModePlayback.made(preview);
        SessionPlaybackHold.pauseForSwitch();
        open();
        EditModeTestScreen.done();
        assertFalse(preview.playing);
        SessionPlaybackHold.releaseForSwitch(true);

        preview.resume();
        open();
        EditMode.resumed(EditModeTestScreen.show(DetailActivity.class).get());
        assertFalse(preview.playing);
    }

    /** A LIVE's player, in a room or as a preview in the feed. */
    public static final class Live {
        boolean playing = true, muted;

        public boolean isPlaying() {
            return playing;
        }

        public boolean isMute() {
            return muted;
        }
    }

    @Test public void aLiveIsSilentAndOnlyThatOneGetsItsSoundBack() {
        Live room = new Live(), silent = new Live(), idle = new Live();
        silent.muted = true;
        idle.playing = false;
        lives.putAll(Map.of("room", room, "silent", silent, "idle", idle));
        open();
        assertTrue(room.muted && room.playing);
        assertFalse(idle.muted);
        Live next = new Live();
        lives.put("next", next);
        EditModeTestScreen.idle(600);
        assertTrue("TikTok started a preview", next.muted);

        EditModeTestScreen.done();
        assertFalse(room.muted || next.muted || idle.muted);
        assertTrue("the person's own mute", silent.muted);
    }

    @Test public void aLiveStaysSilentUntilTheLockIsGone() {
        Live room = new Live();
        lives.put("room", room);
        open();
        ReflectionHelpers.setStaticField(AppLock.class, "locked", true);
        EditMode.close();
        EditModeTestScreen.idle(0);
        assertTrue("sound behind the lock", room.muted);
        ReflectionHelpers.setStaticField(AppLock.class, "locked", false);
        EditMode.uncovered();
        assertFalse(room.muted);
    }
}
