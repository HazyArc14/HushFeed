/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.wellbeing;

import android.os.Handler;
import android.os.Looper;

/** TikTok's feed player as {@link SessionPlaybackHold} knows it, for the edit mode tests of every package. */
public final class FakeFeedPlayer {
    private final Controller controller = new Controller();

    /** Playing {@code video}. */
    public FakeFeedPlayer(String video) {
        this(video, null);
    }

    /** Playing {@code video} with the {@code player} that TikTok's factory made for its manager. */
    public FakeFeedPlayer(String video, Object player) {
        SessionPlaybackHold.nativeForTests = new SessionPlaybackHold.NativeControls() {
            @Override public Object currentAweme(Object from) {
                return ((Controller) from).video;
            }

            @Override public void pause(Object manager) {
                ((Manager) manager).pause();
            }

            @Override public void resume(Object manager) {
                ((Manager) manager).resume();
            }
        };
        controller.manager.player = player;
        show(video);
        controller.manager.playing = true;
        report();
    }

    public static void remove() {
        SessionPlaybackHold.releaseForSwitch(false);
        SessionPlaybackHold.releaseForEditMode(false);
        SessionPlaybackHold.nativeForTests = null;
    }

    /** TikTok plays it by itself, as on the way back to its screen. False when that's turned down. */
    public boolean play() {
        if (SessionPlaybackHold.refusePlay(controller, controller.video)
                || SessionPlaybackHold.refuseResume(controller.manager)) return false;
        controller.manager.play();
        SessionPlaybackHold.onFirstFrame(controller);
        return true;
    }

    /** The person's own pause, and TikTok's as its screen goes away. */
    public void pause() {
        controller.manager.stop();
    }

    /** The pager moved on, and the new video hasn't said anything yet. */
    public void show(String video) {
        controller.video = new Video(video);
    }

    public void report() {
        SessionPlaybackHold.onPlayerProgress(controller, controller.video.getAid());
    }

    public boolean isPlaying() {
        return controller.manager.playing;
    }

    /** How often Hushfeed played it on. */
    public int resumes() {
        return controller.manager.resumes;
    }

    public static final class Video {
        private final String id;

        Video(String id) {
            this.id = id;
        }

        public String getAid() {
            return id;
        }
    }

    public static final class Controller {
        private final Manager manager = new Manager();
        private Video video;

        public Manager getPlayerManager() {
            return manager;
        }
    }

    public static final class Manager {
        Object player;
        private boolean playing, paused;
        private int resumes;

        public boolean isPlaying() {
            return playing;
        }

        public boolean isPaused() {
            return paused;
        }

        /** TikTok's engine gets to it a moment later, on its own queue. */
        private void pause() {
            new Handler(Looper.getMainLooper()).post(this::stop);
        }

        private void resume() {
            resumes++;
            play();
        }

        private void play() {
            playing = true;
            paused = false;
        }

        private void stop() {
            playing = false;
            paused = true;
        }
    }
}
