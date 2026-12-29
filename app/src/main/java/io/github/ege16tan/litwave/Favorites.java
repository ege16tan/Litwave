package io.github.ege16tan.litwave;

import android.content.Context;

import java.util.HashSet;
import java.util.Set;

public final class Favorites {

    private Favorites() {
    }

    public static Set<String> getAll(Context context) {
        Set<String> stored = Prefs.get(context).getStringSet(Prefs.KEY_FAVORITES, null);
        return stored == null ? new HashSet<>() : new HashSet<>(stored);
    }

    public static boolean isFavorite(Context context, Song song) {
        return song != null && song.path != null && getAll(context).contains(song.path);
    }

    public static boolean toggle(Context context, Song song) {
        if (song == null || song.path == null) return false;
        Set<String> all = getAll(context);
        boolean now;
        if (all.contains(song.path)) {
            all.remove(song.path);
            now = false;
        } else {
            all.add(song.path);
            now = true;
        }
        Prefs.get(context).edit().putStringSet(Prefs.KEY_FAVORITES, new HashSet<>(all)).apply();
        return now;
    }
}
