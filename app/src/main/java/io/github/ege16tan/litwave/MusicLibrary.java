package io.github.ege16tan.litwave;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class MusicLibrary {

    public static final String PREFS_NAME = "litwave_library";
    public static final String KEY_FOLDERS = "scan_folders";

    private MusicLibrary() {
    }

    public static String requiredPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return Manifest.permission.READ_MEDIA_AUDIO;
        }
        return Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    public static boolean hasPermission(Context context) {
        return context.checkSelfPermission(requiredPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    public static List<Song> scan(Context context) {
        List<Song> songs = new ArrayList<>();
        String[] columns = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.ALBUM_ID
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";

        try (Cursor cursor = context.getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                columns,
                selection,
                null,
                null)) {
            if (cursor == null) {
                return songs;
            }
            int idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
            int titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
            int artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
            int albumIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
            int dataIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA);
            int durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
            int albumIdIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID);

            while (cursor.moveToNext()) {
                String path = cursor.getString(dataIndex);
                if (path == null || path.trim().isEmpty()) {
                    continue;
                }

                String title = cursor.getString(titleIndex);
                if (title == null || title.trim().isEmpty()) {
                    title = titleFromPath(path);
                }

                String artist = cursor.getString(artistIndex);
                if (artist == null || artist.trim().isEmpty()
                        || MediaStore.UNKNOWN_STRING.equals(artist)) {
                    artist = "Unbekannter Interpret";
                }

                String album = cursor.getString(albumIndex);
                if (album == null || album.trim().isEmpty()
                        || MediaStore.UNKNOWN_STRING.equals(album)) {
                    album = "Unbekanntes Album";
                }

                String folderPath = "";
                String folderName = "Interner Speicher";
                int slash = path.lastIndexOf('/');
                if (slash > 0) {
                    folderPath = path.substring(0, slash);
                    int prevSlash = folderPath.lastIndexOf('/');
                    String segment = prevSlash >= 0 ? folderPath.substring(prevSlash + 1) : folderPath;
                    if (!segment.isEmpty()) {
                        folderName = segment;
                    }
                }

                long id = cursor.getLong(idIndex);
                long durationMs = cursor.getLong(durationIndex);
                long albumId = cursor.getLong(albumIdIndex);
                songs.add(new Song(id, title, artist, album, folderName, folderPath, path, durationMs, albumId));
            }
        } catch (SecurityException e) {
            return new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }

        Collections.sort(songs, (a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.title, b.title));
        return songs;
    }

    public static List<String> folderPaths(List<Song> songs) {
        Set<String> unique = new LinkedHashSet<>();
        if (songs != null) {
            for (Song song : songs) {
                if (song != null && song.folderPath != null) {
                    unique.add(song.folderPath);
                }
            }
        }
        List<String> paths = new ArrayList<>(unique);
        Collections.sort(paths, (a, b) -> String.CASE_INSENSITIVE_ORDER.compare(folderLabel(a), folderLabel(b)));
        return paths;
    }

    public static String folderLabel(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        int slash = path.lastIndexOf('/');
        if (slash >= 0 && slash < path.length() - 1) {
            return path.substring(slash + 1);
        }
        return path;
    }

    public static Set<String> getSelectedFolders(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_FOLDERS)) {
            return null;
        }
        Set<String> stored = prefs.getStringSet(KEY_FOLDERS, null);
        return stored == null ? new HashSet<>() : new HashSet<>(stored);
    }

    public static void setSelectedFolders(Context context, Set<String> folderPaths) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        if (folderPaths == null) {
            editor.remove(KEY_FOLDERS);
        } else {
            editor.putStringSet(KEY_FOLDERS, new HashSet<>(folderPaths));
        }
        editor.apply();
    }

    public static List<Song> filterBySelection(Context context, List<Song> songs) {
        List<Song> result = new ArrayList<>();
        if (songs == null) {
            return result;
        }
        Set<String> selected = getSelectedFolders(context);
        if (selected == null) {
            result.addAll(songs);
            return result;
        }
        for (Song song : songs) {
            if (song != null && selected.contains(song.folderPath)) {
                result.add(song);
            }
        }
        return result;
    }

    private static String titleFromPath(String path) {
        String name = folderLabel(path);
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        return name;
    }
}
