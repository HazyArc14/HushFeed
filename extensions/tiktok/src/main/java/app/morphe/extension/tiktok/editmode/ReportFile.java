/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.app.Activity;
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.DocumentOperation;
import app.morphe.extension.tiktok.settings.preference.SettingsActionBanner;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Asks the phone's file picker where a report goes, and writes it there. The text is in its
 * arguments, so it's still written when edit mode closed or TikTok started over under the picker.
 */
@SuppressWarnings("deprecation")
public final class ReportFile extends Fragment {
    private static final String TAG = "hushfeed_element_report";
    private static final String NAME = "name", TEXT = "text", ASKED = "asked";
    private static final int REQUEST = 0x4552;

    private boolean asked;

    static void save(Activity activity, String name, String text) {
        FragmentManager fragments = activity.getFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return;
        ReportFile file = new ReportFile();
        Bundle arguments = new Bundle();
        arguments.putString(NAME, name);
        arguments.putString(TEXT, text);
        file.setArguments(arguments);
        fragments.beginTransaction().add(file, TAG).commitAllowingStateLoss();
        fragments.executePendingTransactions();
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        asked = state != null && state.getBoolean(ASKED);
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(ASKED, asked);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (asked) return;
        asked = true;
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE, getArguments().getString(NAME)), REQUEST);
        } catch (RuntimeException unavailable) {
            leave();
            Logger.printInfo(() -> "No file picker for a report: " + unavailable);
            SettingsActionBanner.showNotice(getActivity(),
                    L10n.t(getActivity(), "Couldn't open the file picker to export. Try again."));
        }
    }

    @Override
    public void onActivityResult(int request, int result, Intent data) {
        if (request != REQUEST) return;
        leave();
        Uri uri = result == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (uri != null) write(getActivity().getApplicationContext(), uri, getArguments().getString(TEXT));
    }

    private void leave() {
        getFragmentManager().beginTransaction().remove(this).commitAllowingStateLoss();
    }

    private static void write(Context context, Uri uri, String text) {
        DocumentOperation[] writing = new DocumentOperation[1];
        writing[0] = DocumentOperation.start(DocumentOperation.Kind.ELEMENT_REPORT, file -> write(context, uri, text, file), () -> {
            if (writing[0] != null && writing[0].offersStop()) stillWaiting(context);
        });
        if (writing[0] != null) return;
        // The picker made another file while the last one is still on its way.
        DocumentOperation.removeUnsaved(context.getContentResolver(), uri, false);
        stillWaiting(context);
    }

    private static void stillWaiting(Context context) {
        SettingsActionBanner.showNotice(context, L10n.t(context,
                "The file app still has the last file. Try again once it lets go, or restart TikTok."));
    }

    private static void write(Context context, Uri uri, String text, DocumentOperation file) {
        ContentResolver resolver = context.getContentResolver();
        boolean opened = false;
        String message;
        try {
            file.publish();
            try (OutputStream output = file.openForWrite(resolver, uri, "wt")) {
                opened = true;
                output.write(text.getBytes(StandardCharsets.UTF_8));
            }
            file.finish();
            message = L10n.t(context, "Report saved");
        } catch (IOException | RuntimeException | OutOfMemoryError ex) {
            DocumentOperation.logFailure(file, () -> "Could not save a report", ex);
            message = L10n.t(context, "The report couldn't be saved. Try again.");
            if (!DocumentOperation.removeUnsaved(resolver, uri, opened)) {
                message += " " + L10n.t(context,
                        "The partial file couldn't be removed. Delete it from the folder you chose.");
            }
        }
        SettingsActionBanner.showNotice(context, message);
    }
}
