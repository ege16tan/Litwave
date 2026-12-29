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

    /** Index of the last line whose time is <= positionMs, or -1. */
    public int indexAt(long positionMs) {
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
