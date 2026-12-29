package io.github.ege16tan.litwave;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements PlayerController.Listener {

    private static final int SORT_TITLE = 0;
    private static final int SORT_ARTIST = 1;
    private static final int SORT_ALBUM = 2;
    private static final int SORT_DURATION = 3;
    private static final int SORT_FILENAME = 4;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<Song> allSongs = new ArrayList<>();
    private final List<Song> visibleSongs = new ArrayList<>();
    private final List<Song> queue = new ArrayList<>();
    private PlayerController controller;
    private SongAdapter adapter;
    private QueueAdapter queueAdapter;

    private EditText searchInput;
    private View emptyView;
    private ProgressBar progress;
    private TextView emptyTitle;
    private TextView emptyText;
    private LinearLayout breadcrumb;
    private TextView sortButton;
    private TextView favoritesFilter;
    private TextView shufflePlay;
    private ImageView favoritesTab;
    private ImageView queueTab;
    private ImageView settingsTab;
    private ListView list;
    private ListView queueList;
    private View miniPlayer;
    private ImageView miniArt;
    private TextView miniTitle;
    private TextView miniArtist;
    private ImageView miniPlay;
    private SeekBar miniSeek;

    private String query = "";
    private int sortMode = SORT_TITLE;
    private boolean favoritesOnly = false;
    private boolean queueTabActive = false;
    private boolean scanning = false;
    private Song miniSong;
    private boolean miniSeeking = false;
    private int pendingOpenPlayer = -1;
    private AlertDialog folderDialog;
    private Set<String> folderDraft = new HashSet<>();

    private final Runnable miniTicker = new Runnable() {
        @Override
        public void run() {
            updateMiniProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupEdgeToEdge();
        controller = PlayerController.get();
        controller.init(this);
        sortMode = Prefs.get(this).getInt(Prefs.KEY_SORT, SORT_TITLE);
        if (sortMode < SORT_TITLE || sortMode > SORT_FILENAME) sortMode = SORT_TITLE;
        setContentView(R.layout.activity_main);

        searchInput = findViewById(R.id.search_input);
        emptyView = findViewById(R.id.empty_view);
        progress = findViewById(R.id.progress);
        emptyTitle = findViewById(R.id.empty_title);
        emptyText = findViewById(R.id.empty_text);
        breadcrumb = findViewById(R.id.breadcrumb);
        sortButton = findViewById(R.id.btn_sort);
        favoritesFilter = findViewById(R.id.btn_favorites_filter);
        shufflePlay = findViewById(R.id.btn_shuffle_play);
        favoritesTab = findViewById(R.id.tab_favorites);
        queueTab = findViewById(R.id.tab_queue);
        settingsTab = findViewById(R.id.tab_settings);
        list = findViewById(R.id.song_list);
        queueList = findViewById(R.id.queue_list);
        miniPlayer = findViewById(R.id.mini_player);
        miniArt = findViewById(R.id.mini_art);
        miniTitle = findViewById(R.id.mini_title);
        miniArtist = findViewById(R.id.mini_artist);
        miniPlay = findViewById(R.id.mini_play);
        miniSeek = findViewById(R.id.mini_seek);

        View root = findViewById(R.id.main_root);
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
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
            v.setPadding(baseLeft, baseTop + top, baseRight, baseBottom + bottom);
            return insets;
        });

        adapter = new SongAdapter();
        queueAdapter = new QueueAdapter();
        list.setAdapter(adapter);
        queueList.setAdapter(queueAdapter);

        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= visibleSongs.size()) return;
            controller.setPlaylist(visibleSongs, position);
            openPlayer(true);
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= visibleSongs.size()) return true;
            showSongActions(visibleSongs.get(position));
            return true;
        });

        queueList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= queue.size()) return;
            controller.playAt(position);
            openPlayer(true);
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim();
                applyFilter();
            }
        });

        sortButton.setOnClickListener(v -> showSortMenu());
        favoritesFilter.setOnClickListener(v -> {
            favoritesOnly = !favoritesOnly;
            applyFilter();
        });
        shufflePlay.setOnClickListener(v -> playShuffled());

        favoritesTab.setOnClickListener(v -> {
            favoritesOnly = !favoritesOnly;
            if (favoritesOnly) showQueue(false);
            applyFilter();
        });
        queueTab.setOnClickListener(v -> showQueue(!queueTabActive));
        settingsTab.setOnClickListener(v -> showSettingsMenu());

        miniPlayer.setOnClickListener(v -> openPlayer(false));
        miniPlay.setOnClickListener(v -> controller.playPause());
        miniArt.setOnClickListener(v -> openPlayer(false));
        miniSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int prog, boolean fromUser) {
                if (fromUser) {
                    miniTitle.setText(formatTime(prog));
                    miniArtist.setText(formatTime(sb.getMax()));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                miniSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                miniSeeking = false;
                controller.seekTo(sb.getProgress());
                updateMiniProgress();
            }
        });

        setTabHighlight();
        updateFilterButtons();
        if (MusicLibrary.hasPermission(this)) {
            scanLibrary();
        } else {
            requestPermissions(new String[]{MusicLibrary.requiredPermission()}, 1);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        controller.addListener(this);
        handler.removeCallbacks(miniTicker);
        handler.post(miniTicker);
        syncMiniPlayer();
    }

    @Override
    protected void onStop() {
        super.onStop();
        controller.removeListener(this);
        handler.removeCallbacks(miniTicker);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (MusicLibrary.hasPermission(this)) {
            scanLibrary();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(miniTicker);
        if (folderDialog != null && folderDialog.isShowing()) {
            folderDialog.dismiss();
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            scanLibrary();
        } else {
            scanning = false;
            progress.setVisibility(View.GONE);
            emptyTitle.setText(R.string.permission_required);
            emptyText.setText(R.string.permission_required_text);
            emptyView.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onPlayerStateChanged() {
        syncMiniPlayer();
        if (queueTabActive) {
            refreshQueue();
        }
        if (pendingOpenPlayer >= 0 && controller.getCurrentSong() != null) {
            int mode = pendingOpenPlayer;
            pendingOpenPlayer = -1;
            openPlayer(mode == 1);
        }
    }

    @Override
    public void onPlayerError(Song song) {
        if (song != null) {
            Toast.makeText(this, getString(R.string.error_cannot_play, song.title), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.error_nothing_playable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (queueTabActive) {
            showQueue(false);
            return;
        }
        super.onBackPressed();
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

    // -------------------------------------------------------------- scanning

    private void scanLibrary() {
        if (scanning) return;
        scanning = true;
        progress.setVisibility(View.VISIBLE);
        emptyView.setVisibility(View.GONE);
        executor.execute(() -> {
            final List<Song> scanned = MusicLibrary.scan(getApplicationContext());
            final List<Song> filtered = MusicLibrary.filterBySelection(getApplicationContext(), scanned);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                scanning = false;
                progress.setVisibility(View.GONE);
                allSongs.clear();
                allSongs.addAll(filtered);
                applyFilter();
            });
        });
    }

    // ---------------------------------------------------------- filter / sort

    private void applyFilter() {
        visibleSongs.clear();
        String q = query.toLowerCase(Locale.ROOT);
        for (Song song : allSongs) {
            if (favoritesOnly && !Favorites.isFavorite(this, song)) continue;
            if (!q.isEmpty() && !matches(song, q)) continue;
            visibleSongs.add(song);
        }
        sortSongs(visibleSongs);
        adapter.notifyDataSetChanged();
        updateEmptyState();
        updateFilterButtons();
        if (queueTabActive) {
            setQueueVisible(false);
        }
    }

    private boolean matches(Song song, String q) {
        if (contains(song.title, q) || contains(song.artist, q) || contains(song.album, q)
                || contains(song.folderName, q)) {
            return true;
        }
        String path = song.path == null ? "" : song.path;
        int slash = path.lastIndexOf('/');
        String fileName = slash >= 0 ? path.substring(slash + 1) : path;
        return contains(fileName, q);
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    private void sortSongs(List<Song> songs) {
        final Collator collator = Collator.getInstance(Locale.getDefault());
        collator.setStrength(Collator.PRIMARY);
        Collections.sort(songs, (a, b) -> {
            int cmp;
            switch (sortMode) {
                case SORT_ARTIST:
                    cmp = collator.compare(nullToEmpty(a.artist), nullToEmpty(b.artist));
                    if (cmp == 0) cmp = collator.compare(nullToEmpty(a.album), nullToEmpty(b.album));
                    if (cmp == 0) cmp = Integer.compare(a.track, b.track);
                    if (cmp == 0) cmp = collator.compare(nullToEmpty(a.title), nullToEmpty(b.title));
                    break;
                case SORT_ALBUM:
                    cmp = collator.compare(nullToEmpty(a.album), nullToEmpty(b.album));
                    if (cmp == 0) cmp = collator.compare(nullToEmpty(a.albumArtist), nullToEmpty(b.albumArtist));
                    if (cmp == 0) cmp = compareTracks(a, b);
                    if (cmp == 0) cmp = collator.compare(nullToEmpty(a.title), nullToEmpty(b.title));
                    break;
                case SORT_DURATION:
                    cmp = Long.compare(a.durationMs, b.durationMs);
                    if (cmp == 0) cmp = collator.compare(nullToEmpty(a.title), nullToEmpty(b.title));
                    break;
                case SORT_FILENAME:
                    cmp = collator.compare(fileName(a.path), fileName(b.path));
                    break;
                default:
                    cmp = collator.compare(nullToEmpty(a.title), nullToEmpty(b.title));
                    if (cmp == 0) cmp = collator.compare(nullToEmpty(a.artist), nullToEmpty(b.artist));
                    break;
            }
            return cmp;
        });
    }

    private static int compareTracks(Song a, Song b) {
        int disc = Integer.compare(a.disc, b.disc);
        if (disc != 0) return disc;
        if (a.track > 0 && b.track > 0) return Integer.compare(a.track, b.track);
        if (a.track > 0) return -1;
        if (b.track > 0) return 1;
        return 0;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String fileName(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private void playShuffled() {
        if (visibleSongs.isEmpty()) return;
        List<Song> copy = new ArrayList<>(visibleSongs);
        Collections.shuffle(copy);
        if (!controller.isShuffle()) {
            controller.setShuffle(true);
        }
        controller.setPlaylist(copy, 0);
        openPlayer(true);
    }

    private void updateEmptyState() {
        if (scanning) {
            emptyView.setVisibility(View.GONE);
            return;
        }
        if (allSongs.isEmpty()) {
            emptyTitle.setText(R.string.library_empty);
            emptyText.setText(R.string.library_empty_text);
            emptyView.setVisibility(View.VISIBLE);
        } else if (visibleSongs.isEmpty()) {
            emptyTitle.setText(R.string.no_results);
            emptyText.setText(R.string.no_results_text);
            emptyView.setVisibility(View.VISIBLE);
        } else {
            emptyView.setVisibility(View.GONE);
        }
    }

    private void updateFilterButtons() {
        ColorStateList activeBg = ColorStateList.valueOf(0xFF3A2620);
        ColorStateList normalBg = ColorStateList.valueOf(0xFF1E1614);
        favoritesFilter.setBackgroundTintList(favoritesOnly ? activeBg : normalBg);
        favoritesFilter.setTextColor(favoritesOnly ? 0xFFF0D5B8 : 0xCCFFFFFF);
        sortButton.setText(getString(R.string.sort_label, sortName()));
        favoritesFilter.setText(favoritesOnly ? R.string.filter_favorites_on : R.string.filter_favorites);
        shufflePlay.setEnabled(!visibleSongs.isEmpty());
        shufflePlay.setAlpha(visibleSongs.isEmpty() ? 0.4f : 1f);
    }

    private String sortName() {
        switch (sortMode) {
            case SORT_ARTIST:
                return getString(R.string.sort_artist);
            case SORT_ALBUM:
                return getString(R.string.sort_album);
            case SORT_DURATION:
                return getString(R.string.sort_duration);
            case SORT_FILENAME:
                return getString(R.string.sort_filename);
            default:
                return getString(R.string.sort_title);
        }
    }

    private void showSortMenu() {
        final String[] items = {
                getString(R.string.sort_title),
                getString(R.string.sort_artist),
                getString(R.string.sort_album),
                getString(R.string.sort_duration),
                getString(R.string.sort_filename)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.sort_title_dialog)
                .setSingleChoiceItems(items, sortMode, (dialog, which) -> {
                    sortMode = which;
                    Prefs.get(this).edit().putInt(Prefs.KEY_SORT, sortMode).apply();
                    dialog.dismiss();
                    applyFilter();
                })
                .show();
    }

    // ------------------------------------------------------- tabs / settings

    private void setTabHighlight() {
        favoritesTab.setImageTintList(ColorStateList.valueOf(favoritesOnly ? 0xFFF0D5B8 : 0xB3FFFFFF));
        queueTab.setImageTintList(ColorStateList.valueOf(queueTabActive ? 0xFFF0D5B8 : 0xB3FFFFFF));
    }

    private void showQueue(boolean show) {
        queueTabActive = show;
        setQueueVisible(show);
        setTabHighlight();
    }

    private void setQueueVisible(boolean show) {
        if (show) {
            refreshQueue();
            queueList.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
            emptyView.setVisibility(View.GONE);
            sortButton.setVisibility(View.GONE);
            favoritesFilter.setVisibility(View.GONE);
            shufflePlay.setVisibility(View.GONE);
            breadcrumb.setVisibility(View.GONE);
        } else {
            queueTabActive = false;
            setTabHighlight();
            queueList.setVisibility(View.GONE);
            list.setVisibility(View.VISIBLE);
            sortButton.setVisibility(View.VISIBLE);
            favoritesFilter.setVisibility(View.VISIBLE);
            shufflePlay.setVisibility(View.VISIBLE);
            breadcrumb.setVisibility(View.VISIBLE);
            updateEmptyState();
        }
    }

    private void refreshQueue() {
        queue.clear();
        queue.addAll(controller.getPlaylist());
        queueAdapter.notifyDataSetChanged();
    }

    private void showSettingsMenu() {
        final String[] items = {
                getString(R.string.menu_folders),
                getString(R.string.menu_rescan),
                getString(R.string.menu_about)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) showFolderDialog();
                    else if (which == 1) scanLibrary();
                    else showAbout();
                })
                .show();
    }

    private void showFolderDialog() {
        final List<String> paths = MusicLibrary.folderPaths(allSongs);
        if (paths.isEmpty()) return;
        final String[] labels = new String[paths.size()];
        for (int i = 0; i < paths.size(); i++) {
            labels[i] = MusicLibrary.folderLabel(paths.get(i));
        }
        Set<String> selected = MusicLibrary.getSelectedFolders(this);
        folderDraft = selected == null ? new HashSet<>(paths) : new HashSet<>(selected);
        final boolean[] checked = new boolean[paths.size()];
        for (int i = 0; i < paths.size(); i++) {
            checked[i] = folderDraft.contains(paths.get(i));
        }
        folderDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.menu_folders)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    if (isChecked) folderDraft.add(paths.get(which));
                    else folderDraft.remove(paths.get(which));
                })
                .setPositiveButton(R.string.ok, (dialog, which) -> {
                    MusicLibrary.setSelectedFolders(this, folderDraft);
                    List<Song> filtered = MusicLibrary.filterBySelection(this, allSongs);
                    allSongs.clear();
                    allSongs.addAll(filtered);
                    applyFilter();
                })
                .setNeutralButton(R.string.folders_show_all, (dialog, which) -> {
                    MusicLibrary.setSelectedFolders(this, null);
                    scanLibrary();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showAbout() {
        String version = "0.9.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_about)
                .setMessage(getString(R.string.about_text, version))
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    // ------------------------------------------------------------- mini player

    private void openPlayer(boolean autoplay) {
        if (controller.getCurrentSong() == null) return;
        Intent intent = new Intent(this, PlayerActivity.class);
        startActivity(intent);
    }

    private void syncMiniPlayer() {
        Song song = controller.getCurrentSong();
        if (song == null) {
            miniPlayer.setVisibility(View.GONE);
            miniSong = null;
            return;
        }
        miniPlayer.setVisibility(View.VISIBLE);
        if (song != miniSong) {
            miniSong = song;
            miniTitle.setText(song.title);
            miniArtist.setText(song.artist);
            int fallback = new int[]{
                    R.drawable.bg_art_sunset, R.drawable.bg_art_ocean, R.drawable.bg_art_amber,
                    R.drawable.bg_art_violet, R.drawable.bg_art_rose, R.drawable.bg_art_forest
            }[(Math.abs(((song.album == null ? "" : song.album) + song.title).hashCode())) % 6];
            ArtworkLoader.bind(this, song, miniArt, ArtworkLoader.thumbPx(this), fallback, 0);
            miniArt.setClipToOutline(true);
        }
        miniPlay.setImageResource(controller.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        updateMiniProgress();
    }

    private void updateMiniProgress() {
        if (miniSong == null || miniSeeking) return;
        int duration = controller.getDurationMs();
        if (duration <= 0 && miniSong != null) {
            duration = (int) Math.min(Integer.MAX_VALUE, Math.max(0, miniSong.durationMs));
        }
        lateinitMax(duration);
        int position = controller.getPositionMs();
        miniSeek.setProgress(Math.max(0, Math.min(position, Math.max(1, duration))));
    }

    private void lateinitMax(int duration) {
        int max = Math.max(1, duration);
        if (miniSeek.getMax() != max) {
            miniSeek.setMax(max);
        }
    }

    private void showSongActions(final Song song) {
        final boolean fav = Favorites.isFavorite(this, song);
        final String[] items = {
                getString(fav ? R.string.remove_favorite : R.string.add_favorite),
                getString(R.string.play_next),
                getString(R.string.add_to_queue),
                getString(R.string.song_info)
        };
        new AlertDialog.Builder(this)
                .setTitle(song.title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        Favorites.toggle(this, song);
                        applyFilter();
                    } else if (which == 1) {
                        controller.addToQueue(song, true);
                        Toast.makeText(this, R.string.queue_added_next, Toast.LENGTH_SHORT).show();
                    } else if (which == 2) {
                        controller.addToQueue(song, false);
                        Toast.makeText(this, R.string.queue_added, Toast.LENGTH_SHORT).show();
                    } else {
                        showSongInfo(song);
                    }
                })
                .show();
    }

    private void showSongInfo(Song song) {
        StringBuilder sb = new StringBuilder();
        appendInfo(sb, R.string.info_artist, song.artist);
        appendInfo(sb, R.string.info_album, song.album);
        if (song.year > 0) appendInfo(sb, R.string.info_year, String.valueOf(song.year));
        if (song.genre != null && !song.genre.isEmpty()) appendInfo(sb, R.string.info_genre, song.genre);
        appendInfo(sb, R.string.info_duration, formatTime((int) Math.min(Integer.MAX_VALUE, song.durationMs)));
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

    private static String formatTime(int ms) {
        if (ms < 0) ms = 0;
        int s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---------------------------------------------------------------- adapters

    private final class SongAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visibleSongs.size();
        }

        @Override
        public Object getItem(int position) {
            return visibleSongs.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_row, parent, false);
            }
            Song song = visibleSongs.get(position);
            TextView title = row.findViewById(R.id.row_title);
            TextView subtitle = row.findViewById(R.id.row_subtitle);
            TextView folder = row.findViewById(R.id.row_folder);
            ImageView art = row.findViewById(R.id.row_art);
            ImageView star = row.findViewById(R.id.row_favorite);
            View indicator = row.findViewById(R.id.row_playing);

            title.setText(song.title);
            subtitle.setText(getString(R.string.row_subtitle, song.artist, formatTime((int) Math.min(Integer.MAX_VALUE, song.durationMs))));
            if (song.folderName != null && !song.folderName.isEmpty()
                    && song.folderName.equals(MusicLibrary.folderLabel(song.folderPath))) {
                folder.setText(song.folderName);
                folder.setVisibility(View.VISIBLE);
            } else {
                folder.setVisibility(View.GONE);
            }
            star.setVisibility(Favorites.isFavorite(MainActivity.this, song) ? View.VISIBLE : View.GONE);
            Song current = controller.getCurrentSong();
            boolean isCurrent = current != null && current.path != null && current.path.equals(song.path);
            indicator.setVisibility(isCurrent ? View.VISIBLE : View.INVISIBLE);
            title.setTypeface(Typeface.create("sans-serif", isCurrent ? Typeface.BOLD : Typeface.NORMAL));
            indicator.setImageTintList(ColorStateList.valueOf(0xFFF0D5B8));
            indicator.setImageResource(controller.isPlaying() && isCurrent ? R.drawable.ic_pause : R.drawable.ic_play);

            int fallback = new int[]{
                    R.drawable.bg_art_sunset, R.drawable.bg_art_ocean, R.drawable.bg_art_amber,
                    R.drawable.bg_art_violet, R.drawable.bg_art_rose, R.drawable.bg_art_forest
            }[(Math.abs(((song.album == null ? "" : song.album) + song.title).hashCode())) % 6];
            ArtworkLoader.bind(MainActivity.this, song, art, ArtworkLoader.thumbPx(MainActivity.this), fallback, 0);
            art.setClipToOutline(true);
            return row;
        }
    }

    private final class QueueAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return queue.size();
        }

        @Override
        public Object getItem(int position) {
            return queue.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_queue, parent, false);
            }
            Song song = queue.get(position);
            TextView indexView = row.findViewById(R.id.queue_index);
            TextView title = row.findViewById(R.id.queue_title);
            TextView subtitle = row.findViewById(R.id.queue_subtitle);
            ImageView art = row.findViewById(R.id.queue_art);
            ImageView remove = row.findViewById(R.id.queue_remove);

            boolean isCurrent = position == controller.getIndex();
            indexView.setText(isCurrent ? "\u25B6" : String.valueOf(position + 1));
            indexView.setTextColor(isCurrent ? 0xFFF0D5B8 : 0x99FFFFFF);
            title.setText(song.title);
            title.setTypeface(Typeface.create("sans-serif", isCurrent ? Typeface.BOLD : Typeface.NORMAL));
            subtitle.setText(song.artist);
            int fallback = new int[]{
                    R.drawable.bg_art_sunset, R.drawable.bg_art_ocean, R.drawable.bg_art_amber,
                    R.drawable.bg_art_violet, R.drawable.bg_art_rose, R.drawable.bg_art_forest
            }[(Math.abs(((song.album == null ? "" : song.album) + song.title).hashCode())) % 6];
            ArtworkLoader.bind(MainActivity.this, song, art, ArtworkLoader.thumbPx(MainActivity.this), fallback, 0);
            art.setClipToOutline(true);
            final int pos = position;
            remove.setOnClickListener(v -> controller.removeAt(pos));
            return row;
        }
    }
}
