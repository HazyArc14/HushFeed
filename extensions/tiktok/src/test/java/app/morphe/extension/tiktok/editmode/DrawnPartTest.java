/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Checked against the pixels each view draws. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DrawnPartTest {
    private static final Rect AT = new Rect(30, 200, 330, 300);
    private Activity activity;
    private FrameLayout window;

    @Before public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        window = new FrameLayout(activity);
        ((ViewGroup) activity.getWindow().getDecorView()).addView(window);
    }

    private Rect partOf(View view) {
        window.removeAllViews();
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(AT.width(), AT.height(), Gravity.TOP | Gravity.LEFT);
        at.leftMargin = AT.left;
        at.topMargin = AT.top;
        window.addView(view, at);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        return DrawnPart.of(view, AT);
    }

    /** What has a color in a drawing of the whole window. */
    private Rect pixels() {
        Bitmap drawing = Bitmap.createBitmap(window.getWidth(), window.getHeight(), Bitmap.Config.ARGB_8888);
        window.draw(new Canvas(drawing));
        Rect pixels = new Rect();
        for (int y = 0; y < drawing.getHeight(); y++) for (int x = 0; x < drawing.getWidth(); x++) {
            if (drawing.getPixel(x, y) != 0) pixels.union(x, y, x + 1, y + 1);
        }
        return pixels;
    }

    private void assertHugs(String what, View view, int slack) {
        Rect part = partOf(view), pixels = pixels();
        // The tail of a letter can reach over the end of its line.
        part.inset(-1, 0);
        String places = what + ": " + part + " around " + pixels;
        assertTrue(places, !pixels.isEmpty() && part.contains(pixels));
        assertTrue(places, pixels.left - part.left <= slack && part.right - pixels.right <= slack);
    }

    private TextView text(String words, int gravity) {
        TextView text = new TextView(activity);
        text.setText(words);
        text.setTextColor(Color.BLACK);
        text.setGravity(gravity);
        text.setPadding(8, 4, 12, 6);
        return text;
    }

    @Test public void aTextIsWhereItsWordsAre() {
        assertHugs("start", text("Short", Gravity.START), 3);
        assertHugs("middle", text("Short", Gravity.CENTER), 3);
        assertHugs("end", text("Short", Gravity.END | Gravity.BOTTOM), 3);
        assertHugs("from the right", text("نص قصير", Gravity.START), 3);
        assertHugs("two lines", text("One\nand another", Gravity.CENTER_HORIZONTAL), 3);
        TextView scrolled = text("Short", Gravity.START);
        scrolled.scrollTo(-40, 0);
        assertHugs("scrolled", scrolled, 3);
    }

    @Test public void aPictureIsWhereItsViewFitsIt() {
        for (ImageView.ScaleType type : new ImageView.ScaleType[] {ImageView.ScaleType.FIT_CENTER, ImageView.ScaleType.CENTER,
                ImageView.ScaleType.CENTER_INSIDE, ImageView.ScaleType.FIT_END}) {
            ImageView picture = new ImageView(activity);
            Bitmap red = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
            red.eraseColor(Color.RED);
            picture.setImageDrawable(new BitmapDrawable(activity.getResources(), red));
            picture.setScaleType(type);
            picture.setPadding(5, 10, 15, 20);
            assertHugs(type.name(), picture, 1);
        }
    }

    @Test public void allOfItCountsWhereMoreThanThatShows() {
        TextView filled = text("Short", Gravity.START);
        filled.setBackgroundColor(Color.GRAY);
        assertEquals("a background", AT, partOf(filled));
        TextView icon = text("Short", Gravity.START);
        icon.setCompoundDrawables(null, null, new ColorDrawable(Color.RED), null);
        assertEquals("an icon beside the words", AT, partOf(icon));
        TextView turned = text("Short", Gravity.START);
        turned.setRotation(90);
        assertEquals("turned", AT, partOf(turned));
        assertEquals("nothing to draw", AT, partOf(new ImageView(activity)));
        assertEquals("no words", AT, partOf(text("", Gravity.START)));
    }

    @Test public void itEndsWhereTheViewIsOutOfSight() {
        partOf(text("Quite a few more words", Gravity.START));
        Rect half = new Rect(AT.left, AT.top, AT.left + 40, AT.bottom);
        assertEquals(half.right, DrawnPart.of(window.getChildAt(0), half).right);
    }
}
