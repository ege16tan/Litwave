package io.github.ege16tan.litwave;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int PERMISSION_REQUEST = 100;
    private static final int TAB_TITLES = 0;
    private static final int TAB_ALBUMS = 1;
    private static final int TAB_FOLDERS = 2;

    private static final int[] ART_BACKGROUNDS = {
            R.drawable.bg_art_sunset,
            R.drawable.bg_art_ocean,
            R.drawable.bg_art_amber,
            R.drawable.bg_art_violet,
            R.drawable.bg_art_rose,
            R.drawable.bg_art_forest
    };

    private static final class Row {
        final String title;
        final String subtitle;
        final int artRes;
        final Song song;
        final String folderPath;
        final List<Song> playlist;
        final int playlistIndex;

        Row(String title, String subtitle, int artRes, Song song, String folderPath,
            List<Song> playlist, int playlistIndex) {
            this.title = title;
            this.subtitle = subtitle;
            this.artRes = artRes;
            this.song = song;
            this.folderPath = folderPath;
            this.playlist = playlist;
            this.playlistIndex = playlistIndex;
        }
    }

    private TextView[] tabs;
    private TextView breadcrumb;
    private LinearLayout listContainer;
    private ScrollView scrollList;
    private LinearLayout emptyState;
    private TextView emptyText;
    private TextView emptyAction;
    private TextView miniTitle;
    private TextView miniArtist;
    private ImageView miniArt;
    private ImageView playButton;

    private PlayerController player;
    private PlayerController.Listener playerListener;

    private final List<Song> allSongs = new ArrayList<>();
    private List<Song> songs = new ArrayList<>();
    private List<Row> albumRows = new ArrayList<>();
    private List<Row> folderRows = new ArrayList<>();

    private int currentTab = TAB_TITLES;
    private boolean libraryLoaded = false;
    private boolean permissionDeniedPermanently = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupEdgeToEdge();
        setContentView(R.layout.activity_main);

        tabs = new TextView[]{
                findViewById(R.id.tab_titles),
                findViewById(R.id.tab_albums),
                findViewById(R.id.tab_folders)
        };
        breadcrumb = findViewById(R.id.breadcrumb_current);
        listContainer = findViewById(R.id.list_container);
        scrollList = findViewById(R.id.scroll_list);
        emptyState = findViewById(R.id.empty_state);
        emptyText = findViewById(R.id.empty_text);
        emptyAction = findViewById(R.id.empty_action);
        miniTitle = findViewById(R.id.mini_title);
        miniArtist = findViewById(R.id.mini_artist);
        miniArt = findViewById(R.id.mini_art);
        playButton = findViewById(R.id.btn_play);

        player = PlayerController.get();
        playerListener = this::updateMiniPlayer;

        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            tabs[i].setOnClickListener(v -> selectTab(index));
        }

        View root = findViewById(R.id.root);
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

        findViewById(R.id.btn_menu).setOnClickListener(v -> showFolderPicker());
        findViewById(R.id.mini_player).setOnClickListener(v -> {
            if (player.getCurrentSong() != null) {
                startActivity(new Intent(this, PlayerActivity.class));
            }
        });
        playButton.setOnClickListener(v -> {
            if (player.getCurrentSong() == null) {
                if (!songs.isEmpty()) {
                    player.setPlaylist(songs, 0);
                }
            } else {
                player.playPause();
            }
        });
        findViewById(R.id.btn_prev).setOnClickListener(v -> player.previous());
        findViewById(R.id.btn_next).setOnClickListener(v -> player.next());

        if (MusicLibrary.hasPermission(this)) {
            loadLibrary();
        } else {
            selectTab(TAB_TITLES);
            updateMiniPlayer();
            requestPermission();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        player.addListener(playerListener);
        updateMiniPlayer();
    }

    @Override
    protected void onStop() {
        super.onStop();
        player.removeListener(playerListener);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (MusicLibrary.hasPermission(this) && !libraryLoaded) {
            permissionDeniedPermanently = false;
            loadLibrary();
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

    private void requestPermission() {
        requestPermissions(new String[]{MusicLibrary.requiredPermission()}, PERMISSION_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_REQUEST) return;
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            permissionDeniedPermanently = false;
            loadLibrary();
        } else {
            permissionDeniedPermanently =
                    !shouldShowRequestPermissionRationale(MusicLibrary.requiredPermission());
            if (MusicLibrary.hasPermission(this)) {
                loadLibrary();
            } else {
                showCurrentList();
            }
        }
    }

    private void loadLibrary() {
        allSongs.clear();
        allSongs.addAll(MusicLibrary.scan(this));
        libraryLoaded = true;
        rebuildLists();
    }

    private void rebuildLists() {
        songs = MusicLibrary.filterBySelection(this, allSongs);
        albumRows = buildAlbumRows();
        folderRows = buildFolderRows();
        selectTab(currentTab);
    }

    private List<Row> buildTitleRows() {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < songs.size(); i++) {
            Song s = songs.get(i);
            String subtitle = s.artist + " · " + formatDuration(s.durationMs);
            rows.add(new Row(s.title, subtitle, artFor(s.album + s.title), s, null, songs, i));
        }
        return rows;
    }

    private List<Row> buildAlbumRows() {
        Map<String, List<Song>> byAlbum = new LinkedHashMap<>();
        for (Song s : songs) {
            List<Song> list = byAlbum.get(s.album);
            if (list == null) {
                list = new ArrayList<>();
                byAlbum.put(s.album, list);
            }
            list.add(s);
        }
        List<String> names = new ArrayList<>(byAlbum.keySet());
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        List<Row> rows = new ArrayList<>();
        for (String name : names) {
            List<Song> list = byAlbum.get(name);
            rows.add(new Row(name, getString(R.string.count_titles, list.size()),
                    artFor(name), null, null, list, 0));
        }
        return rows;
    }

    private List<Row> buildFolderRows() {
        Map<String, List<Song>> byFolder = new LinkedHashMap<>();
        for (Song s : songs) {
            List<Song> list = byFolder.get(s.folderPath);
            if (list == null) {
                list = new ArrayList<>();
                byFolder.put(s.folderPath, list);
            }
            list.add(s);
        }
        List<String> paths = new ArrayList<>(byFolder.keySet());
        Collections.sort(paths, (a, b) -> MusicLibrary.folderLabel(a)
                .compareToIgnoreCase(MusicLibrary.folderLabel(b)));
        List<Row> rows = new ArrayList<>();
        for (String path : paths) {
            List<Song> list = byFolder.get(path);
            rows.add(new Row(MusicLibrary.folderLabel(path),
                    getString(R.string.count_titles, list.size()),
                    R.drawable.bg_tile_gray, null, path, null, 0));
        }
        return rows;
    }

    private void selectTab(int tab) {
        currentTab = tab;
        for (int i = 0; i < tabs.length; i++) {
            TextView t = tabs[i];
            if (i == tab) {
                t.setTextSize(26f);
                t.setTextColor(getColor(R.color.accent));
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            } else {
                t.setTextSize(16f);
                t.setTextColor(getColor(R.color.text_tab_inactive));
                t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            }
        }
        if (breadcrumb != null) {
            if (tab == TAB_ALBUMS) {
                breadcrumb.setText(R.string.tab_albums);
            } else if (tab == TAB_FOLDERS) {
                breadcrumb.setText(R.string.tab_folders);
            } else {
                breadcrumb.setText(R.string.breadcrumb_current);
            }
        }
        showCurrentList();
    }

    private void showCurrentList() {
        if (!MusicLibrary.hasPermission(this)) {
            if (permissionDeniedPermanently) {
                showEmpty(getString(R.string.empty_permission_denied),
                        getString(R.string.action_settings), v -> openAppSettings());
            } else {
                showEmpty(getString(R.string.empty_permission),
                        getString(R.string.action_grant), v -> requestPermission());
            }
            return;
        }

        List<Row> rows;
        if (currentTab == TAB_ALBUMS) {
            rows = albumRows;
        } else if (currentTab == TAB_FOLDERS) {
            rows = folderRows;
        } else {
            rows = buildTitleRows();
        }

        if (rows.isEmpty()) {
            if (allSongs.isEmpty()) {
                showEmpty(getString(R.string.empty_no_music),
                        getString(R.string.action_rescan), v -> loadLibrary());
            } else {
                Set<String> selected = MusicLibrary.getSelectedFolders(this);
                if (selected != null) {
                    String message;
                    if (currentTab == TAB_ALBUMS) {
                        message = getString(R.string.empty_no_albums);
                    } else if (currentTab == TAB_FOLDERS) {
                        message = getString(R.string.empty_no_folders);
                    } else {
                        message = getString(R.string.empty_no_titles);
                    }
                    showEmpty(message, getString(R.string.action_select_all_folders), v -> {
                        MusicLibrary.setSelectedFolders(this, null);
                        rebuildLists();
                    });
                } else {
                    showEmpty(getString(R.string.empty_no_titles),
                            getString(R.string.action_select_folders), v -> showFolderPicker());
                }
            }
            return;
        }

        scrollList.setVisibility(View.VISIBLE);
        emptyState.setVisibility(View.GONE);
        listContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Row item : rows) {
            View row = inflater.inflate(R.layout.item_row, listContainer, false);
            ImageView art = row.findViewById(R.id.row_art);
            TextView title = row.findViewById(R.id.row_title);
            TextView subtitle = row.findViewById(R.id.row_subtitle);
            art.setBackgroundResource(item.artRes);
            title.setText(item.title);
            subtitle.setText(item.subtitle);
            row.setOnClickListener(v -> onRowClick(item));
            listContainer.addView(row);
        }
    }

    private void showEmpty(String message, String actionText, View.OnClickListener action) {
        scrollList.setVisibility(View.GONE);
        emptyState.setVisibility(View.VISIBLE);
        emptyText.setText(message);
        if (actionText == null || action == null) {
            emptyAction.setVisibility(View.GONE);
        } else {
            emptyAction.setVisibility(View.VISIBLE);
            emptyAction.setText(actionText);
            emptyAction.setOnClickListener(action);
        }
    }

    private void onRowClick(Row row) {
        if (row.folderPath != null) {
            MusicLibrary.setSelectedFolders(this, Collections.singleton(row.folderPath));
            rebuildLists();
            selectTab(TAB_TITLES);
            return;
        }
        if (row.playlist != null && !row.playlist.isEmpty()) {
            player.setPlaylist(row.playlist, row.playlistIndex);
            startActivity(new Intent(this, PlayerActivity.class));
        }
    }

    private void showFolderPicker() {
        if (!MusicLibrary.hasPermission(this)) {
            requestPermission();
            return;
        }
        List<String> paths = MusicLibrary.folderPaths(allSongs);
        if (paths.isEmpty()) {
            Toast.makeText(this, R.string.no_folders, Toast.LENGTH_SHORT).show();
            return;
        }
        Set<String> stored = MusicLibrary.getSelectedFolders(this);
        final boolean[] checked = new boolean[paths.size()];
        String[] labels = new String[paths.size()];
        for (int i = 0; i < paths.size(); i++) {
            checked[i] = stored == null || stored.contains(paths.get(i));
            labels[i] = friendlyPath(paths.get(i));
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.scan_folders_title)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.ok, (d, which) -> {
                    boolean all = true;
                    Set<String> selected = new HashSet<>();
                    for (int i = 0; i < paths.size(); i++) {
                        if (checked[i]) {
                            selected.add(paths.get(i));
                        } else {
                            all = false;
                        }
                    }
                    MusicLibrary.setSelectedFolders(this, all ? null : selected);
                    rebuildLists();
                })
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.select_all, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener(v -> {
                    for (int i = 0; i < checked.length; i++) {
                        checked[i] = true;
                        dialog.getListView().setItemChecked(i, true);
                    }
                }));
        dialog.show();
    }

    private String friendlyPath(String path) {
        String internal = "/storage/emulated/0/";
        if (path.startsWith(internal)) {
            return getString(R.string.breadcrumb_storage) + "/" + path.substring(internal.length());
        }
        return path;
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void updateMiniPlayer() {
        Song song = player == null ? null : player.getCurrentSong();
        if (song == null) {
            miniTitle.setText(R.string.mini_idle_title);
            miniArtist.setText(R.string.mini_idle_artist);
            miniArt.setBackgroundResource(R.drawable.bg_art_sunset);
        } else {
            miniTitle.setText(song.title);
            miniArtist.setText(song.artist);
            miniArt.setBackgroundResource(artFor(song.album + song.title));
        }
        updatePlayButton();
    }

    private void updatePlayButton() {
        boolean playing = player != null && player.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        playButton.setContentDescription(getString(playing ? R.string.cd_pause : R.string.cd_play));
    }

    private int artFor(String key) {
        if (key == null) return ART_BACKGROUNDS[0];
        int index = (key.hashCode() & 0x7fffffff) % ART_BACKGROUNDS.length;
        return ART_BACKGROUNDS[index];
    }

    private String formatDuration(long durationMs) {
        long totalSec = Math.max(0L, durationMs / 1000L);
        return String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L);
    }
}
