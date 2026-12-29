package io.github.ege16tan.litwave;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Foreground service: keeps playback alive in the background, shows the
 * media notification and connects the lock screen / headset buttons.
 */
public class PlaybackService extends Service implements PlayerController.Listener {

    public static final String ACTION_TOGGLE = "io.github.ege16tan.litwave.action.TOGGLE";
    public static final String ACTION_NEXT = "io.github.ege16tan.litwave.action.NEXT";
    public static final String ACTION_PREV = "io.github.ege16tan.litwave.action.PREV";

    private static final String CHANNEL_ID = "litwave_playback";
    private static final int NOTIFICATION_ID = 7;

    private PlayerController player;
    private MediaSession session;
    private NotificationManager notificationManager;
    private Bitmap artBitmap;
    private String artKey = "";
    private boolean foregroundStarted = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();
        player = PlayerController.get();
        player.init(this);
        player.addListener(this);
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        createChannel();

        session = new MediaSession(this, "Litwave");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override
            public void onPlay() {
                player.play();
            }

            @Override
            public void onPause() {
                player.pause();
            }

            @Override
            public void onSkipToNext() {
                player.next();
            }

            @Override
            public void onSkipToPrevious() {
                player.previous();
            }

            @Override
            public void onSeekTo(long pos) {
                player.seekTo((int) pos);
            }

            @Override
            public void onStop() {
                player.pause();
            }
        });
        Intent open = new Intent(this, PlayerActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        session.setSessionActivity(PendingIntent.getActivity(this, 1, open, pendingFlags()));
        session.setActive(true);
        update();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case ACTION_TOGGLE:
                    player.playPause();
                    break;
                case ACTION_NEXT:
                    player.next();
                    break;
                case ACTION_PREV:
                    player.previous();
                    break;
                default:
                    break;
            }
        }
        update();
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        player.saveSession();
        if (!player.isPlaying()) {
            stopForeground(true);
            foregroundStarted = false;
            stopSelf();
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        player.removeListener(this);
        if (!player.isPlaying()) {
            player.stopPlayback();
        }
        if (session != null) {
            session.setActive(false);
            session.release();
            session = null;
        }
        foregroundStarted = false;
        super.onDestroy();
    }

    @Override
    public void onPlayerStateChanged() {
        update();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }

    private void update() {
        Song song = player.getCurrentSong();
        if (song == null) {
            if (foregroundStarted) {
                stopForeground(true);
                foregroundStarted = false;
            }
            stopSelf();
            return;
        }
        final String metaKey = song.path + "|" + song.title;
        if (!metaKey.equals(artKey)) {
            artKey = metaKey;
            artBitmap = null;
            final Song requested = song;
            new Thread(() -> {
                final Bitmap loaded = ArtworkLoader.loadBitmap(getApplicationContext(), requested, 512);
                mainHandler.post(() -> {
                    Song current = player.getCurrentSong();
                    if (current != null && requested.path != null && requested.path.equals(current.path)
                            && metaKey.equals(artKey)) {
                        artBitmap = loaded;
                        publish(current);
                    }
                });
            }).start();
        }
        publish(song);
    }

    private void publish(Song song) {
        if (song == null || session == null) return;
        boolean playing = player.isPlaying();
        int duration = player.getDurationMs();
        int position = player.getPositionMs();

        MediaMetadata.Builder md = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, song.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, song.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, song.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, Math.max(0, duration));
        if (artBitmap != null) {
            md.putBitmap(MediaMetadata.METADATA_KEY_ART, artBitmap);
            md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artBitmap);
        }
        session.setMetadata(md.build());

        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
        int state = playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(state, Math.max(0, position), playing ? 1f : 0f, SystemClock.elapsedRealtime())
                .build());

        Intent open = new Intent(this, PlayerActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_music_note)
                .setContentTitle(song.title)
                .setContentText(song.artist)
                .setContentIntent(PendingIntent.getActivity(this, 1, open, pendingFlags()))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setOngoing(playing)
                .addAction(notifAction(R.drawable.ic_skip_previous, R.string.cd_previous, ACTION_PREV))
                .addAction(playing
                        ? notifAction(R.drawable.ic_pause, R.string.cd_pause, ACTION_TOGGLE)
                        : notifAction(R.drawable.ic_play, R.string.cd_play, ACTION_TOGGLE))
                .addAction(notifAction(R.drawable.ic_skip_next, R.string.cd_next, ACTION_NEXT))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        if (artBitmap != null) {
            builder.setLargeIcon(artBitmap);
        }
        Notification notification = builder.build();

        if (!foregroundStarted) {
            startForeground(NOTIFICATION_ID, notification);
            foregroundStarted = true;
        } else if (notificationManager != null) {
            notificationManager.notify(NOTIFICATION_ID, notification);
        }
    }

    private Notification.Action notifAction(int iconRes, int titleRes, String action) {
        Intent intent = new Intent(this, PlaybackService.class).setAction(action);
        PendingIntent pi = PendingIntent.getService(this, action.hashCode(), intent, pendingFlags());
        return new Notification.Action.Builder(Icon.createWithResource(this, iconRes), getString(titleRes), pi).build();
    }

    private static int pendingFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    }
}
