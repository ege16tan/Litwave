package io.github.ege16tan.litwave.lyrics;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import io.github.ege16tan.litwave.Song;
import io.github.ege16tan.litwave.TagReader;

/**
 * Loads lyrics for a song without using the network:
 * 1) a sidecar file with the same name as the audio file and the extension ".lrc" in the same folder,
 * 2) embedded lyrics from the audio file's tags (ID3 USLT/SYLT, Vorbis LYRICS/UNSYNCEDLYRICS/SYNCEDLYRICS,
 *    MP4 (c)lyr).
 * LRC text with time tags is parsed into timed lines; plain text becomes untimed lines (timeMs = -1).
 */
public final class LyricsLoader {

    private static final long MAX_BYTES = 2L * 1024L * 1024L;

    private LyricsLoader() {
    }

    public static Lyrics loadFor(Song song) {
        if (song == null || song.path == null) return null;
        Lyrics fromSidecar = loadSidecar(song.path);
        if (fromSidecar != null && !fromSidecar.isEmpty()) return fromSidecar;
        try {
            String embedded = TagReader.readLyrics(new File(song.path));
            Lyrics parsed = parseText(embedded);
            if (parsed != null && !parsed.isEmpty()) return parsed;
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Lyrics loadSidecar(String path) {
        try {
            File audio = new File(path);
            File dir = audio.getParentFile();
            if (dir == null) return null;
            String name = audio.getName();
            int dot = name.lastIndexOf('.');
            String base = dot > 0 ? name.substring(0, dot) : name;
            String wanted = base + ".lrc";

            File lrc = new File(dir, wanted);
            if (!lrc.isFile()) {
                File[] files = dir.listFiles();
                lrc = null;
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile() && f.getName().equalsIgnoreCase(wanted)) {
                            lrc = f;
                            break;
                        }
                    }
                }
            }
            if (lrc == null || !lrc.isFile()) return null;
            long len = lrc.length();
            if (len <= 0 || len > MAX_BYTES) return null;
            byte[] bytes = new byte[(int) len];
            int off = 0;
            try (FileInputStream in = new FileInputStream(lrc)) {
                while (off < bytes.length) {
                    int n = in.read(bytes, off, bytes.length - off);
                    if (n < 0) break;
                    off += n;
                }
            }
            if (off < bytes.length) bytes = Arrays.copyOf(bytes, off);
            return parseText(decode(bytes));
        } catch (Exception e) {
            return null;
        }
    }

    /** Timed LRC first; if it has no time tags, plain text lines (timeMs = -1). */
    private static Lyrics parseText(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        Lyrics timed = LrcParser.parse(text);
        if (!timed.isEmpty()) return timed;
        Lyrics plain = LrcParser.parsePlain(text);
        return plain.isEmpty() ? null : plain;
    }

    private static String decode(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (Exception e) {
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }
}
