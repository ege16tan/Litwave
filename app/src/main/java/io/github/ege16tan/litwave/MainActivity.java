package io.github.ege16tan.litwave;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int TAB_TITLES = 0;
    private static final int TAB_ALBUMS = 1;
    private static final int TAB_FOLDERS = 2;

    private static final class Item {
        final String title;
        final String subtitle;
        final String artist;
        final int artRes;

        Item(String title, String subtitle, String artist, int artRes) {
            this.title = title;
            this.subtitle = subtitle;
            this.artist = artist;
            this.artRes = artRes;
        }
    }

    private final List<Item> titles = new ArrayList<>();
    private final List<Item> albums = new ArrayList<>();
    private final List<Item> folders = new ArrayList<>();

    private TextView[] tabs;
    private LinearLayout listContainer;
    private TextView miniTitle;
    private TextView miniArtist;
    private ImageView miniArt;
    private ImageView playButton;
    private List<Item> playingList = titles;
    private int playingIndex = 0;
    private boolean isPlaying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupEdgeToEdge();
        setContentView(R.layout.activity_main);

        fillDemoData();

        tabs = new TextView[]{
                findViewById(R.id.tab_titles),
                findViewById(R.id.tab_albums),
                findViewById(R.id.tab_folders)
        };
        listContainer = findViewById(R.id.list_container);
        miniTitle = findViewById(R.id.mini_title);
        miniArtist = findViewById(R.id.mini_artist);
        miniArt = findViewById(R.id.mini_art);
        playButton = findViewById(R.id.btn_play);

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

        playButton.setOnClickListener(v -> {
            isPlaying = !isPlaying;
            updatePlayButton();
        });
        findViewById(R.id.btn_prev).setOnClickListener(v -> stepTrack(-1));
        findViewById(R.id.btn_next).setOnClickListener(v -> stepTrack(1));

        selectTab(TAB_TITLES);
        showNowPlaying(titles.get(0), titles, 0, false);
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

    private void fillDemoData() {
        titles.add(new Item("Neon Lights", "Litwave Demo · 3:42", "Litwave Demo", R.drawable.bg_art_sunset));
        titles.add(new Item("Midnight Drive", "Litwave Demo · 4:05", "Litwave Demo", R.drawable.bg_art_ocean));
        titles.add(new Item("Golden Hour", "Litwave Demo · 3:21", "Litwave Demo", R.drawable.bg_art_amber));
        titles.add(new Item("Paper Planes", "Litwave Demo · 2:58", "Litwave Demo", R.drawable.bg_art_violet));
        titles.add(new Item("Slow Motion", "Litwave Demo · 3:33", "Litwave Demo", R.drawable.bg_art_rose));
        titles.add(new Item("Echoes", "Litwave Demo · 4:12", "Litwave Demo", R.drawable.bg_art_forest));

        albums.add(new Item("Demo Sessions", "2026 · 6 Titel", "Album", R.drawable.bg_art_sunset));
        albums.add(new Item("Night Tapes", "2025 · 4 Titel", "Album", R.drawable.bg_art_violet));
        albums.add(new Item("Ocean Eyes", "2024 · 8 Titel", "Album", R.drawable.bg_art_ocean));
        albums.add(new Item("Wildfire", "2024 · 5 Titel", "Album", R.drawable.bg_art_rose));
        albums.add(new Item("Evergreen", "2023 · 7 Titel", "Album", R.drawable.bg_art_forest));

        folders.add(new Item("Music", "2 Ordner | 14 Titel", "Ordner", R.drawable.bg_tile_gray));
        folders.add(new Item("Download", "0 Ordner | 8 Titel", "Ordner", R.drawable.bg_tile_gray));
        folders.add(new Item("Podcasts", "0 Ordner | 12 Titel", "Ordner", R.drawable.bg_tile_gray));
        folders.add(new Item("WhatsApp Audio", "0 Ordner | 5 Titel", "Ordner", R.drawable.bg_tile_gray));
        folders.add(new Item("Recordings", "0 Ordner | 3 Titel", "Ordner", R.drawable.bg_tile_gray));
        folders.add(new Item("Audiobooks", "1 Ordner | 6 Titel", "Ordner", R.drawable.bg_tile_gray));
    }

    private List<Item> listForTab(int tab) {
        if (tab == TAB_ALBUMS) return albums;
        if (tab == TAB_FOLDERS) return folders;
        return titles;
    }

    private void selectTab(int tab) {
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
        showList(listForTab(tab));
    }

    private void showList(List<Item> items) {
        listContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            final Item item = items.get(i);
            View row = inflater.inflate(R.layout.item_row, listContainer, false);
            ImageView art = row.findViewById(R.id.row_art);
            TextView title = row.findViewById(R.id.row_title);
            TextView subtitle = row.findViewById(R.id.row_subtitle);
            art.setBackgroundResource(item.artRes);
            title.setText(item.title);
            subtitle.setText(item.subtitle);
            row.setOnClickListener(v -> showNowPlaying(item, items, index, true));
            listContainer.addView(row);
        }
    }

    private void showNowPlaying(Item item, List<Item> list, int index, boolean play) {
        playingList = list;
        playingIndex = index;
        miniTitle.setText(item.title);
        miniArtist.setText(item.artist);
        miniArt.setBackgroundResource(item.artRes);
        if (play) {
            isPlaying = true;
        }
        updatePlayButton();
    }

    private void stepTrack(int delta) {
        if (playingList.isEmpty()) return;
        playingIndex = (playingIndex + delta + playingList.size()) % playingList.size();
        showNowPlaying(playingList.get(playingIndex), playingList, playingIndex, true);
    }

    private void updatePlayButton() {
        playButton.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        playButton.setContentDescription(getString(isPlaying ? R.string.cd_pause : R.string.cd_play));
    }
}
