package io.github.ege16tan.litwave;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Stores named playlists as a JSON file in the app's private files directory.
 * Pure data layer: no UI classes are used here.
 */
public final class PlaylistStore {

    /** Immutable view of one named playlist. */
    public static final class Playlist {
        public final String name;
        public final long created;
        public final List<String> paths;

        Playlist(String name, long created, List<String> paths) {
            this.name = name;
            this.created = created;
            this.paths = Collections.unmodifiableList(new ArrayList<>(paths));
        }

        public int size() {
            return paths.size();
        }
    }

    private static final String FILE_NAME = "playlists.json";
    private static final int MAX_NAME_LENGTH = 80;
    private static final long MAX_FILE_BYTES = 8L * 1024L * 1024L;
    private static final Object LOCK = new Object();

    private PlaylistStore() {
    }

    /** All playlists sorted by name (case-insensitive). Never null. */
    public static List<Playlist> list(Context context) {
        if (context == null) return new ArrayList<>();
        synchronized (LOCK) {
            List<Playlist> stored = read(context);
            Collections.sort(stored, (a, b) -> a.name.compareToIgnoreCase(b.name));
            return stored;
        }
    }

    public static boolean exists(Context context, String name) {
        if (context == null) return false;
        String clean = cleanName(name);
        if (clean == null) return false;
        synchronized (LOCK) {
            return find(read(context), clean) != null;
        }
    }

    /** Creates an empty playlist. Names are trimmed, capped at 80 chars and unique (case-insensitive). */
    public static boolean create(Context context, String name) {
        if (context == null) return false;
        String clean = cleanName(name);
        if (clean == null) return false;
        synchronized (LOCK) {
            List<Playlist> stored = read(context);
            if (find(stored, clean) != null) return false;
            stored.add(new Playlist(clean, System.currentTimeMillis(), new ArrayList<>()));
            return write(context, stored);
        }
    }

    public static boolean delete(Context context, String name) {
        if (context == null) return false;
        String clean = cleanName(name);
        if (clean == null) return false;
        synchronized (LOCK) {
            List<Playlist> stored = read(context);
            Playlist existing = find(stored, clean);
            if (existing == null) return false;
            stored.remove(existing);
            return write(context, stored);
        }
    }

    public static boolean rename(Context context, String oldName, String newName) {
        if (context == null) return false;
        String cleanOld = cleanName(oldName);
        String cleanNew = cleanName(newName);
        if (cleanOld == null || cleanNew == null) return false;
        synchronized (LOCK) {
            List<Playlist> stored = read(context);
            Playlist existing = find(stored, cleanOld);
            if (existing == null) return false;
            if (existing.name.equals(cleanNew)) return true;
            Playlist conflict = find(stored, cleanNew);
            if (conflict != null && conflict != existing) return false;
            int index = stored.indexOf(existing);
            stored.set(index, new Playlist(cleanNew, existing.created, existing.paths));
            return write(context, stored);
        }
    }

    /** Adds one song path. Returns true only when it was added (not a duplicate). */
    public static boolean addSong(Context context, String name, String path) {
        if (path == null || path.trim().isEmpty()) return false;
        List<String> single = new ArrayList<>();
        single.add(path);
        return addSongs(context, name, single) > 0;
    }

    /** Adds song paths, skipping duplicates and empty values. Returns the number of added paths. */
    public static int addSongs(Context context, String name, List<String> paths) {
        if (context == null || paths == null || paths.isEmpty()) return 0;
        String clean = cleanName(name);
        if (clean == null) return 0;
        synchronized (LOCK) {
            List<Playlist> stored = read(context);
            Playlist playlist = find(stored, clean);
            if (playlist == null) return 0;
            List<String> working = new ArrayList<>(playlist.paths);
            int added = 0;
            for (String path : paths) {
                if (path == null) continue;
                String p = path.trim();
                if (p.isEmpty() || working.contains(p)) continue;
                working.add(p);
                added++;
            }
            if (added > 0) {
                int index = stored.indexOf(playlist);
                stored.set(index, new Playlist(playlist.name, playlist.created, working));
                if (!write(context, stored)) return 0;
            }
            return added;
        }
    }

    public static boolean removeSong(Context context, String name, String path) {
        if (context == null || path == null) return false;
        String clean = cleanName(name);
        if (clean == null) return false;
        synchronized (LOCK) {
            List<Playlist> stored = read(context);
            Playlist playlist = find(stored, clean);
            if (playlist == null) return false;
            List<String> working = new ArrayList<>(playlist.paths);
            if (!working.remove(path)) return false;
            int index = stored.indexOf(playlist);
            stored.set(index, new Playlist(playlist.name, playlist.created, working));
            return write(context, stored);
        }
    }

    /** Copy of the stored song paths in playlist order. Never null. */
    public static List<String> songPaths(Context context, String name) {
        if (context == null) return new ArrayList<>();
        String clean = cleanName(name);
        if (clean == null) return new ArrayList<>();
        synchronized (LOCK) {
            Playlist playlist = find(read(context), clean);
            if (playlist == null) return new ArrayList<>();
            return new ArrayList<>(playlist.paths);
        }
    }

    public static int songCount(Context context, String name) {
        if (context == null) return 0;
        String clean = cleanName(name);
        if (clean == null) return 0;
        synchronized (LOCK) {
            Playlist playlist = find(read(context), clean);
            return playlist == null ? 0 : playlist.paths.size();
        }
    }

    // ------------------------------------------------------------- internal

    private static Playlist find(List<Playlist> stored, String name) {
        if (stored == null || name == null) return null;
        for (Playlist p : stored) {
            if (p.name.equals(name)) return p;
        }
        for (Playlist p : stored) {
            if (p.name.equalsIgnoreCase(name)) return p;
        }
        return null;
    }

    private static List<Playlist> read(Context context) {
        List<Playlist> result = new ArrayList<>();
        try {
            File file = fileFor(context);
            if (!file.isFile() || file.length() <= 0 || file.length() > MAX_FILE_BYTES) {
                return result;
            }
            String text = new String(readAll(file), StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) return result;
            JSONArray array = new JSONArray(text);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                String name = cleanName(obj.optString("name", ""));
                if (name == null) continue;
                boolean duplicate = false;
                for (Playlist p : result) {
                    if (p.name.equalsIgnoreCase(name)) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate) continue;
                long created = obj.optLong("created", 0L);
                List<String> paths = new ArrayList<>();
                JSONArray songs = obj.optJSONArray("songs");
                if (songs != null) {
                    for (int j = 0; j < songs.length(); j++) {
                        String raw = songs.optString(j, null);
                        if (raw == null) continue;
                        String path = raw.trim();
                        if (!path.isEmpty() && !paths.contains(path)) {
                            paths.add(path);
                        }
                    }
                }
                result.add(new Playlist(name, created, paths));
            }
        } catch (Exception e) {
            return new ArrayList<>();
        }
        return result;
    }

    private static boolean write(Context context, List<Playlist> playlists) {
        try {
            JSONArray array = new JSONArray();
            for (Playlist p : playlists) {
                JSONObject obj = new JSONObject();
                obj.put("name", p.name);
                obj.put("created", p.created);
                JSONArray songs = new JSONArray();
                for (String path : p.paths) {
                    songs.put(path);
                }
                obj.put("songs", songs);
                array.put(obj);
            }
            byte[] data = array.toString().getBytes(StandardCharsets.UTF_8);
            File file = fileFor(context);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            File tmp = new File(file.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
                out.flush();
            }
            if (tmp.renameTo(file)) return true;
            file.delete();
            if (tmp.renameTo(file)) return true;
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(data);
                out.flush();
            }
            tmp.delete();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] readAll(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static File fileFor(Context context) {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        return new File(app.getFilesDir(), FILE_NAME);
    }

    private static String cleanName(String name) {
        if (name == null) return null;
        String s = name.trim();
        if (s.isEmpty()) return null;
        if (s.length() > MAX_NAME_LENGTH) {
            s = s.substring(0, MAX_NAME_LENGTH).trim();
        }
        return s.isEmpty() ? null : s;
    }
}
