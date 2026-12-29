package io.github.ege16tan.litwave;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lists named playlists and lets the user create, delete, fill and play them.
 * The activity is declared in AndroidManifest.xml by the integrator; it is not exported.
 */
public class PlaylistsActivity extends Activity {

    private static final int PERMISSION_REQUEST = 300;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Song> allSongs = new ArrayList<>();
    private final List<Song> detailSongs = new ArrayList<>();

    private TextView titleView;
    private TextView subtitleView;
    private ScrollView scroll;
    private LinearLayout listContainer;
    private View emptyView;
    private TextView emptyText;
    private TextView emptyAction;
    private TextView loadingView;
    private View newButton;
    private View playButton;
    private View addSongsButton;

    private boolean detailMode = false;
    private String currentPlaylist = null;
    private boolean scanDone = false;
    private boolean scanning = false;
    private boolean destroyed = false;
    private boolean permissionDeniedPermanently = false;
    private int loadToken = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupEdgeToEdge();
        PlayerController.get().init(this);
        setContentView(R.layout.activity_playlists);

        titleView = findViewById(R.id.playlists_title);
        subtitleView = findViewById(R.id.playlists_subtitle);
        scroll = findViewById(R.id.playlists_scroll);
        listContainer = findViewById(R.id.playlists_list);
        emptyView = findViewById(R.id.playlists_empty);
        emptyText = findViewById(R.id.playlists_empty_text);
        emptyAction = findViewById(R.id.playlists_empty_action);
        loadingView = findViewById(R.id.playlists_loading);
        newButton = findViewById(R.id.playlists_new_button);
        playButton = findViewById(R.id.playlists_play_button);
        addSongsButton = findViewById(R.id.playlists_add_songs_button);

        View root = findViewById(R.id.playlists_root);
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

        findViewById(R.id.playlists_back).setOnClickListener(v -> handleBack());
        newButton.setOnClickListener(v -> showNewPlaylistDialog());
        playButton.setOnClickListener(v -> playCurrentPlaylist());
        addSongsButton.setOnClickListener(v -> showAddSongsDialog());

        showList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (detailMode && currentPlaylist != null) {
            if (!MusicLibrary.hasPermission(this)) {
                showPermissionState();
            } else {
                permissionDeniedPermanently = false;
                if (scanDone) {
                    resolveDetail();
                    renderDetail();
                } else if (!scanning) {
                    loadDetail(currentPlaylist);
                }
            }
        } else {
            showList();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        loadToken++;
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (detailMode) {
            showList();
        } else {
            finish();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_REQUEST) return;
        if (MusicLibrary.hasPermission(this)) {
            permissionDeniedPermanently = false;
        } else {
            permissionDeniedPermanently = !shouldShowRequestPermissionRationale(MusicLibrary.requiredPermission());
        }
        if (detailMode && currentPlaylist != null) {
            scanDone = false;
            loadDetail(currentPlaylist);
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

    // ------------------------------------------------------------------ list

    private void showList() {
        detailMode = false;
        currentPlaylist = null;
        scanDone = false;
        scanning = false;
        detailSongs.clear();
        loadToken++;

        titleView.setText(R.string.playlists_title);
        newButton.setVisibility(View.VISIBLE);
        playButton.setVisibility(View.GONE);
        addSongsButton.setVisibility(View.GONE);
        loadingView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
        scroll.setVisibility(View.VISIBLE);
        listContainer.setVisibility(View.VISIBLE);
        listContainer.removeAllViews();

        List<PlaylistStore.Playlist> playlists = PlaylistStore.list(this);
        subtitleView.setText(getResources().getQuantityString(R.plurals.playlists_total, playlists.size(), playlists.size()));

        if (playlists.isEmpty()) {
            listContainer.setVisibility(View.GONE);
            showEmptyState(getString(R.string.playlists_empty), null, null);
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (PlaylistStore.Playlist playlist : playlists) {
            View row = inflater.inflate(R.layout.item_playlist, listContainer, false);
            TextView name = row.findViewById(R.id.playlist_row_name);
            TextView count = row.findViewById(R.id.playlist_row_count);
            ImageView delete = row.findViewById(R.id.playlist_row_delete);
            name.setText(playlist.name);
            count.setText(getString(R.string.playlists_count, playlist.size()));
            row.setOnClickListener(v -> openPlaylist(playlist.name));
            delete.setOnClickListener(v -> confirmDelete(playlist.name));
            listContainer.addView(row);
        }
    }

    private void confirmDelete(final String name) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.playlists_delete_title)
                .setMessage(getString(R.string.playlists_delete_message, name))
                .setPositiveButton(R.string.playlists_delete, (d, which) -> {
                    PlaylistStore.delete(PlaylistsActivity.this, name);
                    Toast.makeText(PlaylistsActivity.this, R.string.playlists_deleted, Toast.LENGTH_SHORT).show();
                    showList();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showNewPlaylistDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setHint(R.string.playlists_name_hint);
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFF9E9E9E);

        int pad = dp(20);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(pad, dp(8), pad, 0);
        wrap.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.playlists_new_title)
                .setView(wrap)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(PlaylistsActivity.this, R.string.playlists_name_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            if (PlaylistStore.exists(PlaylistsActivity.this, name)) {
                Toast.makeText(PlaylistsActivity.this, R.string.playlists_name_exists, Toast.LENGTH_SHORT).show();
                return;
            }
            if (PlaylistStore.create(PlaylistsActivity.this, name)) {
                dialog.dismiss();
                Toast.makeText(PlaylistsActivity.this, getString(R.string.playlists_created, name), Toast.LENGTH_SHORT).show();
                showList();
            } else {
                Toast.makeText(PlaylistsActivity.this, R.string.playlists_create_error, Toast.LENGTH_SHORT).show();
            }
        }));
        try {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        } catch (Exception ignored) {
        }
        dialog.show();
    }

    // ---------------------------------------------------------------- detail

    private void openPlaylist(String name) {
        detailMode = true;
        currentPlaylist = name;
        scanDone = false;
        loadDetail(name);
    }

    private void loadDetail(final String name) {
        final int token = ++loadToken;
        scanning = true;
        scanDone = false;
        detailSongs.clear();

        titleView.setText(name);
        subtitleView.setText(getString(R.string.playlists_count, PlaylistStore.songCount(this, name)));
        newButton.setVisibility(View.GONE);
        playButton.setVisibility(View.VISIBLE);
        addSongsButton.setVisibility(View.VISIBLE);
        playButton.setAlpha(0.4f);
        playButton.setEnabled(false);
        emptyView.setVisibility(View.GONE);
        scroll.setVisibility(View.GONE);
        listContainer.setVisibility(View.GONE);
        listContainer.removeAllViews();

        if (!MusicLibrary.hasPermission(this)) {
            scanning = false;
            showPermissionState();
            return;
        }

        loadingView.setVisibility(View.VISIBLE);
        new Thread(() -> {
            final List<Song> result = MusicLibrary.scan(getApplicationContext());
            main.post(() -> {
                if (destroyed || isFinishing() || token != loadToken || !detailMode) return;
                scanDone = true;
                scanning = false;
                allSongs.clear();
                allSongs.addAll(result);
                resolveDetail();
                renderDetail();
            });
        }, "litwave-playlist-scan").start();
    }

    private void resolveDetail() {
        detailSongs.clear();
        if (currentPlaylist == null) return;
        List<String> paths = PlaylistStore.songPaths(this, currentPlaylist);
        Map<String, Song> byPath = new HashMap<>();
        for (Song song : allSongs) {
            if (song != null && song.path != null) {
                byPath.put(song.path, song);
            }
        }
        for (String path : paths) {
            Song song = byPath.get(path);
            if (song != null) {
                detailSongs.add(song);
            }
        }
    }

    private void renderDetail() {
        if (!detailMode || currentPlaylist == null) return;

        titleView.setText(currentPlaylist);
        subtitleView.setText(getString(R.string.playlists_count, PlaylistStore.songCount(this, currentPlaylist)));
        newButton.setVisibility(View.GONE);
        playButton.setVisibility(View.VISIBLE);
        addSongsButton.setVisibility(View.VISIBLE);

        if (!MusicLibrary.hasPermission(this)) {
            showPermissionState();
            return;
        }

        playButton.setEnabled(!detailSongs.isEmpty());
        playButton.setAlpha(detailSongs.isEmpty() ? 0.4f : 1f);
        if (detailSongs.isEmpty()) {
            boolean reallyEmpty = PlaylistStore.songCount(this, currentPlaylist) == 0;
            String message = getString(reallyEmpty ? R.string.playlists_detail_empty : R.string.playlists_no_matching);
            showEmptyState(message, getString(R.string.playlists_add_songs), v -> showAddSongsDialog());
            return;
        }

        emptyView.setVisibility(View.GONE);
        loadingView.setVisibility(View.GONE);
        scroll.setVisibility(View.VISIBLE);
        listContainer.setVisibility(View.VISIBLE);
        listContainer.removeAllViews();

        LayoutInflater inflater = LayoutInflater.from(this);
        int thumbPx = ArtworkLoader.thumbPx(this);
        int padPx = dp(12);
        for (int i = 0; i < detailSongs.size(); i++) {
            final int index = i;
            final Song song = detailSongs.get(i);
            View row = inflater.inflate(R.layout.item_playlist_song, listContainer, false);
            ImageView art = row.findViewById(R.id.playlist_song_art);
            TextView title = row.findViewById(R.id.playlist_song_title);
            TextView artist = row.findViewById(R.id.playlist_song_artist);
            ImageView remove = row.findViewById(R.id.playlist_song_remove);
            title.setText(song.title);
            artist.setText(song.artist);
            ArtworkLoader.bind(this, song, art, thumbPx, R.drawable.bg_tile_gray, padPx);
            row.setOnClickListener(v -> playFrom(index));
            remove.setOnClickListener(v -> {
                if (currentPlaylist == null) return;
                PlaylistStore.removeSong(PlaylistsActivity.this, currentPlaylist, song.path);
                Toast.makeText(PlaylistsActivity.this, R.string.playlists_song_removed, Toast.LENGTH_SHORT).show();
                resolveDetail();
                renderDetail();
            });
            listContainer.addView(row);
        }
    }

    private void playCurrentPlaylist() {
        if (!scanDone) {
            Toast.makeText(this, R.string.playlists_loading, Toast.LENGTH_SHORT).show();
            return;
        }
        if (detailSongs.isEmpty()) {
            Toast.makeText(this, R.string.playlists_nothing_to_play, Toast.LENGTH_SHORT).show();
            return;
        }
        playFrom(0);
    }

    private void playFrom(int index) {
        if (detailSongs.isEmpty()) return;
        int start = Math.max(0, Math.min(index, detailSongs.size() - 1));
        PlayerController.get().init(this);
        PlayerController.get().setPlaylist(new ArrayList<>(detailSongs), start);
        startActivity(new Intent(this, PlayerActivity.class));
    }

    private void showAddSongsDialog() {
        if (currentPlaylist == null) return;
        if (!MusicLibrary.hasPermission(this)) {
            requestPermission();
            return;
        }
        if (!scanDone) {
            Toast.makeText(this, R.string.playlists_loading, Toast.LENGTH_SHORT).show();
            return;
        }
        if (allSongs.isEmpty()) {
            Toast.makeText(this, R.string.playlists_no_music, Toast.LENGTH_SHORT).show();
            return;
        }

        Set<String> existing = new HashSet<>(PlaylistStore.songPaths(this, currentPlaylist));
        final List<Song> songs = new ArrayList<>();
        for (Song song : allSongs) {
            if (song != null && song.path != null && !existing.contains(song.path)) {
                songs.add(song);
            }
        }
        if (songs.isEmpty()) {
            Toast.makeText(this, R.string.playlists_all_added, Toast.LENGTH_SHORT).show();
            return;
        }
        final boolean[] checked = new boolean[songs.size()];
        String[] labels = new String[songs.size()];
        for (int i = 0; i < songs.size(); i++) {
            Song song = songs.get(i);
            labels[i] = song.title + " — " + song.artist;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.playlists_add_songs_title)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.ok, (d, which) -> {
                    if (currentPlaylist == null) return;
                    List<String> selected = new ArrayList<>();
                    for (int i = 0; i < songs.size(); i++) {
                        if (checked[i]) selected.add(songs.get(i).path);
                    }
                    if (selected.isEmpty()) return;
                    int added = PlaylistStore.addSongs(PlaylistsActivity.this, currentPlaylist, selected);
                    if (added > 0) {
                        Toast.makeText(PlaylistsActivity.this, getString(R.string.playlists_added, added), Toast.LENGTH_SHORT).show();
                    }
                    resolveDetail();
                    renderDetail();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // --------------------------------------------------------------- helpers

    private void requestPermission() {
        requestPermissions(new String[]{MusicLibrary.requiredPermission()}, PERMISSION_REQUEST);
    }

    private void showPermissionState() {
        playButton.setEnabled(false);
        playButton.setAlpha(0.4f);
        if (permissionDeniedPermanently) {
            showEmptyState(getString(R.string.playlists_permission_denied),
                    getString(R.string.playlists_open_settings), v -> openAppSettings());
        } else {
            showEmptyState(getString(R.string.playlists_permission),
                    getString(R.string.playlists_permission_action), v -> requestPermission());
        }
    }

    private void openAppSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void showEmptyState(String message, String actionText, View.OnClickListener action) {
        scroll.setVisibility(View.GONE);
        listContainer.setVisibility(View.GONE);
        loadingView.setVisibility(View.GONE);
        emptyText.setText(message);
        if (actionText == null || action == null) {
            emptyAction.setVisibility(View.GONE);
            emptyAction.setOnClickListener(null);
        } else {
            emptyAction.setVisibility(View.VISIBLE);
            emptyAction.setText(actionText);
            emptyAction.setOnClickListener(action);
        }
        emptyView.setVisibility(View.VISIBLE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
