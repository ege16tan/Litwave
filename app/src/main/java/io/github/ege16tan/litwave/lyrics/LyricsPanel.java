package io.github.ege16tan.litwave.lyrics;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.ege16tan.litwave.PlayerController;
import io.github.ege16tan.litwave.R;
import io.github.ege16tan.litwave.Song;

/**
 * One entry point for the lyrics feature. PlayerActivity only calls attach(),
 * onSongChanged(), onTick(), isOpen() and close() — everything else lives in this package.
 */
public final class LyricsPanel {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final int COLOR_ACTIVE = 0xFFF0D5B8;
    private static final int COLOR_INACTIVE = 0xFFBFAFA8;

    private final Activity activity;
    private final PlayerController controller;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final View panel;
    private final ScrollView scroll;
    private final LinearLayout linesContainer;
    private final View empty;
    private final TextView songTitle;
    private final List<TextView> lineViews = new ArrayList<>();

    private Lyrics lyrics;
    private Song currentSong;
    private int loadToken = 0;
    private int activeIndex = -2;
    private boolean open = false;
    private boolean destroyed = false;

    private LyricsPanel(Activity activity, PlayerController controller) {
        this.activity = activity;
        this.controller = controller;
        panel = activity.findViewById(R.id.lyrics_panel);
        scroll = activity.findViewById(R.id.lyrics_scroll);
        linesContainer = activity.findViewById(R.id.lyrics_lines);
        empty = activity.findViewById(R.id.lyrics_empty);
        songTitle = activity.findViewById(R.id.lyrics_song_title);

        View btn = activity.findViewById(R.id.btn_lyrics);
        if (btn != null) btn.setOnClickListener(v -> openPanel());
        View chip = activity.findViewById(R.id.btn_lyrics_chip);
        if (chip != null) chip.setOnClickListener(v -> openPanel());
        View close = activity.findViewById(R.id.btn_lyrics_close);
        if (close != null) close.setOnClickListener(v -> close());

        int pad = Math.max(activity.getResources().getDisplayMetrics().heightPixels / 3, dp(120));
        linesContainer.setPadding(0, pad, 0, pad);
        panel.setVisibility(View.GONE);
    }

    public static LyricsPanel attach(Activity activity, PlayerController controller) {
        return new LyricsPanel(activity, controller);
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
        panel.setVisibility(View.GONE);
    }

    public void destroy() {
        destroyed = true;
        loadToken++;
    }

    public void onSongChanged(Song song) {
        currentSong = song;
        lyrics = null;
        activeIndex = -2;
        songTitle.setText(song == null ? "" : song.title);
        renderLines();
        if (song == null) return;
        final int token = ++loadToken;
        final Song requested = song;
        EXECUTOR.execute(() -> {
            final Lyrics loaded = LyricsLoader.loadFor(requested);
            main.post(() -> {
                if (destroyed || token != loadToken) return;
                if (currentSong != requested) return;
                lyrics = loaded;
                activeIndex = -2;
                renderLines();
                if (open) updateActive(controller.getPositionMs());
            });
        });
    }

    public void onTick(int positionMs) {
        if (!open) return;
        updateActive(positionMs);
    }

    private void openPanel() {
        open = true;
        panel.setVisibility(View.VISIBLE);
        if (currentSong != null) songTitle.setText(currentSong.title);
        activeIndex = -2;
        updateActive(controller.getPositionMs());
    }

    private void renderLines() {
        linesContainer.removeAllViews();
        lineViews.clear();
        if (lyrics == null || lyrics.isEmpty()) {
            empty.setVisibility(View.VISIBLE);
            scroll.setVisibility(View.GONE);
            return;
        }
        empty.setVisibility(View.GONE);
        scroll.setVisibility(View.VISIBLE);
        for (LyricLine line : lyrics.lines) {
            TextView tv = new TextView(activity);
            tv.setText(line.text.isEmpty() ? "\u266A" : line.text);
            tv.setTextSize(18f);
            tv.setTextColor(COLOR_INACTIVE);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tv.setPadding(0, dp(10), 0, dp(10));
            tv.setGravity(Gravity.CENTER_HORIZONTAL);
            tv.setLineSpacing(0f, 1.15f);
            final long time = line.timeMs;
            tv.setOnClickListener(v -> controller.seekTo((int) Math.min(Integer.MAX_VALUE, time)));
            linesContainer.addView(tv);
            lineViews.add(tv);
        }
    }

    private void updateActive(int positionMs) {
        if (lyrics == null || lyrics.isEmpty() || lineViews.isEmpty()) return;
        int idx = lyrics.indexAt(positionMs);
        if (idx == activeIndex) return;
        activeIndex = idx;
        for (int i = 0; i < lineViews.size(); i++) {
            TextView tv = lineViews.get(i);
            boolean active = i == idx;
            tv.setTextColor(active ? COLOR_ACTIVE : COLOR_INACTIVE);
            tv.setTypeface(Typeface.create("sans-serif", active ? Typeface.BOLD : Typeface.NORMAL));
            tv.setAlpha(active ? 1f : (i < idx ? 0.5f : 0.85f));
        }
        if (idx >= 0 && idx < lineViews.size()) {
            final View target = lineViews.get(idx);
            scroll.post(() -> {
                int targetY = target.getTop() + target.getHeight() / 2 - scroll.getHeight() / 3;
                if (targetY < 0) targetY = 0;
                scroll.smoothScrollTo(0, targetY);
            });
        } else {
            scroll.post(() -> scroll.smoothScrollTo(0, 0));
        }
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
