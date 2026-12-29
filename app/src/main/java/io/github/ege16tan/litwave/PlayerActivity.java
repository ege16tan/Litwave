package io.github.ege16tan.litwave;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class PlayerActivity extends Activity {

    private static final int[] ART_BACKGROUNDS = {
            R.drawable.bg_art_sunset,
            R.drawable.bg_art_ocean,
            R.drawable.bg_art_amber,
            R.drawable.bg_art_violet,
            R.drawable.bg_art_rose,
            R.drawable.bg_art_forest
    };

    private static final int TINT_ACTIVE = 0xFFF0D5B8;
    private static final int TINT_INACTIVE = 0xB3FFFFFF;
    private static final float[] SPEED_VALUES = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    private static final int[] SPEED_LABEL_RES = {
            R.string.player_speed_050,
            R.string.player_speed_075,
            R.string.player_speed_100,
            R.string.player_speed_125,
            R.string.player_speed_150,
            R.string.player_speed_200
    };
    private static final int[] SLEEP_MINUTES = {0, 5, 10, 15, 30, 60};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PlayerController controller;
    private PlayerController.Listener listener;

    private TextView titleView;
    private TextView artistView;
    private TextView elapsedView;
    private TextView totalView;
    private ImageView artView;
    private ImageView playButton;
    private ImageView shuffleButton;
    private ImageView repeatButton;
    private ImageView repeatTopButton;
    private ImageView favoriteButton;
    private SeekBar seekBar;

    // LYRICS-BEGIN
    private io.github.ege16tan.litwave.lyrics.LyricsPanel lyricsPanel;
    // LYRICS-END

    private Song shownSong;
    private boolean seeking = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupEdgeToEdge();
        controller = PlayerController.get();
        controller.init(this);
        if (controller.getCurrentSong() == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_player);

        titleView = findViewById(R.id.player_title);
        artistView = findViewById(R.id.player_artist);
        elapsedView = findViewById(R.id.player_elapsed);
        totalView = findViewById(R.id.player_total);
        artView = findViewById(R.id.player_art);
        playButton = findViewById(R.id.btn_player_play);
        shuffleButton = findViewById(R.id.btn_player_shuffle);
        repeatButton = findViewById(R.id.btn_player_repeat);
        repeatTopButton = findViewById(R.id.btn_player_repeat_top);
        favoriteButton = findViewById(R.id.btn_favorite);
        seekBar = findViewById(R.id.player_seekbar);

        listener = new PlayerController.Listener() {
            @Override
            public void onPlayerStateChanged() {
                syncUi();
            }

            @Override
            public void onPlayerError(Song song) {
                if (song != null) {
                    Toast.makeText(PlayerActivity.this, getString(R.string.error_cannot_play, song.title), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(PlayerActivity.this, R.string.error_nothing_playable, Toast.LENGTH_SHORT).show();
                }
            }
        };

        // LYRICS-BEGIN
        lyricsPanel = io.github.ege16tan.litwave.lyrics.LyricsPanel.attach(this, controller);
        // LYRICS-END

        View root = findViewById(R.id.player_root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        findViewById(R.id.btn_player_close).setOnClickListener(v -> finish());

        playButton.setOnClickListener(v -> controller.playPause());
        findViewById(R.id.btn_player_prev).setOnClickListener(v -> controller.previous());
        findViewById(R.id.btn_player_next).setOnClickListener(v -> controller.next());
        shuffleButton.setOnClickListener(v -> controller.toggleShuffle());
        repeatButton.setOnClickListener(v -> controller.cycleRepeat());
        repeatTopButton.setOnClickListener(v -> controller.cycleRepeat());
        findViewById(R.id.btn_player_volume).setOnClickListener(v -> showVolumeDialog());
        findViewById(R.id.btn_player_equalizer).setOnClickListener(v -> openEqualizer());
        findViewById(R.id.btn_player_more).setOnClickListener(v -> showMoreMenu());
        favoriteButton.setOnClickListener(v -> toggleFavorite());
        findViewById(R.id.btn_add).setOnClickListener(v -> showAddDialog());

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    elapsedView.setText(formatTime(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                seeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                controller.seekTo(sb.getProgress());
                updateProgress();
            }
        });

        adjustCoverHeight();
        bindSongContent(controller.getCurrentSong());
        updatePlayButton();
        updateShuffleRepeat();
        updateFavorite();
        updateProgress();
    }

    @Override
    protected void onStart() {
        super.onStart();
        controller.addListener(listener);
        syncUi();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onStop() {
        super.onStop();
        controller.removeListener(listener);
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        syncUi();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        // LYRICS-BEGIN
        if (lyricsPanel != null) {
            lyricsPanel.destroy();
            lyricsPanel = null;
        }
        // LYRICS-END
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // LYRICS-BEGIN
        if (lyricsPanel != null && lyricsPanel.isOpen()) {
            lyricsPanel.close();
            return;
        }
        // LYRICS-END
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                if (event.getRepeatCount() == 0) controller.playPause();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                controller.seekTo(Math.max(0, controller.getPositionMs() - 5000));
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                int target = controller.getPositionMs() + 5000;
                int duration = controller.getDurationMs();
                if (duration > 0) target = Math.min(target, duration);
                controller.seekTo(target);
                return true;
            }
            case KeyEvent.KEYCODE_ESCAPE:
                onBackPressed();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private void setupEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
    }

    private void adjustCoverHeight() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int widthPx = dm.widthPixels - dp(32);
        int height = Math.min(dp(300), widthPx);
        int maxByHeight = dm.heightPixels - dp(320);
        if (maxByHeight < height) {
            height = Math.max(dp(140), maxByHeight);
        }
        if (height < dp(120)) height = dp(120);
        View cover = findViewById(R.id.artwork_container);
        ViewGroup.LayoutParams lp = cover.getLayoutParams();
        lp.height = height;
        cover.setLayoutParams(lp);
    }

    private void syncUi() {
        if (controller.consumeSpeedError()) {
            Toast.makeText(this, R.string.player_speed_unsupported, Toast.LENGTH_SHORT).show();
        }
        Song current = controller.getCurrentSong();
        if (current == null) {
            finish();
            return;
        }
        if (current != shownSong) {
            bindSongContent(current);
        }
        updatePlayButton();
        updateShuffleRepeat();
        updateFavorite();
        if (!seeking) {
            updateProgress();
        }
    }

    private void bindSongContent(Song song) {
        shownSong = song;
        titleView.setText(song.title);
        artistView.setText(song.artist);
        int duration = controller.getDurationMs();
        if (duration <= 0) {
            duration = (int) Math.min(Integer.MAX_VALUE, Math.max(0, song.durationMs));
        }
        seekBar.setMax(Math.max(1, duration));
        totalView.setText(formatTime(duration));
        elapsedView.setText(formatTime(controller.getPositionMs()));
        ArtworkLoader.bind(this, song, artView, ArtworkLoader.largePx(this), fallbackArt(song), 0);
        updateFavorite();
        // LYRICS-BEGIN
        if (lyricsPanel != null) {
            lyricsPanel.onSongChanged(song);
        }
        // LYRICS-END
    }

    private int fallbackArt(Song song) {
        String key = (song.album == null ? "" : song.album) + (song.title == null ? "" : song.title);
        int index = (key.hashCode() & 0x7fffffff) % ART_BACKGROUNDS.length;
        return ART_BACKGROUNDS[index];
    }

    private void updateProgress() {
        if (seeking) return;
        int controllerDuration = controller.getDurationMs();
        if (controllerDuration > 0 && controllerDuration != seekBar.getMax()) {
            seekBar.setMax(controllerDuration);
            totalView.setText(formatTime(controllerDuration));
        }
        int position = controller.getPositionMs();
        int max = Math.max(1, seekBar.getMax());
        seekBar.setProgress(Math.min(position, max));
        elapsedView.setText(formatTime(position));
        // LYRICS-BEGIN
        if (lyricsPanel != null) {
            lyricsPanel.onTick(position);
        }
        // LYRICS-END
    }

    private void updatePlayButton() {
        boolean playing = controller.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        playButton.setContentDescription(getString(playing ? R.string.cd_pause : R.string.cd_play));
    }

    private void updateShuffleRepeat() {
        ColorStateList active = ColorStateList.valueOf(TINT_ACTIVE);
        ColorStateList inactive = ColorStateList.valueOf(TINT_INACTIVE);
        shuffleButton.setImageTintList(controller.isShuffle() ? active : inactive);
        int mode = controller.getRepeatMode();
        int icon = mode == PlayerController.REPEAT_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat;
        ColorStateList repeatTint = mode == PlayerController.REPEAT_OFF ? inactive : active;
        repeatButton.setImageResource(icon);
        repeatButton.setImageTintList(repeatTint);
        repeatTopButton.setImageResource(icon);
        repeatTopButton.setImageTintList(repeatTint);
        int cdRes;
        if (mode == PlayerController.REPEAT_ONE) cdRes = R.string.player_repeat_one;
        else if (mode == PlayerController.REPEAT_ALL) cdRes = R.string.player_repeat_all;
        else cdRes = R.string.player_repeat_off;
        String cd = getString(cdRes);
        repeatButton.setContentDescription(cd);
        repeatTopButton.setContentDescription(cd);
    }

    private void updateFavorite() {
        Song song = controller.getCurrentSong();
        boolean fav = song != null && Favorites.isFavorite(this, song);
        favoriteButton.setImageResource(fav ? R.drawable.ic_favorite_filled : R.drawable.ic_favorite);
        favoriteButton.setImageTintList(ColorStateList.valueOf(fav ? TINT_ACTIVE : 0xFFFFFFFF));
    }

    private void toggleFavorite() {
        Song song = controller.getCurrentSong();
        if (song == null) return;
        Favorites.toggle(this, song);
        updateFavorite();
    }

    // ------------------------------------------------------------- volume / EQ

    private void showVolumeDialog() {
        final AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        final int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(Math.max(0, Math.min(max, current)));
        bar.setProgressTintList(ColorStateList.valueOf(TINT_ACTIVE));
        bar.setThumbTintList(ColorStateList.valueOf(TINT_ACTIVE));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    try {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                    } catch (Exception ignored) {
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        FrameLayout wrap = new FrameLayout(this);
        int padH = dp(20);
        wrap.setPadding(padH, dp(8), padH, 0);
        wrap.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle(R.string.player_volume_title)
                .setView(wrap)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void openEqualizer() {
        try {
            Intent intent = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
            intent.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, controller.getAudioSessionId());
            intent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
            intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.player_equalizer_missing, Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ menus

    private void showMoreMenu() {
        final Song song = controller.getCurrentSong();
        if (song == null) return;
        final String[] items = {
                getString(R.string.player_more_info),
                getString(R.string.player_more_speed),
                getString(R.string.player_more_sleep),
                getString(R.string.player_playlist_add),
                getString(R.string.player_more_folder),
                getString(R.string.player_add_title)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.player_more_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        showInfo(song);
                    } else if (which == 1) {
                        showSpeedDialog();
                    } else if (which == 2) {
                        showSleepDialog();
                    } else if (which == 3) {
                        showAddToPlaylistDialog(song);
                    } else if (which == 4) {
                        showFolder(song);
                    } else {
                        controller.addToQueue(song, false);
                        Toast.makeText(this, R.string.queue_added, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showAddToPlaylistDialog(final Song song) {
        if (song == null) return;
        if (song.path == null || song.path.trim().isEmpty()) {
            Toast.makeText(this, R.string.player_playlist_error, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<PlaylistStore.Playlist> playlists = PlaylistStore.list(this);
        if (playlists.isEmpty()) {
            showNewPlaylistDialog(song);
            return;
        }
        final String[] items = new String[playlists.size() + 1];
        for (int i = 0; i < playlists.size(); i++) {
            items[i] = playlists.get(i).name;
        }
        items[playlists.size()] = getString(R.string.player_playlist_new);
        new AlertDialog.Builder(this)
                .setTitle(R.string.player_playlist_add)
                .setItems(items, (d, which) -> {
                    if (which == playlists.size()) {
                        showNewPlaylistDialog(song);
                    } else {
                        addSongToPlaylist(song, playlists.get(which).name);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void addSongToPlaylist(Song song, String name) {
        if (song == null || name == null) return;
        if (!PlaylistStore.exists(this, name)) {
            Toast.makeText(this, R.string.player_playlist_error, Toast.LENGTH_SHORT).show();
            return;
        }
        boolean already = PlaylistStore.songPaths(this, name).contains(song.path);
        if (already) {
            Toast.makeText(this, getString(R.string.player_playlist_exists, name), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean added = PlaylistStore.addSong(this, name, song.path);
        if (added) {
            Toast.makeText(this, getString(R.string.player_playlist_added, name), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.player_playlist_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void showNewPlaylistDialog(final Song song) {
        final EditText input = new EditText(this);
        input.setHint(R.string.player_playlist_new_hint);
        input.setSingleLine(true);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.player_playlist_new_title)
                .setView(wrap)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = input.getText() == null ? "" : input.getText().toString().trim();
            if (raw.isEmpty()) {
                Toast.makeText(PlayerActivity.this, R.string.player_playlist_name_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            if (PlaylistStore.exists(PlayerActivity.this, raw)) {
                dialog.dismiss();
                addSongToPlaylist(song, raw);
                return;
            }
            if (!PlaylistStore.create(PlayerActivity.this, raw)) {
                Toast.makeText(PlayerActivity.this, R.string.player_playlist_error, Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            addSongToPlaylist(song, raw);
        }));
        dialog.show();
    }

    private void showSpeedDialog() {
        final String[] labels = new String[SPEED_LABEL_RES.length];
        for (int i = 0; i < SPEED_LABEL_RES.length; i++) {
            labels[i] = getString(SPEED_LABEL_RES[i]);
        }
        float current = controller.getSpeed();
        int checked = 2;
        for (int i = 0; i < SPEED_VALUES.length; i++) {
            if (Math.abs(SPEED_VALUES[i] - current) < 0.01f) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.player_speed_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    boolean ok = controller.setSpeed(SPEED_VALUES[which]);
                    boolean error = controller.consumeSpeedError();
                    if (!ok || error) {
                        Toast.makeText(this, R.string.player_speed_unsupported, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, getString(R.string.player_speed_set, labels[which]), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showSleepDialog() {
        final String[] labels = {
                getString(R.string.player_sleep_off),
                getString(R.string.player_sleep_5),
                getString(R.string.player_sleep_10),
                getString(R.string.player_sleep_15),
                getString(R.string.player_sleep_30),
                getString(R.string.player_sleep_60),
                getString(R.string.player_sleep_track)
        };
        int checked = 0;
        if (controller.isSleepAfterCurrent()) {
            checked = labels.length - 1;
        } else {
            long remaining = controller.getSleepTimerRemainingMs();
            if (remaining > 0) {
                long bestDiff = Long.MAX_VALUE;
                for (int i = 1; i < SLEEP_MINUTES.length; i++) {
                    long diff = Math.abs(SLEEP_MINUTES[i] * 60000L - remaining);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        checked = i;
                    }
                }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.player_sleep_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which == labels.length - 1) {
                        controller.setSleepTimerMinutes(0);
                        controller.setSleepAfterCurrent(true);
                        Toast.makeText(this, R.string.player_sleep_track_toast, Toast.LENGTH_SHORT).show();
                    } else {
                        controller.setSleepAfterCurrent(false);
                        int minutes = SLEEP_MINUTES[which];
                        controller.setSleepTimerMinutes(minutes);
                        if (minutes <= 0) {
                            Toast.makeText(this, R.string.player_sleep_off_toast, Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, getString(R.string.player_sleep_set, minutes), Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showAddDialog() {
        final Song song = controller.getCurrentSong();
        if (song == null) return;
        final String[] items = {
                getString(R.string.player_more_queue_next),
                getString(R.string.player_more_queue_end)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.player_add_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        controller.addToQueue(song, true);
                        Toast.makeText(this, R.string.queue_added_next, Toast.LENGTH_SHORT).show();
                    } else {
                        controller.addToQueue(song, false);
                        Toast.makeText(this, R.string.queue_added, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showFolder(Song song) {
        if (song.folderPath == null || song.folderPath.isEmpty()) return;
        MusicLibrary.setSelectedFolders(this, Collections.singleton(song.folderPath));
        Toast.makeText(this, R.string.folder_shown, Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void showInfo(Song song) {
        StringBuilder sb = new StringBuilder();
        appendInfo(sb, R.string.info_name, song.title);
        appendInfo(sb, R.string.info_artist, song.artist);
        appendInfo(sb, R.string.info_album, song.album);
        if (song.albumArtist != null && !song.albumArtist.isEmpty() && !song.albumArtist.equals(song.artist)) {
            appendInfo(sb, R.string.info_album_artist, song.albumArtist);
        }
        if (song.track > 0) appendInfo(sb, R.string.info_track, String.valueOf(song.track));
        if (song.disc > 0) appendInfo(sb, R.string.info_disc, String.valueOf(song.disc));
        if (song.year > 0) appendInfo(sb, R.string.info_year, String.valueOf(song.year));
        if (song.genre != null && !song.genre.isEmpty()) appendInfo(sb, R.string.info_genre, song.genre);
        if (song.format != null && !song.format.isEmpty()) appendInfo(sb, R.string.info_format, song.format);
        appendInfo(sb, R.string.info_duration, formatTime((int) Math.min(Integer.MAX_VALUE, song.durationMs)));
        if (song.fileSize > 0) appendInfo(sb, R.string.info_size, formatSize(song.fileSize));
        appendInfo(sb, R.string.info_path, song.path);
        new AlertDialog.Builder(this)
                .setTitle(R.string.info_title)
                .setMessage(sb.toString().trim())
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void appendInfo(StringBuilder sb, int labelRes, String value) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) v = getString(R.string.info_none);
        sb.append(getString(R.string.info_line, getString(labelRes), v)).append('\n');
    }

    private String formatSize(long bytes) {
        if (bytes >= 1048576L) {
            return String.format(Locale.getDefault(), "%.1f MB", bytes / 1048576.0);
        }
        return String.format(Locale.getDefault(), "%d KB", Math.max(1L, bytes / 1024L));
    }

    private static String formatTime(int ms) {
        if (ms < 0) ms = 0;
        int totalSeconds = ms / 1000;
        return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
