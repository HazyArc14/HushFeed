/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.interaction.ScreenPicture;

import java.util.ArrayList;
import java.util.List;

/** What the elements look like on the TikTok screen under edit mode. Nothing of it is written to disk. */
final class ElementPictures {
    private ElementPictures() {
    }

    /** Hands {@code part} of the screen to {@code reader} without edit mode over it, or null. */
    static void read(Activity activity, Rect part, ScreenPicture.Reader reader) {
        ScreenPicture.copy(activity.getWindow(), part, copy ->
                reader.read(copy != null ? copy : draw(activity.getWindow().getDecorView(), part)));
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
