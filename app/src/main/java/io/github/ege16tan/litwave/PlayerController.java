package io.github.ege16tan.litwave;

import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

public final class PlayerController {

    public interface Listener {
        void onPlayerStateChanged();
    }

    private static final PlayerController INSTANCE = new PlayerController();

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private MediaPlayer mediaPlayer;
    private List<Song> playlist = new ArrayList<>();
    private int index = -1;
    private boolean prepared = false;
    private boolean shuffle = false;
    private boolean repeat = false;

    private PlayerController() {
    }

    public static PlayerController get() {
        return INSTANCE;
    }

    public void setPlaylist(List<Song> playlist, int index) {
        if (playlist == null || playlist.isEmpty()) return;
        if (index < 0 || index >= playlist.size()) index = 0;
        this.playlist = new ArrayList<>(playlist);
        this.index = index;
        openCurrent();
    }

    private void openCurrent() {
        releasePlayer();
        if (index < 0 || index >= playlist.size()) {
            notifyListeners();
            return;
        }
        Song song = playlist.get(index);
        if (song == null || song.path == null) {
            notifyListeners();
            return;
        }
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setDataSource(song.path);
            mp.setOnCompletionListener(p -> onTrackCompleted());
            mp.setOnErrorListener((p, what, extra) -> {
                prepared = false;
                notifyListeners();
                return true;
            });
            mp.prepare();
            mp.start();
            mediaPlayer = mp;
            prepared = true;
        } catch (Exception e) {
            try {
                mp.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
            prepared = false;
        }
        notifyListeners();
    }

    private void onTrackCompleted() {
        if (repeat) {
            try {
                if (mediaPlayer != null) {
                    mediaPlayer.seekTo(0);
                    mediaPlayer.start();
                }
            } catch (Exception ignored) {
            }
            notifyListeners();
        } else {
            next();
        }
    }

    public Song getCurrentSong() {
        if (index < 0 || index >= playlist.size()) return null;
        return playlist.get(index);
    }

    public boolean isPlaying() {
        try {
            return mediaPlayer != null && prepared && mediaPlayer.isPlaying();
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isShuffle() {
        return shuffle;
    }

    public boolean isRepeat() {
        return repeat;
    }

    public int getPositionMs() {
        try {
            if (mediaPlayer != null && prepared) {
                return Math.max(0, mediaPlayer.getCurrentPosition());
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    public int getDurationMs() {
        try {
            if (mediaPlayer != null && prepared) {
                int duration = mediaPlayer.getDuration();
                if (duration > 0) return duration;
            }
        } catch (Exception ignored) {
        }
        Song song = getCurrentSong();
        if (song != null && song.durationMs > 0) {
            return (int) Math.min(Integer.MAX_VALUE, song.durationMs);
        }
        return 0;
    }

    public void playPause() {
        if (mediaPlayer == null || !prepared) return;
        try {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
            } else {
                mediaPlayer.start();
            }
        } catch (Exception ignored) {
        }
        notifyListeners();
    }

    public void next() {
        if (playlist.isEmpty()) return;
        if (shuffle && playlist.size() > 1) {
            int nextIndex = index;
            while (nextIndex == index) {
                nextIndex = random.nextInt(playlist.size());
            }
            index = nextIndex;
        } else {
            index = (index + 1) % playlist.size();
        }
        openCurrent();
    }

    public void previous() {
        if (playlist.isEmpty()) return;
        index = (index - 1 + playlist.size()) % playlist.size();
        openCurrent();
    }

    public void seekTo(int ms) {
        if (mediaPlayer == null || !prepared) return;
        int duration = getDurationMs();
        int target = Math.max(0, duration > 0 ? Math.min(ms, duration) : ms);
        try {
            mediaPlayer.seekTo(target);
        } catch (Exception ignored) {
        }
        notifyListeners();
    }

    public void toggleShuffle() {
        shuffle = !shuffle;
        notifyListeners();
    }

    public void toggleRepeat() {
        repeat = !repeat;
        notifyListeners();
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.reset();
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
        prepared = false;
    }

    private void notifyListeners() {
        mainHandler.post(() -> {
            for (Listener listener : listeners) {
                try {
                    listener.onPlayerStateChanged();
                } catch (Exception ignored) {
                }
            }
        });
    }
}
