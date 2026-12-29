package io.github.ege16tan.litwave.lyrics;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

import io.github.ege16tan.litwave.Song;

/**
 * Looks for a file with the same name as the audio file but with the extension ".lrc"
 * in the same folder and parses it.
 */
public final class LyricsLoader {

    private static final long MAX_BYTES = 2L * 1024L * 1024L;

    private LyricsLoader() {
    }

    public static Lyrics loadFor(Song song) {
        if (song == null || song.path == null) return null;
        File audio = new File(song.path);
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
        try {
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
            Lyrics lyrics = LrcParser.parse(decode(bytes));
            return lyrics.isEmpty() ? null : lyrics;
        } catch (Exception e) {
            return null;
        }
    }

    private static String decode(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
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
