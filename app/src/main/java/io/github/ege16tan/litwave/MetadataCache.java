package io.github.ege16tan.litwave;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stores parsed tags per audio file (path + size + modified time).
 * Unchanged files are not parsed again on the next scan.
 */
final class MetadataCache extends SQLiteOpenHelper {

    private static final String DB_NAME = "litwave_metadata.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "meta";

    MetadataCache(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "path TEXT PRIMARY KEY,"
                + "size INTEGER,"
                + "modified INTEGER,"
                + "title TEXT,"
                + "artist TEXT,"
                + "album TEXT,"
                + "album_artist TEXT,"
                + "track INTEGER,"
                + "disc INTEGER,"
                + "year INTEGER,"
                + "genre TEXT,"
                + "duration INTEGER,"
                + "format TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }

    static final class Entry {
        long size;
        long modified;
        AudioTags tags;
    }

    static Map<String, Entry> loadAll(Context context) {
        Map<String, Entry> map = new HashMap<>();
        MetadataCache helper = new MetadataCache(context);
        try (Cursor c = helper.getReadableDatabase().query(TABLE, null, null, null, null, null, null)) {
            int pathIdx = c.getColumnIndexOrThrow("path");
            int sizeIdx = c.getColumnIndexOrThrow("size");
            int modIdx = c.getColumnIndexOrThrow("modified");
            int titleIdx = c.getColumnIndexOrThrow("title");
            int artistIdx = c.getColumnIndexOrThrow("artist");
            int albumIdx = c.getColumnIndexOrThrow("album");
            int albumArtistIdx = c.getColumnIndexOrThrow("album_artist");
            int trackIdx = c.getColumnIndexOrThrow("track");
            int discIdx = c.getColumnIndexOrThrow("disc");
            int yearIdx = c.getColumnIndexOrThrow("year");
            int genreIdx = c.getColumnIndexOrThrow("genre");
            int durationIdx = c.getColumnIndexOrThrow("duration");
            int formatIdx = c.getColumnIndexOrThrow("format");
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.size = c.getLong(sizeIdx);
                e.modified = c.getLong(modIdx);
                AudioTags t = new AudioTags();
                t.title = str(c, titleIdx);
                t.artist = str(c, artistIdx);
                t.album = str(c, albumIdx);
                t.albumArtist = str(c, albumArtistIdx);
                t.track = c.getInt(trackIdx);
                t.disc = c.getInt(discIdx);
                t.year = c.getInt(yearIdx);
                t.genre = str(c, genreIdx);
                t.durationMs = c.getLong(durationIdx);
                t.format = str(c, formatIdx);
                e.tags = t;
                map.put(c.getString(pathIdx), e);
            }
        } catch (Exception ignored) {
        } finally {
            try {
                helper.close();
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    static void save(Context context, List<String> changedPaths, Map<String, Entry> changed, Set<String> seen) {
        if (changedPaths.isEmpty() && seen.isEmpty()) return;
        MetadataCache helper = new MetadataCache(context);
        try {
            SQLiteDatabase db = helper.getWritableDatabase();
            db.beginTransaction();
            try {
                for (String path : changedPaths) {
                    Entry e = changed.get(path);
                    if (e == null || e.tags == null) continue;
                    ContentValues v = new ContentValues();
                    v.put("path", path);
                    v.put("size", e.size);
                    v.put("modified", e.modified);
                    v.put("title", e.tags.title);
                    v.put("artist", e.tags.artist);
                    v.put("album", e.tags.album);
                    v.put("album_artist", e.tags.albumArtist);
                    v.put("track", e.tags.track);
                    v.put("disc", e.tags.disc);
                    v.put("year", e.tags.year);
                    v.put("genre", e.tags.genre);
                    v.put("duration", e.tags.durationMs);
                    v.put("format", e.tags.format);
                    db.insertWithOnConflict(TABLE, null, v, SQLiteDatabase.CONFLICT_REPLACE);
                }
                if (!changedPaths.isEmpty() || !seen.isEmpty()) {
                    List<String> stale = new ArrayList<>();
                    try (Cursor c = db.query(TABLE, new String[]{"path"}, null, null, null, null, null)) {
                        while (c.moveToNext()) {
                            String p = c.getString(0);
                            if (p != null && !seen.contains(p)) {
                                stale.add(p);
                            }
                        }
                    }
                    for (String p : stale) {
                        db.delete(TABLE, "path=?", new String[]{p});
                    }
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (Exception ignored) {
        } finally {
            try {
                helper.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static String str(Cursor c, int idx) {
        String s = c.getString(idx);
        return s == null ? "" : s;
    }
}
