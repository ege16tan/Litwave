package io.github.ege16tan.litwave.lyrics;

public final class LyricLine {
    /** Time in milliseconds; -1 means the line is untimed (plain text lyrics). */
    public final long timeMs;
    public final String text;

    public LyricLine(long timeMs, String text) {
        this.timeMs = timeMs;
        this.text = text == null ? "" : text;
    }
}
