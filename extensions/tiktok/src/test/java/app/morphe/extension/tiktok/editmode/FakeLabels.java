/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The files among TikTok's assets that hold its own words, packed as 48.4.2 packs them. */
final class FakeLabels implements TikTokLabels.Source {
    static final String ENGLISH = "nxstring/nxstring_default.xrsc", GERMAN = "strings#lang_de/nxstring_de-DE.xrsc";

    final Map<String, byte[]> files = new LinkedHashMap<>();
    final List<String> opened = new ArrayList<>();

    /** @param words in the order of their ids, with null for one the file doesn't have */
    static byte[] pack(String... words) {
        ByteArrayOutputStream texts = new ByteArrayOutputStream();
        ByteBuffer file = ByteBuffer.allocate(64 + 3 * words.length).order(ByteOrder.LITTLE_ENDIAN);
        file.put("NxString".getBytes(StandardCharsets.US_ASCII)).putInt(0x7f).putInt(1);
        file.putInt(32, 0x11).putInt(36, words.length).putInt(40, 0x10);
        file.position(64);
        for (String word : words) {
            int at = word == null ? 0xffffff : 64 + 3 * words.length + texts.size();
            file.put((byte) at).put((byte) (at >> 8)).put((byte) (at >> 16));
            if (word == null) continue;
            texts.write(1);
            for (byte each : word.getBytes(StandardCharsets.UTF_8)) texts.write(each ^ 0x0f);
            texts.write(0x0f);
        }
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        packed.write(file.array(), 0, file.capacity());
        packed.write(texts.toByteArray(), 0, texts.size());
        return packed.toByteArray();
    }

    @Override public String[] list(Context context, String folder) {
        List<String> names = new ArrayList<>();
        for (String file : files.keySet()) {
            if (file.startsWith(folder + "/")) names.add(file.substring(folder.length() + 1));
        }
        return names.toArray(new String[0]);
    }

    @Override public InputStream open(Context context, String file) throws IOException {
        opened.add(file);
        if (!files.containsKey(file)) throw new FileNotFoundException(file);
        return new ByteArrayInputStream(files.get(file));
    }
}
