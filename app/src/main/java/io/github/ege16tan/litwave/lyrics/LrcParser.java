package io.github.ege16tan.litwave.lyrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal LRC parser. Supports [mm:ss], [mm:ss.xx], [mm:ss.xxx], several time tags
 * on one line and the tags [ti:], [ar:], [al:], [offset:].
 * {@link #parsePlain(String)} turns plain text lyrics (without time tags) into untimed lines.
 */
public final class LrcParser {

    private static final Pattern TIME_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern META_TAG = Pattern.compile("^\\[([a-zA-Z#]+):(.*)\\]$");

    private LrcParser() {
    }

    public static Lyrics parse(String text) {
        Lyrics lyrics = new Lyrics();
        if (text == null) return lyrics;
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String[] rawLines = text.split("\\r\\n|\\n|\\r");

        int offset = 0;
        for (String raw : rawLines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m = META_TAG.matcher(line);
            if (!m.matches()) continue;
            String key = m.group(1).toLowerCase(Locale.ROOT);
            String value = m.group(2).trim();
            switch (key) {
                case "ti":
                    lyrics.title = value;
                    break;
                case "ar":
                    lyrics.artist = value;
                    break;
                case "al":
                    lyrics.album = value;
                    break;
                case "offset":
                    offset = parseIntSafe(value);
                    break;
                default:
                    break;
            }
        }
        lyrics.offsetMs = offset;

        for (String raw : rawLines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher tm = TIME_TAG.matcher(line);
            List<Integer> times = new ArrayList<>();
            int end = 0;
            while (tm.find()) {
                for (int i = end; i < tm.start(); i++) {
                    if (!Character.isWhitespace(line.charAt(i))) {
                        end = -1;
                        break;
                    }
                }
                if (end < 0) break;
                times.add(toMs(tm));
                end = tm.end();
            }
            if (times.isEmpty()) continue;
            String content = line.substring(end).trim();
            for (int t : times) {
                long adjusted = (long) t + offset;
                if (adjusted < 0) adjusted = 0;
                lyrics.lines.add(new LyricLine(adjusted, content));
            }
        }
        Collections.sort(lyrics.lines, (a, b) -> Long.compare(a.timeMs, b.timeMs));
        return lyrics;
    }

    /**
     * Parses plain text lyrics without time tags. Each non-empty line becomes an untimed
     * {@link LyricLine} with timeMs = -1. LRC meta tags such as [ti:..] are skipped.
     */
    public static Lyrics parsePlain(String text) {
        Lyrics lyrics = new Lyrics();
        if (text == null) return lyrics;
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String[] rawLines = text.split("\\r\\n|\\n|\\r");
        for (String raw : rawLines) {
            String line = raw.replace("\uFEFF", "").trim();
            if (line.isEmpty()) continue;
            if (TIME_TAG.matcher(line).lookingAt()) continue;
            if (META_TAG.matcher(line).matches()) continue;
            lyrics.lines.add(new LyricLine(-1, line));
        }
        return lyrics;
    }

    private static int toMs(Matcher m) {
        int min = Integer.parseInt(m.group(1));
        int sec = Integer.parseInt(m.group(2));
        String frac = m.group(3);
        int ms = 0;
        if (frac != null) {
            if (frac.length() == 1) ms = Integer.parseInt(frac) * 100;
            else if (frac.length() == 2) ms = Integer.parseInt(frac) * 10;
            else ms = Integer.parseInt(frac);
        }
        return (min * 60 + sec) * 1000 + ms;
    }

    private static int parseIntSafe(String value) {
        if (value == null) return 0;
        String s = value.trim();
        try {
            if (s.startsWith("+")) s = s.substring(1);
            int v = Integer.parseInt(s);
            return Math.max(-60000, Math.min(60000, v));
        } catch (Exception e) {
            return 0;
        }
    }
}
