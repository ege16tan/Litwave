package io.github.ege16tan.litwave;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PlayerController {

    public interface Listener {
        void onPlayerStateChanged();

        default void onPlayerError(Song song) {
        }
    }

    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_ALL = 1;
    public static final int REPEAT_ONE = 2;

    private static final String SESSION_FILE = "session.bin";
    private static final PlayerController INSTANCE = new PlayerController();

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor();
    private final ArrayList<Integer> history = new ArrayList<>();
    private final Set<Integer> playedInShuffle = new HashSet<>();

    private Context app;
    private boolean initialized = false;
    private AudioManager audioManager;
    private boolean focusGranted = false;
    private boolean resumeOnFocus = false;

    private MediaPlayer mediaPlayer;
    private List<Song> playlist = new ArrayList<>();
    private int index = -1;
    private boolean prepared = false;
    private boolean shuffle = false;
    private int repeatMode = REPEAT_OFF;
    private int errorSkips = 0;
    private int resumePosMs = 0;
    private float speed = 1.0f;
    private float appliedSpeed = 1.0f;
    private boolean speedError = false;
    private boolean sleepAfterCurrent = false;
    private long sleepTimerEndUptime = 0L;

    private final AudioManager.OnAudioFocusChangeListener focusListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override
        public void onAudioFocusChange(int change) {
            if (change == AudioManager.AUDIOFOCUS_LOSS) {
                resumeOnFocus = false;
                if (isPlaying()) pauseInternal(true);
            } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                resumeOnFocus = isPlaying();
                if (resumeOnFocus) pauseInternal(false);
            } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                if (resumeOnFocus) {
                    resumeOnFocus = false;
                    if (prepared && !isPlaying()) startInternal();
                }
            }
        }
    };

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())
                    && isPlaying()) {
                pause();
            }
        }
    };

    private final Runnable saveTicker = new Runnable() {
        @Override
        public void run() {
            if (isPlaying()) {
                saveSession();
                mainHandler.postDelayed(this, 10000);
            }
        }
    };

    private final Runnable sleepTimerTask = new Runnable() {
        @Override
        public void run() {
            sleepTimerEndUptime = 0L;
            if (isPlaying()) {
                pause();
            } else {
                notifyListeners();
                saveSession();
            }
        }
    };

    private static final class Session implements Serializable {
        private static final long serialVersionUID = 1L;
        ArrayList<Song> playlist;
        int index;
        int positionMs;
        boolean shuffle;
        int repeatMode;
    }

    private PlayerController() {
    }

    public static PlayerController get() {
        return INSTANCE;
    }

    public void init(Context context) {
        if (initialized || context == null) return;
        app = context.getApplicationContext();
        audioManager = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        shuffle = Prefs.get(app).getBoolean(Prefs.KEY_SHUFFLE, false);
        repeatMode = Prefs.get(app).getInt(Prefs.KEY_REPEAT, REPEAT_OFF);
        if (repeatMode < REPEAT_OFF || repeatMode > REPEAT_ONE) repeatMode = REPEAT_OFF;
        try {
            IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                app.registerReceiver(noisyReceiver, filter);
            }
        } catch (Exception ignored) {
        }
        initialized = true;
        restoreSession();
    }

    // ------------------------------------------------------------ playlist

    public void setPlaylist(List<Song> newPlaylist, int startIndex) {
        if (newPlaylist == null || newPlaylist.isEmpty()) return;
        if (startIndex < 0 || startIndex >= newPlaylist.size()) startIndex = 0;
        playlist = new ArrayList<>(newPlaylist);
        index = startIndex;
        history.clear();
        playedInShuffle.clear();
        if (shuffle) playedInShuffle.add(index);
        errorSkips = 0;
        resumePosMs = 0;
        sleepAfterCurrent = false;
        openCurrent(0, true);
    }

    public List<Song> getPlaylist() {
        return new ArrayList<>(playlist);
    }

    public int getIndex() {
        return index;
    }

    public void playAt(int i) {
        if (i < 0 || i >= playlist.size()) return;
        if (i == index && prepared) {
            play();
            return;
        }
        if (index >= 0) addHistory(index);
        index = i;
        sleepAfterCurrent = false;
        if (shuffle) playedInShuffle.add(i);
        errorSkips = 0;
        openCurrent(0, true);
    }

    public void addToQueue(Song song, boolean asNext) {
        if (song == null) return;
        if (playlist.isEmpty() || getCurrentSong() == null) {
            List<Song> list = new ArrayList<>();
            list.add(song);
            setPlaylist(list, 0);
            return;
        }
        int insertAt = asNext ? Math.min(index + 1, playlist.size()) : playlist.size();
        playlist.add(insertAt, song);
        if (asNext && insertAt <= index) index++;
        if (shuffle) {
            history.clear();
            playedInShuffle.clear();
            playedInShuffle.add(index);
        }
        notifyListeners();
        saveSession();
    }

    public void removeAt(int i) {
        if (i < 0 || i >= playlist.size()) return;
        boolean wasCurrent = i == index;
        boolean wasPlaying = isPlaying();
        playlist.remove(i);
        history.clear();
        playedInShuffle.clear();
        if (playlist.isEmpty()) {
            index = -1;
            releasePlayer();
            abandonFocus();
            cancelSleepTimerInternal();
            mainHandler.removeCallbacks(saveTicker);
            notifyListeners();
            saveSession();
            return;
        }
        if (i < index) {
            index--;
            if (shuffle) playedInShuffle.add(index);
            notifyListeners();
            saveSession();
            return;
        }
        if (wasCurrent) {
            if (index >= playlist.size()) index = playlist.size() - 1;
            if (shuffle) playedInShuffle.add(index);
            openCurrent(0, wasPlaying);
            return;
        }
        notifyListeners();
        saveSession();
    }

    // ------------------------------------------------------------ playback

    private void openCurrent(int startPos, boolean autoPlay) {
        releasePlayer();
        if (index < 0 || index >= playlist.size()) {
            notifyListeners();
            return;
        }
        Song song = playlist.get(index);
        if (song == null || song.path == null) {
            notifyError(song);
            skipAfterError(autoPlay);
            return;
        }
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setDataSource(song.path);
            mp.setOnCompletionListener(p -> onTrackCompleted());
            mp.setOnErrorListener((p, what, extra) -> {
                onPlaybackError();
                return true;
            });
            mp.prepare();
            int dur = 0;
            try {
                dur = mp.getDuration();
            } catch (Exception ignored) {
            }
            if (startPos > 0 && dur > 0 && startPos < dur) {
                try {
                    mp.seekTo(startPos);
                } catch (Exception ignored) {
                }
            }
            mediaPlayer = mp;
            prepared = true;
            resumePosMs = startPos > 0 ? startPos : 0;
            errorSkips = 0;
            if (autoPlay) {
                requestFocus();
                mp.start();
                applySpeedIfNeeded();
                ensureService();
                scheduleSave();
            }
        } catch (Exception e) {
            try {
                mp.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
            prepared = false;
            notifyError(song);
            skipAfterError(autoPlay);
            return;
        }
        notifyListeners();
        saveSession();
    }

    private void onPlaybackError() {
        Song failed = getCurrentSong();
        releasePlayer();
        notifyError(failed);
        skipAfterError(true);
    }

    private void skipAfterError(boolean autoPlay) {
        errorSkips++;
        if (playlist.size() <= 1 || errorSkips >= playlist.size()) {
            errorSkips = 0;
            abandonFocus();
            mainHandler.removeCallbacks(saveTicker);
            notifyListeners();
            return;
        }
        if (shuffle && playlist.size() > 1) {
            int pick = pickShuffleFrom(playedInShuffle);
            if (pick < 0) {
                playedInShuffle.clear();
                pick = pickShuffleFrom(playedInShuffle);
            }
            if (pick >= 0) index = pick;
            playedInShuffle.add(index);
        } else {
            index = (index + 1) % playlist.size();
        }
        openCurrent(0, autoPlay);
    }

    private void onTrackCompleted() {
        if (sleepAfterCurrent) {
            stopAfterCurrentTrack();
            return;
        }
        if (repeatMode == REPEAT_ONE) {
            restartCurrent();
            return;
        }
        if (!advance(true)) {
            resumePosMs = 0;
            try {
                if (mediaPlayer != null) mediaPlayer.seekTo(0);
            } catch (Exception ignored) {
            }
            abandonFocus();
            mainHandler.removeCallbacks(saveTicker);
            notifyListeners();
            saveSession();
        }
    }

    private void restartCurrent() {
        if (mediaPlayer == null || !prepared) {
            openCurrent(0, true);
            return;
        }
        try {
            mediaPlayer.seekTo(0);
            if (!mediaPlayer.isPlaying()) {
                requestFocus();
                mediaPlayer.start();
            }
        } catch (Exception ignored) {
        }
        resumePosMs = 0;
        notifyListeners();
    }

    private boolean advance(boolean fromCompletion) {
        if (playlist.isEmpty() || index < 0) return false;
        if (shuffle && playlist.size() > 1) {
            playedInShuffle.add(index);
            if (playedInShuffle.size() >= playlist.size()) {
                if (fromCompletion && repeatMode == REPEAT_OFF) return false;
                playedInShuffle.clear();
                playedInShuffle.add(index);
            }
            int pick = pickShuffleFrom(playedInShuffle);
            if (pick < 0) {
                if (fromCompletion && repeatMode == REPEAT_OFF) return false;
                playedInShuffle.clear();
                playedInShuffle.add(index);
                pick = pickShuffleFrom(playedInShuffle);
                if (pick < 0) return false;
            }
            addHistory(index);
            index = pick;
            playedInShuffle.add(index);
            openCurrent(0, true);
            return true;
        }
        int nextIndex = index + 1;
        if (nextIndex >= playlist.size()) {
            if (fromCompletion && repeatMode == REPEAT_OFF) return false;
            nextIndex = 0;
        }
        addHistory(index);
        index = nextIndex;
        if (shuffle) playedInShuffle.add(index);
        openCurrent(0, true);
        return true;
    }

    private int pickShuffleFrom(Set<Integer> played) {
        int n = playlist.size();
        if (n <= 1) return index;
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!played.contains(i)) candidates.add(i);
        }
        if (candidates.isEmpty()) return -1;
        return candidates.get(random.nextInt(candidates.size()));
    }

    private void addHistory(int i) {
        history.add(i);
        if (history.size() > 200) history.remove(0);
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

    public int getRepeatMode() {
        return repeatMode;
    }

    public int getAudioSessionId() {
        try {
            if (mediaPlayer != null) return mediaPlayer.getAudioSessionId();
        } catch (Exception ignored) {
        }
        return 0;
    }

    public int getPositionMs() {
        try {
            if (mediaPlayer != null && prepared) {
                return Math.max(0, mediaPlayer.getCurrentPosition());
            }
        } catch (Exception ignored) {
        }
        return Math.max(0, resumePosMs);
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
        if (isPlaying()) {
            pause();
        } else {
            play();
        }
    }

    public void play() {
        if (mediaPlayer == null || !prepared) {
            if (getCurrentSong() == null) return;
            int pos = resumePosMs;
            resumePosMs = 0;
            openCurrent(pos, true);
            return;
        }
        if (isPlaying()) return;
        startInternal();
    }

    private void startInternal() {
        if (mediaPlayer == null || !prepared) return;
        requestFocus();
        try {
            mediaPlayer.start();
        } catch (Exception ignored) {
        }
        applySpeedIfNeeded();
        resumeOnFocus = false;
        ensureService();
        scheduleSave();
        notifyListeners();
        saveSession();
    }

    public void pause() {
        pauseInternal(true);
    }

    private void pauseInternal(boolean abandon) {
        try {
            if (mediaPlayer != null && prepared) {
                if (mediaPlayer.isPlaying()) {
                    resumePosMs = Math.max(0, mediaPlayer.getCurrentPosition());
                    mediaPlayer.pause();
                }
            }
        } catch (Exception ignored) {
        }
        if (abandon) abandonFocus();
        mainHandler.removeCallbacks(saveTicker);
        notifyListeners();
        saveSession();
    }

    public void next() {
        if (playlist.isEmpty()) return;
        sleepAfterCurrent = false;
        advance(false);
    }

    public void previous() {
        if (playlist.isEmpty()) return;
        sleepAfterCurrent = false;
        if (shuffle) {
            if (!history.isEmpty()) {
                index = history.remove(history.size() - 1);
                openCurrent(0, true);
                return;
            }
            if (prepared) {
                seekTo(0);
                if (!isPlaying()) play();
            }
            return;
        }
        int prev = index - 1;
        if (prev < 0) {
            prev = repeatMode == REPEAT_ALL ? playlist.size() - 1 : 0;
        }
        index = prev;
        openCurrent(0, true);
    }

    public void seekTo(int ms) {
        if (mediaPlayer == null || !prepared) return;
        int duration = getDurationMs();
        int target = Math.max(0, duration > 0 ? Math.min(ms, duration) : ms);
        try {
            mediaPlayer.seekTo(target);
        } catch (Exception ignored) {
        }
        resumePosMs = target;
        notifyListeners();
        saveSession();
    }

    public void toggleShuffle() {
        setShuffle(!shuffle);
    }

    public void setShuffle(boolean on) {
        if (shuffle == on) return;
        shuffle = on;
        history.clear();
        playedInShuffle.clear();
        if (shuffle && index >= 0) playedInShuffle.add(index);
        Prefs.get(app).edit().putBoolean(Prefs.KEY_SHUFFLE, shuffle).apply();
        notifyListeners();
    }

    public void cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3;
        Prefs.get(app).edit().putInt(Prefs.KEY_REPEAT, repeatMode).apply();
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

    /** Called by the service when it is destroyed while nothing is playing. */
    public void stopPlayback() {
        if (isPlaying()) return;
        cancelSleepTimerInternal();
        if (mediaPlayer != null && prepared) {
            resumePosMs = getPositionMs();
        }
        releasePlayer();
        mainHandler.removeCallbacks(saveTicker);
        notifyListeners();
    }

    // ------------------------------------------------------- focus, service

    private void requestFocus() {
        if (audioManager == null) return;
        try {
            int result = audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            focusGranted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch (Exception ignored) {
        }
    }

    private void abandonFocus() {
        if (audioManager == null || !focusGranted) return;
        try {
            audioManager.abandonAudioFocus(focusListener);
        } catch (Exception ignored) {
        }
        focusGranted = false;
    }

    private void ensureService() {
        if (app == null) return;
        try {
            Intent intent = new Intent(app, PlaybackService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(intent);
            } else {
                app.startService(intent);
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------ session storage

    private void scheduleSave() {
        mainHandler.removeCallbacks(saveTicker);
        mainHandler.postDelayed(saveTicker, 10000);
    }

    public void saveSession() {
        if (app == null) return;
        final Session s = new Session();
        s.playlist = new ArrayList<>(playlist);
        s.index = index;
        s.positionMs = getPositionMs();
        s.shuffle = shuffle;
        s.repeatMode = repeatMode;
        final File file = new File(app.getFilesDir(), SESSION_FILE);
        saveExecutor.execute(() -> {
            if (s.playlist.isEmpty() || s.index < 0) {
                file.delete();
                return;
            }
            File tmp = new File(file.getPath() + ".tmp");
            try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tmp))) {
                out.writeObject(s);
            } catch (Exception e) {
                tmp.delete();
                return;
            }
            if (!tmp.renameTo(file)) {
                file.delete();
                tmp.renameTo(file);
            }
        });
    }

    private void restoreSession() {
        if (app == null || !playlist.isEmpty()) return;
        File file = new File(app.getFilesDir(), SESSION_FILE);
        if (!file.isFile()) return;
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            Object o = in.readObject();
            if (!(o instanceof Session)) return;
            Session s = (Session) o;
            if (s.playlist == null || s.playlist.isEmpty() || s.index < 0 || s.index >= s.playlist.size()) return;
            playlist = new ArrayList<>(s.playlist);
            index = s.index;
            shuffle = s.shuffle;
            repeatMode = s.repeatMode;
            playedInShuffle.clear();
            playedInShuffle.add(index);
            history.clear();
            openCurrent(Math.max(0, s.positionMs), false);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------- sleep timer, speed

    public void setSleepTimerMinutes(int minutes) {
        mainHandler.removeCallbacks(sleepTimerTask);
        if (minutes <= 0) {
            sleepTimerEndUptime = 0L;
            notifyListeners();
            return;
        }
        long delay = Math.max(1, minutes) * 60000L;
        sleepTimerEndUptime = SystemClock.uptimeMillis() + delay;
        mainHandler.postDelayed(sleepTimerTask, delay);
        notifyListeners();
    }

    public void setSleepAfterCurrent(boolean on) {
        sleepAfterCurrent = on;
        notifyListeners();
    }

    public boolean isSleepAfterCurrent() {
        return sleepAfterCurrent;
    }

    public long getSleepTimerRemainingMs() {
        if (sleepTimerEndUptime <= 0L) return 0L;
        return Math.max(0L, sleepTimerEndUptime - SystemClock.uptimeMillis());
    }

    private void cancelSleepTimerInternal() {
        mainHandler.removeCallbacks(sleepTimerTask);
        sleepTimerEndUptime = 0L;
        sleepAfterCurrent = false;
    }

    private void stopAfterCurrentTrack() {
        sleepAfterCurrent = false;
        resumePosMs = 0;
        try {
            if (mediaPlayer != null) mediaPlayer.seekTo(0);
        } catch (Exception ignored) {
        }
        abandonFocus();
        mainHandler.removeCallbacks(saveTicker);
        notifyListeners();
        saveSession();
    }

    public float getSpeed() {
        return speed;
    }

    /**
     * Sets the playback speed (0.5x..2.0x). Returns false when the device
     * rejected the speed; the previous speed is kept in that case.
     */
    public boolean setSpeed(float newSpeed) {
        if (Float.isNaN(newSpeed)) return true;
        float clamped = Math.max(0.5f, Math.min(2.0f, newSpeed));
        float previous = speed;
        speed = clamped;
        if (isPlaying() && mediaPlayer != null && prepared) {
            if (!applySpeed(mediaPlayer, clamped)) {
                speed = previous;
                speedError = true;
                return false;
            }
            appliedSpeed = clamped;
        }
        notifyListeners();
        return true;
    }

    /** Returns true once after a speed change failed; resets the flag. */
    public boolean consumeSpeedError() {
        if (!speedError) return false;
        speedError = false;
        return true;
    }

    private boolean applySpeed(MediaPlayer mp, float value) {
        if (mp == null) return false;
        try {
            mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(value));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void applySpeedIfNeeded() {
        if (mediaPlayer == null || !prepared) return;
        if (Math.abs(appliedSpeed - speed) <= 0.001f) return;
        if (applySpeed(mediaPlayer, speed)) {
            appliedSpeed = speed;
        } else {
            speed = 1.0f;
            appliedSpeed = 1.0f;
            speedError = true;
        }
    }

    // ------------------------------------------------------------- internal

    private void notifyError(Song song) {
        final Song failed = song;
        mainHandler.post(() -> {
            for (Listener listener : listeners) {
                try {
                    listener.onPlayerError(failed);
                } catch (Exception ignored) {
                }
            }
        });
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
        appliedSpeed = 1.0f;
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
