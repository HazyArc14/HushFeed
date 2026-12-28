package app.morphe.extension.tiktok.settings.preference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Rect;
import android.os.Looper;
import android.preference.PreferenceActivity;
import android.preference.PreferenceScreen;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.settings.Settings;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@SuppressWarnings("deprecation")
public class NotchedSliderTest {
    public static final class Page extends PreferenceActivity { }

    private static final String[] LABELS = {"Smaller (0.75x)", "Small (0.85x)", "Normal", "Larger (1.25x)"};
    private static final String[] VALUES = {"0.75", "0.85", "1", "1.25"};

    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private ChoicePreference row;

    @Before public void setUp() {
        Settings.BOTTOM_VIDEO_ACTIONS_SIZE.resetToDefault();
    }

    @After public void tearDown() {
        Settings.BOTTOM_VIDEO_ACTIONS_SIZE.resetToDefault();
    }

    private AlertDialog open() {
        Page page = Robolectric.buildActivity(Page.class).setup().visible().get();
        PreferenceScreen screen = page.getPreferenceManager().createPreferenceScreen(page);
        page.setPreferenceScreen(screen);
        row = new ChoicePreference(page, "Video buttons size", Settings.BOTTOM_VIDEO_ACTIONS_SIZE, LABELS, VALUES)
                .withNotches();
        screen.addPreference(row);
        row.openChoices();
        idle();
        return (AlertDialog) row.getDialog();
    }

    private static void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static NotchedSlider slider(View root) {
        if (root instanceof NotchedSlider slider) return slider;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                NotchedSlider found = slider(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean says(View root, String text) {
        if (root instanceof TextView view && view.isShown() && text.contentEquals(view.getText())) return true;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) if (says(group.getChildAt(i), text)) return true;
        }
        return false;
    }

    @Test public void itStartsOnNormalAndNamesTheStopItsOn() {
        AlertDialog dialog = open();
        View root = dialog.getWindow().getDecorView();
        NotchedSlider slider = slider(root);
        assertEquals(2, slider.getProgress());
        assertEquals(3, slider.getMax());
        assertNull("the list is still there too", dialog.getListView());
        assertTrue(says(root, "Normal"));
        slider.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue(says(root, "Larger (1.25x)"));
        assertEquals("Larger (1.25x)", String.valueOf(slider.getStateDescription()));
    }

    @Test public void onlySaveKeepsTheStop() {
        AlertDialog dialog = open();
        slider(dialog.getWindow().getDecorView()).onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        idle();
        assertFalse(dialog.isShowing());
        assertEquals("1", row.getValue());

        row.openChoices();
        idle();
        dialog = (AlertDialog) row.getDialog();
        slider(dialog.getWindow().getDecorView()).onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("0.85", row.getValue());
        assertTrue(String.valueOf(row.getSummary()), String.valueOf(row.getSummary()).startsWith("Small (0.85x)"));
    }

    @Test public void aValueWithNoStopOpensOnTheDefault() {
        Settings.BOTTOM_VIDEO_ACTIONS_SIZE.save("huge");
        assertEquals(2, slider(open().getWindow().getDecorView()).getProgress());
    }

    @Test public void theKnobRestsOnEveryNotch() {
        Activity activity = Robolectric.setupActivity(Activity.class);
        NotchedSlider slider = new NotchedSlider(activity, 5, 2);
        slider.measure(View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(96, View.MeasureSpec.EXACTLY));
        slider.layout(0, 0, 700, 96);
        for (int stop = 0; stop < 5; stop++) {
            slider.setProgress(stop);
            Rect knob = slider.getThumb().getBounds();
            assertEquals("stop " + stop, slider.stopX(stop),
                    knob.exactCenterX() + slider.getPaddingLeft() - slider.getThumbOffset(), 1.5f);
        }
    }
}
