/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Edit mode reads the screen, so nothing in it may open a browser, share or use the network. */
public class EditModeSendsNothingTest {
    private static final Pattern WAYS_OUT = Pattern.compile("java\\.net|javax\\.net|okhttp|cronet|HttpURL|WebView|"
            + "DownloadManager|ACTION_VIEW|ACTION_SEND|Uri\\.parse|https?://");

    @Test public void noSourceOfEditModeHasAWayOut() throws IOException {
        File java = new File("src/main/java").isDirectory() ? new File("src/main/java") : new File("extensions/tiktok/src/main/java");
        File editMode = new File(java, "app/morphe/extension/tiktok/editmode");
        File rows = new File(java, "app/morphe/extension/tiktok/settings/preference");
        List<File> sources = new ArrayList<>(Arrays.asList(editMode.listFiles()));
        Collections.addAll(sources, new File(rows, "EditModeRows.java"), new File(rows, "SettingsPageRows.java"));
        assertTrue(sources.toString(), sources.size() > 10);

        List<String> found = new ArrayList<>();
        for (File source : sources) {
            String text = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
            // The notice at the top links to the project.
            for (String line : text.substring(text.indexOf("\npackage ")).split("\n")) {
                if (WAYS_OUT.matcher(line).find()) found.add(source.getName() + ": " + line.trim());
            }
        }
        assertEquals(Collections.emptyList(), found);
    }
}
