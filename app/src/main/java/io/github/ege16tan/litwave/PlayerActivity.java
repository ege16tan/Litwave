package io.github.ege16tan.litwave;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Insets;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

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

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PlayerController controller;
    private PlayerController.Listener listener;

    private TextView titleView;
    private TextView artistView;
    private TextView elapsedView;
    private TextView totalView;
    private TextView lyricsSongTitle;
    private ImageView artView;
    private ImageView playButton;
    private ImageView shuffleButton;
    private ImageView repeatButton;
    private ImageView repeatTopButton;
    private SeekBar seekBar;
    private View lyricsPanel;

    private Song shownSong;
    private boolean seeking = false;
    private int artRequest = 0;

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
        if (controller.getCurrentSong() == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_player);

        titleView = findViewById(R.id.player_title);
        artistView = findViewById(R.id.player_artist);
        elapsedView = findViewById(R.id.player_elapsed);
        totalView = findViewById(R.id.player_total);
        lyricsSongTitle = findViewById(R.id.lyrics_song_title);
        artView = findViewById(R.id.player_art);
        playButton = findViewById(R.id.btn_player_play);
        shuffleButton = findViewById(R.id.btn_player_shuffle);
        repeatButton = findViewById(R.id.btn_player_repeat);
        repeatTopButton = findViewById(R.id.btn_player_repeat_top);
        seekBar = findViewById(R.id.player_seekbar);
        lyricsPanel = findViewById(R.id.lyrics_panel);

        listener = this::syncUi;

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
        findViewById(R.id.btn_lyrics).setOnClickListener(v -> showLyrics(true));
        findViewById(R.id.btn_lyrics_chip).setOnClickListener(v -> showLyrics(true));
        findViewById(R.id.btn_lyrics_close).setOnClickListener(v -> showLyrics(false));

        playButton.setOnClickListener(v -> controller.playPause());
        findViewById(R.id.btn_player_prev).setOnClickListener(v -> controller.previous());
        findViewById(R.id.btn_player_next).setOnClickListener(v -> controller.next());
        shuffleButton.setOnClickListener(v -> controller.toggleShuffle());
        repeatButton.setOnClickListener(v -> controller.toggleRepeat());
        repeatTopButton.setOnClickListener(v -> controller.toggleRepeat());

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

        bindSongContent(controller.getCurrentSong());
        updatePlayButton();
        updateShuffleRepeat();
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
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (lyricsPanel != null && lyricsPanel.getVisibility() == View.VISIBLE) {
            showLyrics(false);
        } else {
            super.onBackPressed();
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

    private void syncUi() {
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
        if (!seeking) {
            updateProgress();
        }
    }

    private void bindSongContent(Song song) {
        shownSong = song;
        lyricsPanel.setVisibility(View.GONE);
        titleView.setText(song.title);
        artistView.setText(song.artist);
        lyricsSongTitle.setText(song.title);
        int duration = controller.getDurationMs();
        if (duration <= 0) {
            duration = (int) Math.min(Integer.MAX_VALUE, Math.max(0, song.durationMs));
        }
        seekBar.setMax(Math.max(1, duration));
        totalView.setText(formatTime(duration));
        elapsedView.setText(formatTime(controller.getPositionMs()));
        loadArtwork(song);
    }

    private void loadArtwork(final Song song) {
        final int token = ++artRequest;
        artView.setImageDrawable(null);
        artView.setBackgroundResource(fallbackArt(song));
        if (song.path == null) return;

        new Thread(() -> {
            Bitmap bitmap = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(song.path);
                byte[] picture = retriever.getEmbeddedPicture();
                if (picture != null) {
                    bitmap = BitmapFactory.decodeByteArray(picture, 0, picture.length);
                }
            } catch (Exception | OutOfMemoryError ignored) {
            } finally {
                try {
                    retriever.release();
                } catch (Exception ignored) {
                }
            }
            if (bitmap == null) return;
            final Bitmap result = bitmap;
            runOnUiThread(() -> {
                if (isFinishing() || token != artRequest || shownSong != song) return;
                artView.setBackgroundColor(0xFF1A1210);
                artView.setImageBitmap(result);
            });
        }).start();
    }

    private int fallbackArt(Song song) {
        String key = (song.album == null ? "" : song.album) + (song.title == null ? "" : song.title);
        int index = (key.hashCode() & 0x7fffffff) % ART_BACKGROUNDS.length;
        return ART_BACKGROUNDS[index];
    }

    private void showLyrics(boolean show) {
        if (show) {
            Song current = controller.getCurrentSong();
            if (current != null) {
                lyricsSongTitle.setText(current.title);
            }
            lyricsPanel.setVisibility(View.VISIBLE);
        } else {
            lyricsPanel.setVisibility(View.GONE);
        }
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
        repeatButton.setImageTintList(controller.isRepeat() ? active : inactive);
        repeatTopButton.setImageTintList(controller.isRepeat() ? active : inactive);
    }

    private static String formatTime(int ms) {
        if (ms < 0) ms = 0;
        int totalSeconds = ms / 1000;
        return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }
}
