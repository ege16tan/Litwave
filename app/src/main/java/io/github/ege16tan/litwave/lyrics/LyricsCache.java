package io.github.ege16tan.litwave.lyrics;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Small disk + memory cache for online lyrics. Pure Java, no Android classes.
 * Positive hits are kept for 30 days, "not found" markers for 6 hours.
 */
final class LyricsCache {

    static final long POSITIVE_TTL_MS = 30L * 24L * 60L * 60L * 1000L;
    static final long MISS_TTL_MS = 6L * 60L * 60L * 1000L;
    private static final int MAX_MEMORY_ENTRIES = 20;
    private static final int MAX_DISK_FILES = 200;
    private static final int MAX_TEXT_BYTES = 512 * 1024;
    private static final String MAGIC = "LRCLIB1";
    private static final String POSITIVE_SUFFIX = ".cache";
    private static final String MISS_SUFFIX = ".miss";

    static final class CacheEntry {
        final boolean miss;
        final String text;
        final String trackName;
        final String artistName;
        final long storedAt;

        CacheEntry(boolean miss, String text, String trackName, String artistName, long storedAt) {
            this.miss = miss;
            this.text = text == null ? "" : text;
            this.trackName = trackName == null ? "" : trackName;
            this.artistName = artistName == null ? "" : artistName;
            this.storedAt = storedAt;
        }

        boolean isExpired(long now) {
            long ttl = miss ? MISS_TTL_MS : POSITIVE_TTL_MS;
            return now - storedAt > ttl;
        }
    }

    private final File dir;
    private final Map<String, CacheEntry> memory = new LinkedHashMap<String, CacheEntry>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, CacheEntry> eldest) {
            return size() > MAX_MEMORY_ENTRIES;
        }
    };

    LyricsCache(File dir) {
        this.dir = dir;
    }

    static String keyFor(String artist, String title, long durationMs) {
        String a = normalize(artist);
        String t = normalize(title);
        String d = durationMs > 0
                ? String.valueOf(Math.max(1L, Math.round(durationMs / 1000.0)))
                : "-";
        return sha1(a + "|" + t + "|" + d);
    }

    synchronized CacheEntry get(String key) {
        if (key == null) return null;
        long now = System.currentTimeMillis();
        CacheEntry mem = memory.get(key);
        if (mem != null) {
            if (mem.isExpired(now)) {
                memory.remove(key);
            } else {
                return mem;
            }
        }
        if (dir == null) return null;
        CacheEntry disk = readPositive(key, now);
        if (disk == null) disk = readMiss(key, now);
        if (disk != null) memory.put(key, disk);
        return disk;
    }

    synchronized void putFound(String key, String text, String trackName, String artistName) {
        if (key == null || text == null) return;
        String clean = cleanText(text);
        if (clean.isEmpty()) return;
        long now = System.currentTimeMillis();
        CacheEntry entry = new CacheEntry(false, clean, singleLine(trackName), singleLine(artistName), now);
        memory.put(key, entry);
        if (dir == null) return;
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            new File(dir, key + MISS_SUFFIX).delete();
            File target = new File(dir, key + POSITIVE_SUFFIX);
            File tmp = new File(dir, key + ".tmp");
            byte[] body = (MAGIC + "\n" + entry.trackName + "\n" + entry.artistName + "\n" + clean)
                    .getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(body);
            }
            if (!tmp.renameTo(target)) {
                target.delete();
                if (!tmp.renameTo(target)) {
                    tmp.delete();
                    return;
                }
            }
            prune();
        } catch (Exception ignored) {
        }
    }

    synchronized void putMiss(String key) {
        if (key == null) return;
        long now = System.currentTimeMillis();
        memory.put(key, new CacheEntry(true, "", "", "", now));
        if (dir == null) return;
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            new File(dir, key + POSITIVE_SUFFIX).delete();
            File target = new File(dir, key + MISS_SUFFIX);
            File tmp = new File(dir, key + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(MAGIC.getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(target)) {
                target.delete();
                if (!tmp.renameTo(target)) tmp.delete();
            }
            prune();
        } catch (Exception ignored) {
        }
    }

    private CacheEntry readPositive(String key, long now) {
        File f = new File(dir, key + POSITIVE_SUFFIX);
        if (!f.isFile()) return null;
        long modified = f.lastModified();
        if (modified <= 0) modified = now;
        if (now - modified > POSITIVE_TTL_MS) {
            f.delete();
            return null;
        }
        if (f.length() <= 0 || f.length() > MAX_TEXT_BYTES + 4096) {
            f.delete();
            return null;
        }
        try {
            byte[] bytes = readFile(f);
            if (bytes == null) return null;
            String all = new String(bytes, StandardCharsets.UTF_8);
            int p1 = all.indexOf('\n');
            if (p1 < 0 || !MAGIC.equals(all.substring(0, p1).trim())) {
                f.delete();
                return null;
            }
            int p2 = all.indexOf('\n', p1 + 1);
            if (p2 < 0) return null;
            int p3 = all.indexOf('\n', p2 + 1);
            if (p3 < 0) return null;
            String track = all.substring(p1 + 1, p2).trim();
            String artist = all.substring(p2 + 1, p3).trim();
            String body = all.substring(p3 + 1);
            if (body.trim().isEmpty()) return null;
            CacheEntry e = new CacheEntry(false, body, track, artist, modified);
            memory.put(key, e);
            return e;
        } catch (Exception e) {
            f.delete();
            return null;
        }
    }

    private CacheEntry readMiss(String key, long now) {
        File f = new File(dir, key + MISS_SUFFIX);
        if (!f.isFile()) return null;
        long modified = f.lastModified();
        if (modified <= 0) modified = now;
        if (now - modified > MISS_TTL_MS) {
            f.delete();
            return null;
        }
        CacheEntry e = new CacheEntry(true, "", "", "", modified);
        memory.put(key, e);
        return e;
    }

    private void prune() {
        try {
            File[] files = dir.listFiles();
            if (files == null) return;
            List<File> entries = new ArrayList<>();
            for (File f : files) {
                String name = f.getName();
                if (name.endsWith(POSITIVE_SUFFIX) || name.endsWith(MISS_SUFFIX)) {
                    entries.add(f);
                }
            }
            if (entries.size() <= MAX_DISK_FILES) return;
            entries.sort(Comparator.comparingLong(File::lastModified));
            int remove = entries.size() - MAX_DISK_FILES;
            for (int i = 0; i < remove; i++) {
                entries.get(i).delete();
            }
        } catch (Exception ignored) {
        }
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String singleLine(String value) {
        if (value == null) return "";
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static String cleanText(String text) {
        String s = text;
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        return s.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String sha1(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(raw.hashCode());
        }
    }

    private static byte[] readFile(File file) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_TEXT_BYTES + 4096) return null;
                out.write(buf, 0, n);
            }
        } catch (IOException e) {
            return null;
        }
        return out.toByteArray();
    }
}
