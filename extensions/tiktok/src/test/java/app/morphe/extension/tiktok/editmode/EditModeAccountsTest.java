/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static app.morphe.extension.tiktok.editmode.SectionSheetTest.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.preference.Preference;
import android.view.View;
import android.widget.TextView;

import app.morphe.extension.shared.settings.AccountProfiles;
import app.morphe.extension.shared.settings.Setting;
import app.morphe.extension.shared.settings.preference.AbstractPreferenceFragment;
import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.SignedInUser;
import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.AccountSettingsPreference;
import app.morphe.extension.tiktok.settings.preference.RestartPendingPreference;

import com.ss.android.ugc.aweme.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** Edit mode while TikTok accounts have Hushfeed settings of their own. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 35}, qualifiers = "w360dp-h780dp-mdpi")
@SuppressWarnings("deprecation")
public class EditModeAccountsTest {
    private static final String ALPHA = "111", BRAVO = "222";

    @Rule public final SettingsContextRule settingsContext = new SettingsContextRule();
    private Context context;
    private FakeTikTok tikTok;
    private int size;

    @Before public void setUp() throws Exception {
        EditModeTestScreen.withEveryPatch();
        context = RuntimeEnvironment.getApplication();
        ReflectionHelpers.callStaticMethod(AccountProfiles.class, "resetForTests");
        tikTok = new FakeTikTok(EditModeTestScreen.show(MainActivity.class).get());
        size = Settings.FEED_AUTHOR_TEXT_SIZE.savedValue();
        signIn(ALPHA);
    }

    @After public void tearDown() throws Exception {
        tikTok.close();
        EditModeTestScreen.reset();
        settle();
        EditRecovery.forget();
        RestartPendingPreference.setRestarterForTests(null);
        SignedInUser.idForTests = null;
        SignedInUser.handleForTests = null;
        Settings.FEED_AUTHOR_TEXT_SIZE.resetToDefault();
        AbstractPreferenceFragment.restartPending.clear();
        for (String name : new String[] {AccountProfiles.INDEX_NAME, AccountProfiles.GLOBAL_COPY_NAME,
                AccountProfiles.COPY_PREFIX + ALPHA, AccountProfiles.COPY_PREFIX + BRAVO, "aweme_user"}) {
            file(name).edit().clear().commit();
        }
        ReflectionHelpers.callStaticMethod(AccountProfiles.class, "resetForTests");
    }

    private SharedPreferences file(String name) {
        return context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private void signIn(String uid) {
        SignedInUser.idForTests = uid;
        SignedInUser.handleForTests = ALPHA.equals(uid) ? "alpha" : "bravo";
        assertTrue(file("aweme_user").edit().putString("current_foreground_uid", uid).commit());
    }

    /** What a new process does before its first screen. */
    private void startAs(String uid) {
        signIn(uid);
        ReflectionHelpers.callStaticMethod(AccountProfiles.class, "resetForTests");
        AccountProfiles.atProcessStart(context);
        ReflectionHelpers.callInstanceMethod(Settings.FEED_AUTHOR_TEXT_SIZE, "load");
        ReflectionHelpers.setStaticField(EditMode.class, "followed", new WeakReference<>(null));
        Activity screen = EditModeTestScreen.show(MainActivity.class).get();
        EditMode.onMainActivityCreate(screen);
        EditMode.resumed(screen);
        EditModeTestScreen.idle(50);
    }

    private void assertStartsWith(String uid, int expected) {
        startAs(uid);
        assertEquals(expected, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        assertFalse(Setting.preferences.preferences.contains(EditRecovery.KEY));
    }

    /** On the full settings page that a sheet leads to, and back. */
    private void giveOwnSettings(boolean own) {
        Preference row = ReflectionHelpers.callConstructor(AccountSettingsPreference.class,
                ClassParameter.from(Context.class, tikTok.activity));
        assertTrue(row.getOnPreferenceChangeListener().onPreferenceChange(row, own));
        sheet().onWindowVisibilityChanged(View.VISIBLE);
        EditModeTestScreen.idle(50);
    }

    private void open(Section section) {
        if (!EditMode.isOpen()) {
            View screen = tikTok.activity.getWindow().getDecorView();
            tikTok.feed(screen.getWidth(), screen.getHeight());
            EditModeTestScreen.idle(50);
            assertTrue(EditModeTestScreen.open(tikTok.activity));
            EditModeTestScreen.idle(300);
        }
        outline(section).performClick();
        EditModeTestScreen.idle(300);
    }

    @Test public void whatTikTokDiedWithWaitsForItsOwnAccount() {
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 2);
        assertTrue(AccountProfiles.turnOn(context, ALPHA, "alpha"));
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 4);
        new EditSession().hold(Settings.FEED_AUTHOR_TEXT_SIZE, size + 20, false);
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 20);

        assertStartsWith(BRAVO, size + 2);
        assertEquals("nothing of this account's was undone", 0, ShadowToast.shownToastCount());
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 6);
        assertStartsWith(ALPHA, size + 4);
        assertTrue(ShadowToast.shownToastCount() > 0);
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 8);
        assertStartsWith(BRAVO, size + 6);
        assertStartsWith(ALPHA, size + 8);
    }

    @Test public void anAccountsOwnSettingsDontStartWithWhatsOnlyTriedOut() throws Exception {
        open(Section.VIDEO_INFO);
        size(size + 20);
        giveOwnSettings(true);
        for (String name : new String[] {AccountProfiles.GLOBAL_COPY_NAME, AccountProfiles.COPY_PREFIX + ALPHA}) {
            assertFalse(name, file(name).getAll().isEmpty());
            assertFalse(name, file(name).contains(EditRecovery.KEY));
            assertFalse("the default isn't stored", file(name).contains(Settings.FEED_AUTHOR_TEXT_SIZE.key));
        }
        assertEquals("the edit goes on", size + 20, (int) Settings.FEED_AUTHOR_TEXT_SIZE.savedValue());
        button("Close").performClick();
        answer(AlertDialog.BUTTON_NEGATIVE, "Discard");
        assertStartsWith(BRAVO, size);
        assertStartsWith(ALPHA, size);
    }

    @Test public void whatsSavedAfterwardsIsThatAccountsAndStays() throws Exception {
        Settings.FEED_AUTHOR_TEXT_SIZE.save(size + 2);
        open(Section.VIDEO_INFO);
        size(size + 20);
        giveOwnSettings(true);
        button("Save").performClick();
        settle();
        assertNull(sheet());
        assertStartsWith(BRAVO, size + 2);
        assertStartsWith(ALPHA, size + 20);
        assertStartsWith(ALPHA, size + 20);
    }

    @Test public void aCopyFromAnotherTimeIsLeftAlone() {
        SharedPreferences shared = file(AccountProfiles.GLOBAL_COPY_NAME);
        String theirs = "{\"" + Settings.FEED_AUTHOR_TEXT_SIZE.key + "\":" + (size + 2) + "}";
        assertTrue(shared.edit().putString(EditRecovery.KEY, theirs).putString(Settings.FEED_AUTHOR_TEXT_SIZE.key, "9").commit());
        new EditSession().hold(Settings.FEED_AUTHOR_TEXT_SIZE, size + 20, false);
        EditMode.onAccountSettingsCopied(context, BRAVO);
        assertEquals(theirs, shared.getString(EditRecovery.KEY, null));
        assertEquals("9", shared.getString(Settings.FEED_AUTHOR_TEXT_SIZE.key, null));
    }

    private TextView restart() {
        View row = sheet().findViewWithTag(RestartPendingPreference.ROW_TAG);
        return row != null && row.getVisibility() == View.VISIBLE ? (TextView) row : null;
    }

    @Test public void theSheetSaysThatItsSettingsArentTheSignedInAccounts() throws Exception {
        open(Section.VIDEO_INFO);
        assertNull("nobody has any of their own", restart());
        giveOwnSettings(true);
        assertNull(restart());
        giveOwnSettings(false);
        assertEquals("Restart to use the shared settings", restart().getText().toString());
        assertTrue(restart().isShown());
        assertTrue("the settings keep half", rows().getView().getHeight() * 2 >= sheet().getHeight());
        giveOwnSettings(true);
        assertNull(restart());

        assertTrue(AccountProfiles.turnOn(context, BRAVO, "bravo"));
        signIn(BRAVO);
        button("Close").performClick();
        settle();
        open(Section.VIDEO_INFO);
        assertEquals("Restart to use @bravo's settings", restart().getText().toString());

        signIn(ALPHA);
        button("Close").performClick();
        settle();
        open(Section.VIDEO_INFO);
        assertNull(restart());
    }

    @Test public void thatStaysWhenTheSheetIsPulledDown() {
        assertTrue(AccountProfiles.turnOn(context, ALPHA, "alpha"));
        signIn(BRAVO);
        open(Section.VIDEO_INFO);
        Rect title = at(sheet().title());
        EditModeTestScreen.Fingers fingers = new EditModeTestScreen.Fingers();
        fingers.down(100, title.centerY());
        for (int step = 20; step <= 700; step += 20) fingers.move(100, title.centerY() + step);
        float sunk = sheet().getTop() + sheet().getTranslationY();
        fingers.up(100, title.centerY() + 700);
        EditModeTestScreen.idle(300);
        assertEquals("it doesn't jump at the end", sheet().getTop(), sunk, 0);
        all(sheet(), SheetHandle.class).get(0).performClick();
        EditModeTestScreen.idle(300);
        for (boolean down : new boolean[] {true, false}) {
            all(sheet(), SheetHandle.class).get(0).performClick();
            EditModeTestScreen.idle(300);
            assertEquals(!down, rows().getView().isShown());
            Rect strip = at(sheet()), restart = at(restart());
            assertTrue(strip + " " + restart, restart().isShown() && restart.height() >= 48 && strip.contains(restart));
            assertTrue("under Save and Close", at(button("Close")).bottom <= restart.top);
            if (down) assertTrue(strip + "", strip.height() < 56 + 48 + 40);
        }
    }

    @Test public void restartingForTheOtherAccountAsksAboutChangesFirst() throws Exception {
        List<Integer> restarts = new ArrayList<>();
        RestartPendingPreference.setRestarterForTests(started -> restarts.add(Settings.FEED_AUTHOR_TEXT_SIZE.savedValue()));
        assertTrue(AccountProfiles.turnOn(context, ALPHA, "alpha"));
        signIn(BRAVO);
        open(Section.VIDEO_INFO);
        size(size + 20);
        restart().performClick();
        answer(AlertDialog.BUTTON_NEUTRAL, "Keep editing");
        assertNotNull(sheet());
        button("Close").performClick();
        answer(AlertDialog.BUTTON_POSITIVE, "Save");
        assertTrue("closing it doesn't", restarts.isEmpty());

        open(Section.VIDEO_INFO);
        size(size + 10);
        restart().performClick();
        answer(AlertDialog.BUTTON_NEGATIVE, "Discard");
        assertEquals(List.of(size + 20), restarts);

        open(Section.VIDEO_INFO);
        size(size + 10);
        restart().performClick();
        answer(AlertDialog.BUTTON_POSITIVE, "Save and restart");
        assertEquals(List.of(size + 20, size + 10), restarts);

        open(Section.VIDEO_INFO);
        restart().performClick();
        assertNull(question());
        settle();
        assertEquals(List.of(size + 20, size + 10, size + 10), restarts);
    }
}
