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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int PERMISSION_REQUEST = 100;
    private static final long SEARCH_DEBOUNCE_MS = 120;
    private static final int TAB_TITLES = 0;
    private static final int TAB_ALBUMS = 1;
    private static final int TAB_FOLDERS = 2;
    private static final int SORT_NAME = 0;
    private static final int SORT_ARTIST = 1;
    private static final int SORT_ALBUM = 2;
    private static final int SORT_DURATION = 3;
    private static final int SORT_DATE = 4;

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
        final Song coverSong;
        final String folderPath;
        final List<Song> playlist;
        final int playlistIndex;

        Row(String title, String subtitle, int artRes, Song song, Song coverSong, String folderPath,
            List<Song> playlist, int playlistIndex) {
            this.title = title;
            this.subtitle = subtitle;
            this.artRes = artRes;
            this.song = song;
            this.coverSong = coverSong;
            this.folderPath = folderPath;
            this.playlist = playlist;
            this.playlistIndex = playlistIndex;
        }
    }

    private TextView[] tabs;
    private TextView breadcrumb;
    private TextView breadcrumbBack;
    private TextView sortLabel;
    private View searchBar;
    private EditText searchInput;
    private ImageView searchClear;
    private LinearLayout listContainer;
    private ScrollView scrollList;
    private LinearLayout emptyState;
    private TextView emptyText;
    private TextView emptyAction;
    private TextView miniTitle;
    private TextView miniArtist;
    private ImageView miniArt;
    private ImageView playButton;
    private ImageView favoriteFilter;
    private ProgressBar miniProgress;

    private PlayerController player;
    private PlayerController.Listener playerListener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable searchRebuild = new Runnable() {
        @Override
        public void run() {
            if (libraryLoaded && !loading) rebuildLists();
        }
    };

    private final List<Song> allSongs = new ArrayList<>();
    private List<Song> songs = new ArrayList<>();
    private List<Song> visibleSongs = new ArrayList<>();
    private List<Row> albumRows = new ArrayList<>();
    private List<Row> folderRows = new ArrayList<>();

    private int currentTab = TAB_TITLES;
    private int sortMode = SORT_NAME;
    private String searchQuery = "";
    private boolean favoritesOnly = false;
    private boolean suppressSearchChange = false;
    private boolean libraryLoaded = false;
    private boolean loading = false;
    private boolean started = false;
    private boolean permissionDeniedPermanently = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateMiniProgress();
            if (started) {
                handler.postDelayed(this, 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupEdgeToEdge();
        PlayerController.get().init(this);
        setContentView(R.layout.activity_main);

        player = PlayerController.get();
        sortMode = Prefs.get(this).getInt(Prefs.KEY_SORT, SORT_NAME);
        if (sortMode < SORT_NAME || sortMode > SORT_DATE) sortMode = SORT_NAME;

        tabs = new TextView[]{
                findViewById(R.id.tab_titles),
                findViewById(R.id.tab_albums),
                findViewById(R.id.tab_folders)
        };
        breadcrumb = findViewById(R.id.breadcrumb_current);
        breadcrumbBack = findViewById(R.id.breadcrumb_back);
        sortLabel = findViewById(R.id.sort_label);
        searchBar = findViewById(R.id.search_bar);
        searchInput = findViewById(R.id.search_input);
        searchClear = findViewById(R.id.btn_search_clear);
        listContainer = findViewById(R.id.list_container);
        scrollList = findViewById(R.id.scroll_list);
        emptyState = findViewById(R.id.empty_state);
        emptyText = findViewById(R.id.empty_text);
        emptyAction = findViewById(R.id.empty_action);
        miniTitle = findViewById(R.id.mini_title);
        miniArtist = findViewById(R.id.mini_artist);
        miniArt = findViewById(R.id.mini_art);
        playButton = findViewById(R.id.btn_play);
        favoriteFilter = findViewById(R.id.btn_favorite);
        miniProgress = findViewById(R.id.mini_progress);

        sortLabel.setText(sortLabelFor(sortMode));

        playerListener = new PlayerController.Listener() {
            @Override
            public void onPlayerStateChanged() {
                updateMiniPlayer();
            }

            @Override
            public void onPlayerError(Song song) {
                if (song != null) {
                    Toast.makeText(MainActivity.this, getString(R.string.error_cannot_play, song.title), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, R.string.error_nothing_playable, Toast.LENGTH_SHORT).show();
                }
            }
        };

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

        findViewById(R.id.btn_menu).setOnClickListener(v -> showMainMenu());
        findViewById(R.id.btn_search).setOnClickListener(v -> toggleSearch());
        findViewById(R.id.btn_search_close).setOnClickListener(v -> closeSearch());
        searchClear.setOnClickListener(v -> clearSearchInput());
        findViewById(R.id.btn_sort).setOnClickListener(v -> showSortDialog());
        favoriteFilter.setOnClickListener(v -> {
            favoritesOnly = !favoritesOnly;
            updateFilterButtons();
            if (libraryLoaded) rebuildLists();
        });
        findViewById(R.id.btn_shuffle).setOnClickListener(v -> startShuffled());
        breadcrumbBack.setOnClickListener(v -> {
            MusicLibrary.setSelectedFolders(this, null);
            if (libraryLoaded) rebuildLists();
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (suppressSearchChange) return;
                searchQuery = s == null ? "" : s.toString();
                updateSearchClearButton();
                handler.removeCallbacks(searchRebuild);
                if (libraryLoaded) {
                    handler.postDelayed(searchRebuild, SEARCH_DEBOUNCE_MS);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            handler.removeCallbacks(searchRebuild);
            if (libraryLoaded && !loading) rebuildLists();
            hideKeyboard();
            searchInput.clearFocus();
            return true;
        });

        View miniPlayer = findViewById(R.id.mini_player);
        miniPlayer.setOnClickListener(v -> {
            if (player.getCurrentSong() != null) {
                startActivity(new Intent(this, PlayerActivity.class));
            }
        });
        playButton.setOnClickListener(v -> onMiniPlay());
        findViewById(R.id.btn_prev).setOnClickListener(v -> player.previous());
        findViewById(R.id.btn_next).setOnClickListener(v -> player.next());
        findViewById(R.id.btn_queue).setOnClickListener(v -> showQueueDialog());

        updateFilterButtons();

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
        started = true;
        player.addListener(playerListener);
        updateMiniPlayer();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = false;
        player.removeListener(playerListener);
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(searchRebuild);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (MusicLibrary.hasPermission(this)) {
            if (!libraryLoaded && !loading) {
                permissionDeniedPermanently = false;
                loadLibrary();
            } else if (libraryLoaded && !loading) {
                rebuildLists();
            }
        }
        updateFilterButtons();
        updateMiniPlayer();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        currentTab = TAB_TITLES;
    }

    @Override
    public void onBackPressed() {
        if (searchBar.getVisibility() == View.VISIBLE) {
            closeSearch();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((event.isCtrlPressed() && keyCode == KeyEvent.KEYCODE_F) || keyCode == KeyEvent.KEYCODE_SEARCH) {
            if (searchBar.getVisibility() != View.VISIBLE) toggleSearch();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ESCAPE && searchBar.getVisibility() == View.VISIBLE) {
            closeSearch();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void showMainMenu() {
        final String[] items = {
                getString(R.string.menu_playlists),
                getString(R.string.menu_scan_folders),
                getString(R.string.menu_rescan)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(this, PlaylistsActivity.class));
                    } else if (which == 1) {
                        showFolderPicker();
                    } else {
                        loadLibrary();
                    }
                })
                .show();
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

    // ------------------------------------------------------------ permissions

    private void requestPermission() {
        List<String> permissions = new ArrayList<>();
        permissions.add(MusicLibrary.requiredPermission());
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        requestPermissions(permissions.toArray(new String[0]), PERMISSION_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_REQUEST) return;
        if (MusicLibrary.hasPermission(this)) {
            permissionDeniedPermanently = false;
            if (!libraryLoaded && !loading) {
                loadLibrary();
            }
        } else {
            permissionDeniedPermanently =
                    !shouldShowRequestPermissionRationale(MusicLibrary.requiredPermission());
            if (!loading) {
                showCurrentList();
            }
        }
    }

    // --------------------------------------------------------------- library

    private void loadLibrary() {
        if (loading) return;
        loading = true;
        showEmpty(getString(R.string.loading_library), null, null);
        updateBreadcrumb();
        new Thread(() -> {
            final List<Song> result = MusicLibrary.scan(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                loading = false;
                allSongs.clear();
                allSongs.addAll(result);
                libraryLoaded = true;
                rebuildLists();
                updateMiniPlayer();
            });
        }, "litwave-library-scan").start();
    }

    private void rebuildLists() {
        handler.removeCallbacks(searchRebuild);
        songs = MusicLibrary.filterBySelection(this, allSongs);
        visibleSongs = filterSongs(songs);
        if (searchQuery.trim().isEmpty()) {
            sortSongs(visibleSongs);
        } else {
            sortByRelevance(visibleSongs, searchQuery);
        }
        albumRows = buildAlbumRows(visibleSongs);
        List<Song> folderSource = filterSongs(allSongs);
        sortSongs(folderSource);
        folderRows = buildFolderRows(folderSource);
        selectTab(currentTab);
    }

    private List<Song> filterSongs(List<Song> input) {
        List<Song> out = new ArrayList<>();
        List<String> tokens = tokenizeQuery(searchQuery);
        Set<String> favs = favoritesOnly ? Favorites.getAll(this) : null;
        for (Song s : input) {
            if (favs != null && !favs.contains(s.path)) continue;
            if (!tokens.isEmpty() && !matchesTokens(s, tokens)) continue;
            out.add(s);
        }
        return out;
    }

    private static String normalize(String value) {
        if (value == null) return "";
        String lower = value.toLowerCase(Locale.ROOT).replace("ß", "ss");
        String nfd = Normalizer.normalize(lower, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(nfd.length());
        for (int i = 0; i < nfd.length(); i++) {
            char c = nfd.charAt(i);
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK) continue;
            sb.append(c);
        }
        return sb.toString();
    }

    private static List<String> tokenizeQuery(String query) {
        List<String> tokens = new ArrayList<>();
        if (query == null) return tokens;
        String normalized = normalize(query).trim();
        if (normalized.isEmpty()) return tokens;
        for (String part : normalized.split("\\s+")) {
            if (!part.isEmpty()) tokens.add(part);
        }
        return tokens;
    }

    private static String fileName(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static boolean fieldContains(String value, String token) {
        return value != null && !value.isEmpty() && normalize(value).contains(token);
    }

    private static boolean matchesToken(Song s, String token) {
        if (s == null) return false;
        if (fieldContains(s.title, token)) return true;
        if (fieldContains(s.artist, token)) return true;
        if (fieldContains(s.album, token)) return true;
        if (fieldContains(s.albumArtist, token)) return true;
        if (fieldContains(s.folderName, token)) return true;
        if (fieldContains(s.folderPath, token)) return true;
        if (fieldContains(s.genre, token)) return true;
        if (fieldContains(s.format, token)) return true;
        if (s.year > 0 && String.valueOf(s.year).contains(token)) return true;
        return fieldContains(fileName(s.path), token);
    }

    private static boolean matchesTokens(Song s, List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) return true;
        for (String token : tokens) {
            if (!matchesToken(s, token)) return false;
        }
        return true;
    }

    private static boolean matchesAll(String normalizedText, List<String> tokens) {
        for (String token : tokens) {
            if (!normalizedText.contains(token)) return false;
        }
        return true;
    }

    private static int countTokenHits(String normalizedText, List<String> tokens) {
        int hits = 0;
        for (String token : tokens) {
            if (normalizedText.contains(token)) hits++;
        }
        return hits;
    }

    private static boolean anyWordStartsWith(String normalizedText, List<String> tokens) {
        for (String word : normalizedText.split("\\s+")) {
            if (word.isEmpty()) continue;
            for (String token : tokens) {
                if (!token.isEmpty() && word.startsWith(token)) return true;
            }
        }
        return false;
    }

    /** Lower is better. 0..7 is the band, times 16 leaves room for a small title-hit bonus. */
    private int relevanceScore(Song s, String query, List<String> tokens) {
        if (s == null) return Integer.MAX_VALUE;
        String title = normalize(s.title);
        int titleHits = countTokenHits(title, tokens);
        int base;
        if (title.equals(query)) base = 0;
        else if (title.startsWith(query)) base = 1;
        else if (anyWordStartsWith(title, tokens)) base = 2;
        else if (titleHits == tokens.size()) base = 3;
        else if (titleHits > 0) base = 4;
        else if (matchesAll(normalize(s.artist), tokens)) base = 5;
        else if (matchesAll(normalize(s.album), tokens) || matchesAll(normalize(s.albumArtist), tokens)) base = 6;
        else base = 7;
        return base * 16 - Math.min(titleHits, 15);
    }

    private int ci(String a, String b) {
        String x = a == null ? "" : a;
        String y = b == null ? "" : b;
        return x.compareToIgnoreCase(y);
    }

    private int trackCompare(int a, int b) {
        int x = a <= 0 ? Integer.MAX_VALUE : a;
        int y = b <= 0 ? Integer.MAX_VALUE : b;
        return Integer.compare(x, y);
    }

    private void sortSongs(List<Song> list) {
        final int mode = sortMode;
        Collections.sort(list, (a, b) -> compareBySortMode(a, b, mode));
    }

    private int compareBySortMode(Song a, Song b, int mode) {
        int r;
        switch (mode) {
            case SORT_ARTIST:
                r = ci(a.artist, b.artist);
                if (r != 0) return r;
                r = ci(a.album, b.album);
                if (r != 0) return r;
                r = Integer.compare(a.disc, b.disc);
                if (r != 0) return r;
                r = trackCompare(a.track, b.track);
                if (r != 0) return r;
                return ci(a.title, b.title);
            case SORT_ALBUM:
                r = ci(a.album, b.album);
                if (r != 0) return r;
                r = ci(a.albumArtist, b.albumArtist);
                if (r != 0) return r;
                r = Integer.compare(a.disc, b.disc);
                if (r != 0) return r;
                r = trackCompare(a.track, b.track);
                if (r != 0) return r;
                return ci(a.title, b.title);
            case SORT_DURATION:
                r = Long.compare(a.durationMs, b.durationMs);
                if (r != 0) return r;
                return ci(a.title, b.title);
            case SORT_DATE:
                r = Long.compare(b.dateAdded, a.dateAdded);
                if (r != 0) return r;
                return ci(a.title, b.title);
            case SORT_NAME:
            default:
                r = ci(a.title, b.title);
                if (r != 0) return r;
                return ci(a.artist, b.artist);
        }
    }

    private void sortByRelevance(List<Song> list, String rawQuery) {
        final String query = normalize(rawQuery.trim());
        final List<String> tokens = tokenizeQuery(rawQuery);
        if (query.isEmpty() || tokens.isEmpty()) {
            sortSongs(list);
            return;
        }
        final int mode = sortMode;
        Collections.sort(list, (a, b) -> {
            int r = Integer.compare(relevanceScore(a, query, tokens), relevanceScore(b, query, tokens));
            if (r != 0) return r;
            return compareBySortMode(a, b, mode);
        });
    }

    private CharSequence highlightText(String text, List<String> tokens) {
        if (text == null || text.isEmpty() || tokens == null || tokens.isEmpty()) {
            return text == null ? "" : text;
        }
        int len = text.length();
        int[] map = new int[len * 3 + 4];
        StringBuilder normalized = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            String part = normalize(String.valueOf(text.charAt(i)));
            for (int k = 0; k < part.length(); k++) {
                if (normalized.length() >= map.length) return text;
                map[normalized.length()] = i;
                normalized.append(part.charAt(k));
            }
        }
        String norm = normalized.toString();
        boolean[] marked = new boolean[len];
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            int from = 0;
            while (from < norm.length()) {
                int pos = norm.indexOf(token, from);
                if (pos < 0) break;
                int start = map[pos];
                int end = Math.min(len, map[pos + token.length() - 1] + 1);
                for (int k = start; k < end; k++) marked[k] = true;
                from = pos + token.length();
            }
        }
        SpannableString span = new SpannableString(text);
        int color = getColor(R.color.accent);
        boolean any = false;
        int i = 0;
        while (i < len) {
            if (!marked[i]) {
                i++;
                continue;
            }
            int j = i;
            while (j < len && marked[j]) j++;
            span.setSpan(new ForegroundColorSpan(color), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new StyleSpan(Typeface.BOLD), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            any = true;
            i = j;
        }
        return any ? span : text;
    }

    private void sortAlbumSongs(List<Song> list) {
        Collections.sort(list, (a, b) -> {
            int r = Integer.compare(a.disc, b.disc);
            if (r != 0) return r;
            r = trackCompare(a.track, b.track);
            if (r != 0) return r;
            return ci(a.title, b.title);
        });
    }

    private List<Row> buildTitleRows() {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < visibleSongs.size(); i++) {
            Song s = visibleSongs.get(i);
            String subtitle = s.artist + " · " + formatDuration(s.durationMs);
            rows.add(new Row(s.title, subtitle, artFor(s.album + s.title), s, s, null, visibleSongs, i));
        }
        return rows;
    }

    private List<Row> buildAlbumRows(List<Song> source) {
        Map<String, List<Song>> byKey = new LinkedHashMap<>();
        for (Song s : source) {
            String key = MusicLibrary.albumKey(s);
            List<Song> list = byKey.get(key);
            if (list == null) {
                list = new ArrayList<>();
                byKey.put(key, list);
            }
            list.add(s);
        }
        final List<List<Song>> groups = new ArrayList<>(byKey.values());
        for (List<Song> group : groups) {
            sortAlbumSongs(group);
        }
        final int mode = sortMode;
        Collections.sort(groups, (g1, g2) -> {
            Song a = g1.get(0);
            Song b = g2.get(0);
            int r = mode == SORT_ARTIST ? ci(a.albumArtist, b.albumArtist) : ci(a.album, b.album);
            if (r != 0) return r;
            r = ci(a.albumArtist, b.albumArtist);
            if (r != 0) return r;
            return ci(a.album, b.album);
        });
        String unknownArtist = getString(R.string.unknown_artist);
        List<Row> rows = new ArrayList<>();
        for (List<Song> group : groups) {
            Song first = group.get(0);
            String subtitle;
            if (first.albumArtist != null && !first.albumArtist.isEmpty() && !first.albumArtist.equals(unknownArtist)) {
                subtitle = first.albumArtist + " · " + getString(R.string.count_titles, group.size());
            } else {
                subtitle = getString(R.string.count_titles, group.size());
            }
            rows.add(new Row(first.album, subtitle, artFor(first.album + first.albumArtist), null, first, null, group, 0));
        }
        return rows;
    }

    private List<Row> buildFolderRows(List<Song> source) {
        Map<String, List<Song>> byFolder = new LinkedHashMap<>();
        for (Song s : source) {
            List<Song> list = byFolder.get(s.folderPath);
            if (list == null) {
                list = new ArrayList<>();
                byFolder.put(s.folderPath, list);
            }
            list.add(s);
        }
        List<String> paths = new ArrayList<>(byFolder.keySet());
        Collections.sort(paths, (a, b) -> MusicLibrary.folderLabel(a).compareToIgnoreCase(MusicLibrary.folderLabel(b)));
        List<Row> rows = new ArrayList<>();
        for (String path : paths) {
            List<Song> list = byFolder.get(path);
            Song first = list.isEmpty() ? null : list.get(0);
            rows.add(new Row(MusicLibrary.folderLabel(path),
                    getString(R.string.count_titles, list.size()),
                    R.drawable.bg_tile_gray, null, first, path, list, 0));
        }
        return rows;
    }

    // ------------------------------------------------------------------- tabs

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
        showCurrentList();
    }

    private void showCurrentList() {
        updateBreadcrumb();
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
        if (loading) {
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
            String q = searchQuery.trim();
            if (allSongs.isEmpty()) {
                showEmpty(getString(R.string.empty_no_music),
                        getString(R.string.action_rescan), v -> loadLibrary());
            } else if (!q.isEmpty()) {
                showEmpty(getString(R.string.empty_search, q),
                        getString(R.string.action_clear_search), v -> closeSearch());
            } else if (favoritesOnly) {
                showEmpty(getString(R.string.empty_favorites),
                        getString(R.string.action_show_all), v -> {
                            favoritesOnly = false;
                            updateFilterButtons();
                            rebuildLists();
                        });
            } else if (songs.isEmpty() && MusicLibrary.getSelectedFolders(this) != null) {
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
                String message;
                if (currentTab == TAB_ALBUMS) {
                    message = getString(R.string.empty_no_albums);
                } else if (currentTab == TAB_FOLDERS) {
                    message = getString(R.string.empty_no_folders);
                } else {
                    message = getString(R.string.empty_no_titles);
                }
                showEmpty(message, getString(R.string.action_select_folders), v -> showFolderPicker());
            }
            return;
        }

        scrollList.setVisibility(View.VISIBLE);
        emptyState.setVisibility(View.GONE);
        listContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        int thumbPx = ArtworkLoader.thumbPx(this);
        int padPx = dp(13);
        final List<String> highlightTokens = tokenizeQuery(searchQuery);
        final boolean highlight = !highlightTokens.isEmpty();
        for (final Row item : rows) {
            View row = inflater.inflate(R.layout.item_row, listContainer, false);
            ImageView art = row.findViewById(R.id.row_art);
            TextView title = row.findViewById(R.id.row_title);
            TextView subtitle = row.findViewById(R.id.row_subtitle);
            ImageView fav = row.findViewById(R.id.row_fav);
            title.setText(highlight ? highlightText(item.title, highlightTokens) : item.title);
            subtitle.setText(highlight ? highlightText(item.subtitle, highlightTokens) : item.subtitle);
            int fallback = item.artRes;
            if (currentTab == TAB_FOLDERS && item.artRes == R.drawable.bg_tile_gray) {
                ArtworkLoader.bind(this, item.coverSong, art, thumbPx, R.drawable.bg_tile_gray, padPx);
            } else {
                ArtworkLoader.bind(this, item.coverSong, art, thumbPx, fallback, padPx);
            }
            if (item.song != null) {
                final boolean isFav = Favorites.isFavorite(this, item.song);
                fav.setVisibility(isFav ? View.VISIBLE : View.GONE);
                fav.setOnClickListener(v -> {
                    boolean now = Favorites.toggle(MainActivity.this, item.song);
                    fav.setVisibility(now ? View.VISIBLE : View.GONE);
                    if (favoritesOnly) {
                        rebuildLists();
                    }
                });
            } else {
                fav.setVisibility(View.GONE);
            }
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

    private void updateBreadcrumb() {
        Set<String> selected = MusicLibrary.getSelectedFolders(this);
        boolean single = selected != null && selected.size() == 1;
        String folder = single ? MusicLibrary.folderLabel(selected.iterator().next()) : null;
        String q = searchQuery.trim();
        String current;
        if (!q.isEmpty()) {
            current = getString(R.string.breadcrumb_search_count, q, visibleSongs.size());
            if (single) current = folder + " · " + current;
        } else if (favoritesOnly) {
            current = getString(R.string.breadcrumb_favorites);
            if (single) current = folder + " · " + current;
        } else if (currentTab == TAB_ALBUMS) {
            current = getString(R.string.tab_albums);
        } else if (currentTab == TAB_FOLDERS) {
            current = getString(R.string.tab_folders);
        } else {
            current = single ? folder : getString(R.string.breadcrumb_current);
        }
        breadcrumb.setText(current);
        breadcrumbBack.setVisibility(selected != null ? View.VISIBLE : View.GONE);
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

    // ----------------------------------------------------------- search & sort

    private void toggleSearch() {
        if (searchBar.getVisibility() != View.VISIBLE) {
            searchBar.setVisibility(View.VISIBLE);
            searchInput.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        } else {
            closeSearch();
        }
    }

    private void closeSearch() {
        handler.removeCallbacks(searchRebuild);
        boolean hadQuery = !searchQuery.isEmpty();
        suppressSearchChange = true;
        searchInput.setText("");
        suppressSearchChange = false;
        searchQuery = "";
        updateSearchClearButton();
        searchInput.clearFocus();
        searchBar.setVisibility(View.GONE);
        hideKeyboard();
        if (hadQuery && libraryLoaded) {
            rebuildLists();
        }
    }

    private void clearSearchInput() {
        handler.removeCallbacks(searchRebuild);
        suppressSearchChange = true;
        searchInput.setText("");
        suppressSearchChange = false;
        searchQuery = "";
        updateSearchClearButton();
        searchInput.requestFocus();
        if (libraryLoaded && !loading) rebuildLists();
    }

    private void updateSearchClearButton() {
        if (searchClear == null) return;
        searchClear.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && searchInput.getWindowToken() != null) {
            imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
    }

    private String sortLabelFor(int mode) {
        switch (mode) {
            case SORT_ARTIST: return getString(R.string.sort_artist);
            case SORT_ALBUM: return getString(R.string.sort_album);
            case SORT_DURATION: return getString(R.string.sort_duration);
            case SORT_DATE: return getString(R.string.sort_date);
            case SORT_NAME:
            default: return getString(R.string.sort_name);
        }
    }

    private void showSortDialog() {
        final String[] labels = {
                getString(R.string.sort_name),
                getString(R.string.sort_artist),
                getString(R.string.sort_album),
                getString(R.string.sort_duration),
                getString(R.string.sort_date)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.sort_dialog_title)
                .setSingleChoiceItems(labels, sortMode, (d, which) -> {
                    sortMode = which;
                    Prefs.get(this).edit().putInt(Prefs.KEY_SORT, sortMode).apply();
                    sortLabel.setText(labels[which]);
                    d.dismiss();
                    if (libraryLoaded) rebuildLists();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void updateFilterButtons() {
        favoriteFilter.setImageResource(favoritesOnly ? R.drawable.ic_favorite_filled : R.drawable.ic_favorite);
        favoriteFilter.setImageTintList(ColorStateList.valueOf(favoritesOnly ? getColor(R.color.accent) : 0xFFE0E0E0));
    }

    private void startShuffled() {
        if (visibleSongs.isEmpty()) {
            Toast.makeText(this, R.string.nothing_to_play, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!player.isShuffle()) {
            player.setShuffle(true);
        }
        int start = new Random().nextInt(visibleSongs.size());
        player.setPlaylist(visibleSongs, start);
        startActivity(new Intent(this, PlayerActivity.class));
    }

    // ---------------------------------------------------------------- queue

    private void showQueueDialog() {
        if (player.getPlaylist().isEmpty()) {
            Toast.makeText(this, R.string.queue_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        showQueueDialogInternal();
    }

    private void showQueueDialogInternal() {
        final List<Song> queue = player.getPlaylist();
        final int current = player.getIndex();
        final AlertDialog[] holder = new AlertDialog[1];
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, dp(8), 0, dp(8));
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < queue.size(); i++) {
            final int idx = i;
            final Song s = queue.get(i);
            View row = inflater.inflate(R.layout.item_queue, container, false);
            TextView title = row.findViewById(R.id.queue_title);
            TextView artist = row.findViewById(R.id.queue_artist);
            ImageView playing = row.findViewById(R.id.queue_playing);
            ImageView remove = row.findViewById(R.id.queue_remove);
            title.setText(s.title);
            artist.setText(s.artist);
            boolean isCurrent = idx == current;
            title.setTextColor(getColor(isCurrent ? R.color.accent : R.color.text_primary));
            playing.setVisibility(isCurrent ? View.VISIBLE : View.INVISIBLE);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                player.playAt(idx);
            });
            remove.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                player.removeAt(idx);
                if (!player.getPlaylist().isEmpty()) {
                    showQueueDialogInternal();
                }
            });
            container.addView(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(container);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.queue_title) + " (" + queue.size() + ")")
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .create();
        holder[0] = dialog;
        dialog.show();
    }

    // ------------------------------------------------------------ mini player

    private void onMiniPlay() {
        if (player.getCurrentSong() == null) {
            if (!visibleSongs.isEmpty()) {
                player.setPlaylist(visibleSongs, 0);
            } else {
                Toast.makeText(this, R.string.nothing_to_play, Toast.LENGTH_SHORT).show();
            }
        } else {
            player.playPause();
        }
    }

    private void updateMiniPlayer() {
        Song song = player == null ? null : player.getCurrentSong();
        if (song == null) {
            miniTitle.setText(R.string.mini_idle_title);
            miniArtist.setText(R.string.mini_idle_artist);
            ArtworkLoader.showFallback(miniArt, R.drawable.bg_art_sunset, dp(12));
        } else {
            miniTitle.setText(song.title);
            miniArtist.setText(song.artist);
            ArtworkLoader.bind(this, song, miniArt, ArtworkLoader.thumbPx(this), artFor(song.album + song.title), dp(12));
        }
        updatePlayButton();
        updateMiniProgress();
    }

    private void updatePlayButton() {
        boolean playing = player != null && player.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        playButton.setContentDescription(getString(playing ? R.string.cd_pause : R.string.cd_play));
    }

    private void updateMiniProgress() {
        if (player == null || miniProgress == null) return;
        Song song = player.getCurrentSong();
        if (song == null) {
            miniProgress.setProgress(0);
            return;
        }
        int duration = player.getDurationMs();
        int position = player.getPositionMs();
        int progress = duration > 0 ? (int) Math.max(0, Math.min(1000, (long) position * 1000L / duration)) : 0;
        miniProgress.setProgress(progress);
    }

    // -------------------------------------------------------------- folder UI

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
                    if (libraryLoaded) rebuildLists();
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

    // ---------------------------------------------------------------- helpers

    private int artFor(String key) {
        if (key == null) return ART_BACKGROUNDS[0];
        int index = (key.hashCode() & 0x7fffffff) % ART_BACKGROUNDS.length;
        return ART_BACKGROUNDS[index];
    }

    private String formatDuration(long durationMs) {
        long totalSec = Math.max(0L, durationMs / 1000L);
        return String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
