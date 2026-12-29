package io.github.ege16tan.litwave.lyrics;

import java.util.ArrayList;
import java.util.List;

public final class Lyrics {
    public final List<LyricLine> lines = new ArrayList<>();
    public String title = "";
    public String artist = "";
    public String album = "";
    public int offsetMs = 0;

    public boolean isEmpty() {
        return lines.isEmpty();
    }

    /** True when at least one line has a time stamp (timeMs >= 0). Plain text lyrics have none. */
    public boolean hasTiming() {
        for (LyricLine line : lines) {
            if (line.timeMs >= 0) return true;
        }
        return false;
    }

    /** Index of the last line whose time is <= positionMs, or -1 (also -1 for untimed lyrics). */
    public int indexAt(long positionMs) {
        if (lines.isEmpty() || !hasTiming()) return -1;
        int lo = 0;
        int hi = lines.size() - 1;
        int result = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMs <= positionMs) {
                result = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return result;
    }
}
