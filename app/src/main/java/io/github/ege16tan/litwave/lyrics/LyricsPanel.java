package io.github.ege16tan.litwave.lyrics;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.ege16tan.litwave.PlayerController;
import io.github.ege16tan.litwave.R;
import io.github.ege16tan.litwave.Song;

/**
 * One entry point for the lyrics feature. PlayerActivity only calls attach(),
 * onSongChanged(), onTick(), isOpen(), close() and destroy() — everything else lives in this package.
 *
 * Local lyrics (LRC sidecar or embedded tags) come from {@link LyricsLoader}. When none are
 * found and the panel is open, LRCLIB is asked online. Plain (untimed) lyrics are shown as
 * readable text without highlighting; timed lyrics stay highlighted and seekable.
 */
public final class LyricsPanel {

    private static final ExecutorService LOCAL_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final ExecutorService NET_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final int COLOR_ACTIVE = 0xFFF0D5B8;
    private static final int COLOR_INACTIVE = 0xFFBFAFA8;
    private static final int COLOR_PLAIN = 0xFFE8D5D2;

    private static final int ONLINE_IDLE = 0;
    private static final int ONLINE_SEARCHING = 1;
    private static final int ONLINE_NOT_FOUND = 2;
    private static final int ONLINE_ERROR = 3;

    private final Activity activity;
    private final PlayerController controller;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LyricsCache cache;
    private final View panel;
    private final ScrollView scroll;
    private final LinearLayout linesContainer;
    private final View empty;
    private final TextView songTitle;
    private final TextView sourceView;
    private final ProgressBar progress;
    private final TextView emptyTitle;
    private final TextView emptyHint;
    private final View actionsBox;
    private final TextView retryButton;
    private final List<TextView> lineViews = new ArrayList<>();

    private Lyrics lyrics;
    private Song currentSong;
    private int loadToken = 0;
    private int activeIndex = -2;
    private boolean open = false;
    private boolean destroyed = false;
    private boolean localLoading = false;
    private int onlineState = ONLINE_IDLE;
    private boolean onlineSource = false;
    private String onlineTrack = "";
    private String onlineArtist = "";
    private int edgePad;

    private LyricsPanel(Activity activity, PlayerController controller) {
        this.activity = activity;
        this.controller = controller;
        File cacheBase = activity.getCacheDir();
        if (cacheBase == null) cacheBase = activity.getFilesDir();
        cache = new LyricsCache(cacheBase == null ? null : new File(cacheBase, "lyrics"));

        panel = activity.findViewById(R.id.lyrics_panel);
        scroll = activity.findViewById(R.id.lyrics_scroll);
        linesContainer = activity.findViewById(R.id.lyrics_lines);
        empty = activity.findViewById(R.id.lyrics_empty);
        songTitle = activity.findViewById(R.id.lyrics_song_title);
        sourceView = activity.findViewById(R.id.lyrics_source);
        progress = activity.findViewById(R.id.lyrics_progress);
        emptyTitle = activity.findViewById(R.id.lyrics_empty_title);
        emptyHint = activity.findViewById(R.id.lyrics_empty_hint);
        actionsBox = activity.findViewById(R.id.lyrics_empty_actions);
        retryButton = activity.findViewById(R.id.btn_lyrics_retry);

        View btn = activity.findViewById(R.id.btn_lyrics);
        if (btn != null) btn.setOnClickListener(v -> openPanel());
        View chip = activity.findViewById(R.id.btn_lyrics_chip);
        if (chip != null) chip.setOnClickListener(v -> openPanel());
        View close = activity.findViewById(R.id.btn_lyrics_close);
        if (close != null) close.setOnClickListener(v -> close());
        if (retryButton != null) {
            retryButton.setOnClickListener(v -> {
                if (currentSong != null && onlineState != ONLINE_SEARCHING) {
                    startOnlineSearch(currentSong, currentSong.title, currentSong.artist, true);
                }
            });
        }
        View editButton = activity.findViewById(R.id.btn_lyrics_edit);
        if (editButton != null) editButton.setOnClickListener(v -> showManualSearchDialog());

        edgePad = Math.max(activity.getResources().getDisplayMetrics().heightPixels / 3, dp(120));
        linesContainer.setPadding(0, edgePad, 0, edgePad);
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
        onlineState = ONLINE_IDLE;
        onlineSource = false;
        onlineTrack = "";
        onlineArtist = "";
        localLoading = song != null;
        songTitle.setText(song == null ? "" : song.title);
        if (sourceView != null) sourceView.setVisibility(View.GONE);
        if (song == null) {
            renderEmptyState();
            return;
        }
        renderEmptyState();
        final int token = ++loadToken;
        final Song requested = song;
        LOCAL_EXECUTOR.execute(() -> {
            final Lyrics loaded = LyricsLoader.loadFor(requested);
            main.post(() -> {
                if (destroyed || token != loadToken) return;
                if (currentSong != requested) return;
                localLoading = false;
                if (loaded != null && !loaded.isEmpty()) {
                    showLyrics(loaded, false, null, null);
                } else {
                    lyrics = null;
                    onlineState = ONLINE_IDLE;
                    renderEmptyState();
                    if (open) maybeAutoSearch();
                }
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
        if (lyrics != null && !lyrics.isEmpty()) {
            renderLines();
            updateActive(controller.getPositionMs());
        } else {
            renderEmptyState();
            maybeAutoSearch();
        }
    }

    private void maybeAutoSearch() {
        if (!open || destroyed || currentSong == null) return;
        if (lyrics != null && !lyrics.isEmpty()) return;
        if (localLoading) return;
        if (onlineState != ONLINE_IDLE) return;
        startOnlineSearch(currentSong, currentSong.title, currentSong.artist, false);
    }

    private void showLyrics(Lyrics loaded, boolean online, String trackName, String artistName) {
        lyrics = loaded;
        onlineSource = online;
        onlineTrack = trackName == null ? "" : trackName;
        onlineArtist = artistName == null ? "" : artistName;
        activeIndex = -2;
        localLoading = false;
        if (online) onlineState = ONLINE_IDLE;
        renderLines();
        if (open) updateActive(controller.getPositionMs());
    }

    private void startOnlineSearch(final Song song, String title, String artist, final boolean forceNetwork) {
        if (song == null || destroyed) return;
        String qTitle = title == null ? "" : title.trim();
        String qArtist = artist == null ? "" : artist.trim();
        if (qTitle.isEmpty()) qTitle = song.title == null ? "" : song.title.trim();
        if (qTitle.isEmpty()) {
            onlineState = ONLINE_NOT_FOUND;
            renderEmptyState();
            return;
        }
        final String queryTitle = qTitle;
        final String queryArtist = qArtist;
        final int token = ++loadToken;
        final Song requested = song;
        localLoading = false;
        lyrics = null;
        onlineState = ONLINE_SEARCHING;
        onlineSource = false;
        onlineTrack = "";
        onlineArtist = "";
        renderEmptyState();

        NET_EXECUTOR.execute(() -> {
            final String queryKey = LyricsCache.keyFor(queryArtist, queryTitle, requested.durationMs);
            final String songKey = LyricsCache.keyFor(requested.artist, requested.title, requested.durationMs);
            LrclibClient.Result result = null;
            if (!forceNetwork) {
                LyricsCache.CacheEntry cached = cache.get(queryKey);
                if (cached != null) {
                    if (cached.miss) {
                        result = LrclibClient.notFound();
                    } else if (parseText(cached.text) != null) {
                        result = LrclibClient.found(cached.text, cached.trackName, cached.artistName);
                    }
                }
            }
            if (result == null) {
                LrclibClient.Result fresh = LrclibClient.search(queryTitle, queryArtist, requested.durationMs);
                if (fresh.isFound()) {
                    Lyrics check = parseText(fresh.text);
                    if (check != null && !check.isEmpty()) {
                        cache.putFound(queryKey, fresh.text, fresh.trackName, fresh.artistName);
                        if (!songKey.equals(queryKey)) {
                            cache.putFound(songKey, fresh.text, fresh.trackName, fresh.artistName);
                        }
                        result = fresh;
                    } else {
                        cache.putMiss(queryKey);
                        result = LrclibClient.notFound();
                    }
                } else {
                    if (fresh.isNotFound()) cache.putMiss(queryKey);
                    result = fresh;
                }
            }
            final Lyrics parsed = result.isFound() ? parseText(result.text) : null;
            final boolean found = parsed != null && !parsed.isEmpty();
            final LrclibClient.Result outcome = result;
            final Lyrics parsedLyrics = parsed;
            main.post(() -> {
                if (destroyed || token != loadToken) return;
                if (currentSong != requested) return;
                localLoading = false;
                if (found) {
                    showLyrics(parsedLyrics, true, outcome.trackName, outcome.artistName);
                } else {
                    onlineState = outcome.isNetworkError() ? ONLINE_ERROR : ONLINE_NOT_FOUND;
                    renderEmptyState();
                }
            });
        });
    }

    private void showManualSearchDialog() {
        final Song song = currentSong;
        if (song == null || destroyed) return;
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(20);
        box.setPadding(padH, dp(8), padH, 0);

        final EditText titleInput = new EditText(activity);
        titleInput.setHint(R.string.lyrics_dialog_title_hint);
        titleInput.setSingleLine(true);
        titleInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        titleInput.setText(song.title == null ? "" : song.title);
        box.addView(titleInput);

        final EditText artistInput = new EditText(activity);
        artistInput.setHint(R.string.lyrics_dialog_artist_hint);
        artistInput.setSingleLine(true);
        artistInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        String artist = song.artist == null ? "" : song.artist.trim();
        String unknown = activity.getString(R.string.unknown_artist);
        artistInput.setText(artist.equalsIgnoreCase(unknown) ? "" : artist);
        box.addView(artistInput);

        new AlertDialog.Builder(activity)
                .setTitle(R.string.lyrics_dialog_title)
                .setView(box)
                .setPositiveButton(R.string.lyrics_action_search, (d, which) -> {
                    if (destroyed || currentSong != song) return;
                    String t = titleInput.getText() == null ? "" : titleInput.getText().toString().trim();
                    String a = artistInput.getText() == null ? "" : artistInput.getText().toString().trim();
                    startOnlineSearch(song, t, a, true);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void renderLines() {
        linesContainer.removeAllViews();
        lineViews.clear();
        if (lyrics == null || lyrics.isEmpty()) {
            renderEmptyState();
            return;
        }
        empty.setVisibility(View.GONE);
        scroll.setVisibility(View.VISIBLE);
        boolean timed = lyrics.hasTiming();
        linesContainer.setPadding(0, timed ? edgePad : dp(8), 0, timed ? edgePad : dp(48));
        for (LyricLine line : lyrics.lines) {
            TextView tv = new TextView(activity);
            tv.setText(line.text.isEmpty() ? "\u266A" : line.text);
            tv.setTextSize(timed ? 18f : 17f);
            tv.setTextColor(timed ? COLOR_INACTIVE : COLOR_PLAIN);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tv.setPadding(0, dp(10), 0, dp(10));
            tv.setGravity(Gravity.CENTER_HORIZONTAL);
            tv.setLineSpacing(0f, timed ? 1.15f : 1.3f);
            if (timed) {
                final long time = line.timeMs;
                tv.setOnClickListener(v -> controller.seekTo((int) Math.min(Integer.MAX_VALUE, time)));
            }
            linesContainer.addView(tv);
            lineViews.add(tv);
        }
        renderSourceLabel();
        if (!timed) {
            activeIndex = -2;
            scroll.post(() -> scroll.scrollTo(0, 0));
        }
    }

    private void renderSourceLabel() {
        if (sourceView == null) return;
        if (lyrics == null || lyrics.isEmpty()) {
            sourceView.setVisibility(View.GONE);
            return;
        }
        if (!onlineSource) {
            sourceView.setText(R.string.lyrics_source_local);
        } else {
            String t = onlineTrack == null ? "" : onlineTrack.trim();
            String a = onlineArtist == null ? "" : onlineArtist.trim();
            if (t.isEmpty() && a.isEmpty()) {
                sourceView.setText(R.string.lyrics_source_online_plain);
            } else {
                sourceView.setText(activity.getString(R.string.lyrics_source_online,
                        t.isEmpty() ? "–" : t, a.isEmpty() ? "–" : a));
            }
        }
        sourceView.setVisibility(View.VISIBLE);
    }

    private void renderEmptyState() {
        scroll.setVisibility(View.GONE);
        empty.setVisibility(View.VISIBLE);
        if (sourceView != null) sourceView.setVisibility(View.GONE);
        boolean searching = onlineState == ONLINE_SEARCHING;
        boolean loadingLocal = localLoading && lyrics == null && !searching;
        if (progress != null) progress.setVisibility((searching || loadingLocal) ? View.VISIBLE : View.GONE);

        int titleRes;
        if (loadingLocal) titleRes = R.string.lyrics_loading_local;
        else if (searching) titleRes = R.string.lyrics_searching;
        else if (onlineState == ONLINE_NOT_FOUND) titleRes = R.string.lyrics_not_found;
        else if (onlineState == ONLINE_ERROR) titleRes = R.string.lyrics_online_error;
        else titleRes = R.string.lyrics_empty;
        if (emptyTitle != null) emptyTitle.setText(titleRes);
        if (emptyHint != null) emptyHint.setText(R.string.lyrics_hint);

        boolean showActions = !searching && !loadingLocal;
        if (actionsBox != null) actionsBox.setVisibility(showActions ? View.VISIBLE : View.GONE);
        if (retryButton != null) {
            retryButton.setText(onlineState == ONLINE_IDLE ? R.string.lyrics_search_online : R.string.lyrics_retry);
        }
    }

    private void updateActive(int positionMs) {
        if (lyrics == null || lyrics.isEmpty() || lineViews.isEmpty()) return;
        if (!lyrics.hasTiming()) return;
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

    private static Lyrics parseText(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        Lyrics timed = LrcParser.parse(text);
        Lyrics result = timed;
        if (result == null || result.isEmpty()) {
            result = LrcParser.parsePlain(text);
        }
        if (result == null || result.isEmpty()) return null;
        return result;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
