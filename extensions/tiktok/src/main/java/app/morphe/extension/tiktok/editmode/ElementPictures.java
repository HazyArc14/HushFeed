/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.interaction.ScreenPicture;

import java.util.ArrayList;
import java.util.List;

/** A copy of a part of the TikTok screen, without edit mode over it. Nothing of it is written to disk. */
final class ElementPictures {
    interface Reader {
        /** @param screen null when it can't be read. On the main thread. */
        void read(@Nullable ElementPictures screen);
    }

    private final Bitmap screen;
    private final Rect part;
    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);

    private ElementPictures(Bitmap screen, Rect part) {
        this.screen = screen;
        this.part = part;
    }

    static void read(Activity activity, Rect part, Reader reader) {
        if (part.isEmpty()) {
            reader.read(null);
            return;
        }
        Rect all = new Rect(part);
        View window = activity.getWindow().getDecorView();
        ScreenPicture.copy(activity.getWindow(), all, copy -> {
            if (copy != null) EditMode.guard(() -> reader.read(new ElementPictures(copy, all)));
            // That takes longer than a frame, and what the picture is for shows without it.
            else EditMode.afterFrame(window, () -> {
                Bitmap drawn = draw(window, all);
                reader.read(drawn == null ? null : new ElementPictures(drawn, all));
            });
        });
    }

    /** What was at {@code at}, or null when some of that isn't in here. */
    @Nullable
    Bitmap of(Rect at) {
        return at.isEmpty() || !part.contains(at) ? null
                : Bitmap.createBitmap(screen, at.left - part.left, at.top - part.top, at.width(), at.height());
    }

    /** The same, made smaller until it fits in {@code width} by {@code height}. */
    @Nullable
    Bitmap of(Rect at, int width, int height) {
        if (at.isEmpty() || !part.contains(at)) return null;
        float scale = Math.min(1, Math.min((float) width / at.width(), (float) height / at.height()));
        Rect small = new Rect(0, 0, Math.max(1, Math.round(at.width() * scale)), Math.max(1, Math.round(at.height() * scale)));
        Bitmap picture = Bitmap.createBitmap(small.width(), small.height(), Bitmap.Config.ARGB_8888);
        draw(new Canvas(picture), at, small);
        return picture;
    }

    /** Draws what was at {@code from} over {@code to}. */
    void draw(Canvas canvas, Rect from, Rect to) {
        Rect in = new Rect(from);
        in.offset(-part.left, -part.top);
        canvas.drawBitmap(screen, in, to, smooth);
    }

    /** For Android 7 and older, which can't copy a window. */
    @Nullable
    private static Bitmap draw(View window, Rect part) {
        try {
            Bitmap picture = Bitmap.createBitmap(part.width(), part.height(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(picture);
            canvas.translate(-part.left, -part.top);
            window.draw(canvas);
            return picture;
        } catch (RuntimeException | OutOfMemoryError refused) {
            Logger.printInfo(() -> "The screen couldn't be drawn: " + refused);
            return null;
        }
    }

    /**
     * How some views are drawn and where they are, to tell whether a change showed. A copy of the
     * window wouldn't do, since the video behind them is never the same twice.
     */
    static final class Look {
        /** Covers the pixel a turning disc wobbles by. */
        private static final float SLOP = 2;
        private final List<Bitmap> drawings = new ArrayList<>();
        private final List<float[]> places = new ArrayList<>();

        /** Null when one of them can't be drawn, as with a picture that lives in the GPU's memory. */
        @Nullable
        static Look of(List<View> views) {
            Look look = new Look();
            try {
                for (View view : views) {
                    Bitmap drawing = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
                    view.draw(new Canvas(drawing));
                    look.drawings.add(drawing);
                    look.places.add(placeOf(view));
                }
                return look;
            } catch (RuntimeException | OutOfMemoryError refused) {
                return null;
            }
        }

        private static float[] placeOf(View view) {
            float alpha = 1, scale = 1;
            for (Object at = view; at instanceof View; at = ((View) at).getParent()) {
                alpha *= ((View) at).getAlpha();
                scale *= ((View) at).getScaleX();
            }
            Rect seen = new Rect();
            view.getGlobalVisibleRect(seen);
            return new float[] {seen.exactCenterX(), seen.exactCenterY(),
                    view.isShown() ? 100 * alpha : 0, 100 * scale};
        }

        boolean isLike(Look other) {
            if (drawings.size() != other.drawings.size()) return false;
            for (int i = 0; i < drawings.size(); i++) {
                if (!drawings.get(i).sameAs(other.drawings.get(i))) return false;
                for (int j = 0; j < places.get(i).length; j++) {
                    if (Math.abs(places.get(i)[j] - other.places.get(i)[j]) > SLOP) return false;
                }
            }
            return true;
        }
    }
}
