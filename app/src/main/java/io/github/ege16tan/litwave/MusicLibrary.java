package io.github.ege16tan.litwave;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
        Map<String, MetadataCache.Entry> cache = MetadataCache.loadAll(context);
        Map<String, MetadataCache.Entry> changed = new HashMap<>();
        List<String> changedPaths = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String unknownArtist = context.getString(R.string.unknown_artist);
        String unknownAlbum = context.getString(R.string.unknown_album);

        String[] columns = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DATE_ADDED
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        boolean complete = false;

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
            int dateAddedIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED);

            while (cursor.moveToNext()) {
                String path = cursor.getString(dataIndex);
                if (path == null || path.trim().isEmpty()) {
                    continue;
                }

                String msTitle = cursor.getString(titleIndex);
                String msArtist = cursor.getString(artistIndex);
                String msAlbum = cursor.getString(albumIndex);
                long msDuration = cursor.getLong(durationIndex);
                long dateAdded = cursor.getLong(dateAddedIndex);
                long mediaId = cursor.getLong(idIndex);
                long albumId = cursor.getLong(albumIdIndex);

                File file = new File(path);
                AudioTags tags;
                long fileSize = 0;
                long fileModified = 0;
                if (file.isFile() && file.canRead()) {
                    fileSize = file.length();
                    fileModified = file.lastModified() / 1000L;
                    MetadataCache.Entry entry = cache.get(path);
                    if (entry != null && entry.size == fileSize && entry.modified == fileModified) {
                        tags = entry.tags;
                    } else {
                        tags = TagReader.read(file);
                        MetadataCache.Entry fresh = new MetadataCache.Entry();
                        fresh.size = fileSize;
                        fresh.modified = fileModified;
                        fresh.tags = tags;
                        changed.put(path, fresh);
                        changedPaths.add(path);
                    }
                } else {
                    tags = new AudioTags();
                    tags.format = TagReader.formatFromName(path);
                }
                seen.add(path);

                Song song = new Song();
                song.id = mediaId;
                song.albumId = albumId;
                song.path = path;
                song.dateAdded = dateAdded;
                song.fileSize = fileSize;
                song.modified = fileModified;
                song.title = firstNonEmpty(tags.title, clean(msTitle), titleFromPath(path));
                song.artist = firstNonEmpty(tags.artist, clean(msArtist), unknownArtist);
                song.album = firstNonEmpty(tags.album, clean(msAlbum), unknownAlbum);
                song.albumArtist = firstNonEmpty(tags.albumArtist, song.artist);
                song.track = Math.max(0, tags.track);
                song.disc = Math.max(0, tags.disc);
                song.year = Math.max(0, tags.year);
                song.genre = tags.genre == null ? "" : tags.genre;
                song.format = firstNonEmpty(tags.format, TagReader.formatFromName(path));
                song.durationMs = tags.durationMs > 0 ? tags.durationMs : Math.max(0, msDuration);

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
                song.folderPath = folderPath;
                song.folderName = folderName;
                songs.add(song);
            }
            complete = true;
        } catch (SecurityException e) {
            return new ArrayList<>();
        } catch (Exception e) {
            // keep the songs that were already read
        }

        if (complete) {
            MetadataCache.save(context, changedPaths, changed, seen);
        }
        Collections.sort(songs, (a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.title, b.title));
        return songs;
    }

    public static String albumKey(Song song) {
        if (song == null) return "";
        return (song.albumArtist == null ? "" : song.albumArtist) + "\u0000" + (song.album == null ? "" : song.album);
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

    private static String clean(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.isEmpty() || MediaStore.UNKNOWN_STRING.equals(v)) return "";
        return v;
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        return b == null ? "" : b;
    }

    private static String firstNonEmpty(String a, String b, String c) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return c == null ? "" : c;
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
