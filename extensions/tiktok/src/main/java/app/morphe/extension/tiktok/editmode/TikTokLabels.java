/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.content.res.AssetManager;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tells TikTok's own words from what people wrote. TikTok keeps its words in packed files among its
 * assets, not in Android's string table, so they're looked up in those files.
 */
final class TikTokLabels {
    static final class Label {
        final String text;
        /** What the same label says in English, or null when that can't be told. */
        @Nullable final String english;
        /** The string resources that say it. The same word is often there several times. */
        final List<Integer> ids;

        Label(String text, @Nullable String english, List<Integer> ids) {
            this.text = text;
            this.english = english;
            this.ids = ids;
        }
    }

    interface Reader {
        /** @param labels the texts that are TikTok's own. On the main thread. */
        void read(Map<String, Label> labels);
    }

    /** Where the files are read from: TikTok's assets, or a test's stand-in. */
    interface Source {
        String[] list(Context context, String folder) throws IOException;

        InputStream open(Context context, String file) throws IOException;
    }

    static final Source ASSETS = new Source() {
        @Override
        public String[] list(Context context, String folder) throws IOException {
            return context.getAssets().list(folder);
        }

        @Override
        public InputStream open(Context context, String file) throws IOException {
            return context.getAssets().open(file, AssetManager.ACCESS_STREAMING);
        }
    };

    static volatile Source source = ASSETS;

    private static final String ENGLISH = "nxstring/nxstring_default.xrsc";
    private static final String MAGIC = "NxString";
    private static final int PACKAGE_AT = 8, VERSION_AT = 12, TYPE_AT = 32, COUNT_AT = 36, OFFSETS_AT = 64;
    /** The offset of a string the file doesn't have. */
    private static final int MISSING = 0xffffff;
    /** Each byte of a string is stored XOR this, and so is the zero that ends it. */
    private static final int MASK = 0x0f;

    private final List<byte[]> files = new ArrayList<>();
    /** What was looked up before, with null for what isn't TikTok's. */
    private final Map<String, Label> known = new HashMap<>();
    @Nullable private byte[] english;
    private boolean read;

    /** Looks {@code texts} up in the background. The files stay in memory as long as this does. */
    void find(Context context, Collection<String> texts, Reader reader) {
        boolean accepted = Utils.runOnBackgroundThread(() -> {
            Map<String, Label> labels = lookUp(context, texts);
            Utils.runOnMainThread(() -> reader.read(labels));
        });
        if (!accepted) reader.read(Collections.emptyMap());
    }

    synchronized Map<String, Label> lookUp(Context context, Collection<String> texts) {
        Map<String, Label> labels = new HashMap<>();
        try {
            if (!read) readFiles(context);
            for (String text : texts) {
                if (!known.containsKey(text)) known.put(text, isWord(text) ? lookUp(text) : null);
                if (known.get(text) != null) labels.put(text, known.get(text));
            }
        } catch (RuntimeException | OutOfMemoryError ex) {
            Logger.printException(() -> "Could not look for TikTok's own words", ex);
        }
        return labels;
    }

    @SuppressWarnings("deprecation") // Its replacement needs API 24.
    private void readFiles(Context context) {
        read = true;
        english = readFile(context, ENGLISH);
        String folder = "strings#lang_" + context.getResources().getConfiguration().locale.getLanguage();
        try {
            for (String file : source.list(context, folder)) {
                if (file.startsWith("nxstring_")) readFile(context, folder + "/" + file);
            }
        } catch (IOException none) {
            Logger.printInfo(() -> "TikTok has no words of its own in " + folder + ": " + none);
        }
    }

    @Nullable
    private byte[] readFile(Context context, String name) {
        try (InputStream input = source.open(context, name)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[1 << 16];
            for (int count = input.read(buffer); count != -1; count = input.read(buffer)) bytes.write(buffer, 0, count);
            byte[] file = bytes.toByteArray();
            if (!isReadable(file)) throw new IOException("not the format it was");
            files.add(file);
            return file;
        } catch (IOException ex) {
            Logger.printInfo(() -> "Can't read TikTok's words in " + name + ": " + ex);
            return null;
        }
    }

    private static boolean isReadable(byte[] file) {
        if (file.length < OFFSETS_AT || number(file, VERSION_AT, 4) != 1
                || !MAGIC.equals(new String(file, 0, MAGIC.length(), StandardCharsets.US_ASCII))) return false;
        int count = number(file, COUNT_AT, 4);
        return count >= 0 && count <= (file.length - OFFSETS_AT) / 3;
    }

    /** A number or a lone letter says too little to be taken for TikTok's. */
    private static boolean isWord(String text) {
        if (text.length() < 2) return false;
        for (int i = 0; i < text.length(); i++) if (Character.isLetter(text.charAt(i))) return true;
        return false;
    }

    @Nullable
    private Label lookUp(String text) {
        byte[] wanted = (text + '\0').getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < wanted.length; i++) wanted[i] ^= MASK;
        Set<Integer> found = new TreeSet<>();
        for (byte[] file : files) {
            int count = number(file, COUNT_AT, 4);
            for (int index = 0; index < count; index++) if (says(file, index, wanted)) found.add(index);
        }
        if (found.isEmpty()) return null;
        List<Integer> ids = new ArrayList<>();
        int first = number(files.get(0), PACKAGE_AT, 4) << 24 | number(files.get(0), TYPE_AT, 4) << 16;
        for (int index : found) ids.add(first | index);
        return new Label(text, inEnglish(found), ids);
    }

    private static boolean says(byte[] file, int index, byte[] wanted) {
        int at = textAt(file, index);
        if (at == MISSING || at + wanted.length > file.length) return false;
        for (int i = 0; i < wanted.length; i++) if (file[at + i] != wanted[i]) return false;
        return true;
    }

    /** After a byte that says whether there's markup in it. */
    private static int textAt(byte[] file, int index) {
        int at = number(file, OFFSETS_AT + 3 * index, 3);
        return at == MISSING ? MISSING : at + 1;
    }

    /** What most of the strings at {@code indexes} say. German has one word for "Follow" and "Following". */
    @Nullable
    private String inEnglish(Set<Integer> indexes) {
        if (english == null) return null;
        Map<String, Integer> counts = new HashMap<>();
        String most = null;
        for (int index : indexes) {
            int at = index < number(english, COUNT_AT, 4) ? textAt(english, index) : MISSING;
            if (at == MISSING) continue;
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            for (int i = at; i < english.length && english[i] != MASK; i++) text.write(english[i] ^ MASK);
            String said = new String(text.toByteArray(), StandardCharsets.UTF_8);
            counts.put(said, counts.containsKey(said) ? counts.get(said) + 1 : 1);
            if (most == null || counts.get(said) > counts.get(most)) most = said;
        }
        return most;
    }

    /** Little endian. */
    private static int number(byte[] file, int at, int bytes) {
        int number = 0;
        for (int i = 0; i < bytes; i++) number |= (file[at + i] & 0xff) << 8 * i;
        return number;
    }
}
