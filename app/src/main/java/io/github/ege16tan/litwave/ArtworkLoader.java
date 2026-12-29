package io.github.ege16tan.litwave;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Loads embedded cover art. Memory LRU cache plus a disk cache of small
 * JPEG copies, so lists do not keep full-size covers in memory.
 */
public final class ArtworkLoader {

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> MEMORY = createCache();
    private static final Object DISK_LOCK = new Object();
    private static final AtomicInteger WRITE_COUNTER = new AtomicInteger();
    private static final int MAX_DISK_FILES = 500;

    private ArtworkLoader() {
    }

    private static LruCache<String, Bitmap> createCache() {
        int maxKb = (int) Math.min(24L * 1024L, Runtime.getRuntime().maxMemory() / 1024L / 8L);
        if (maxKb < 4 * 1024) maxKb = 4 * 1024;
        return new LruCache<String, Bitmap>(maxKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public static int thumbPx(Context context) {
        int px = Math.round(84f * context.getResources().getDisplayMetrics().density);
        return Math.max(96, Math.min(160, px));
    }

    public static int largePx(Context context) {
        int px = Math.round(320f * context.getResources().getDisplayMetrics().density);
        return Math.max(384, Math.min(720, px));
    }

    /**
     * Shows the cover for the song in the given view. The fallback is visible until the
     * cover is loaded. fallbackPaddingPx = 0 shows only the background gradient.
     */
    public static void bind(Context context, Song song, ImageView view, int sizePx, int fallbackBgRes, int fallbackPaddingPx) {
        if (view == null) return;
        if (song == null || song.path == null) {
            showFallback(view, fallbackBgRes, fallbackPaddingPx);
            view.setTag("");
            return;
        }
        final Context app = context.getApplicationContext();
        final String key = keyFor(song, sizePx);
        view.setTag(key);
        Bitmap cached = MEMORY.get(key);
        if (cached != null) {
            showBitmap(view, cached);
            return;
        }
        showFallback(view, fallbackBgRes, fallbackPaddingPx);
        EXECUTOR.execute(() -> {
            final Bitmap bmp = loadBlocking(app, song, sizePx);
            if (bmp == null) return;
            MAIN.post(() -> {
                if (key.equals(view.getTag())) {
                    showBitmap(view, bmp);
                }
            });
        });
    }

    /** Blocking load; call from a background thread (used for the notification). */
    public static Bitmap loadBitmap(Context context, Song song, int sizePx) {
        if (context == null || song == null || song.path == null) return null;
        return loadBlocking(context.getApplicationContext(), song, sizePx);
    }

    public static void showFallback(ImageView view, int bgRes, int pad) {
        view.setPadding(pad, pad, pad, pad);
        view.setImageTintList(null);
        if (pad > 0) {
            view.setImageResource(R.drawable.ic_music_note);
            view.setImageTintList(ColorStateList.valueOf(0xE0FFFFFF));
        } else {
            view.setImageDrawable(null);
        }
        view.setBackgroundResource(bgRes);
    }

    private static void showBitmap(ImageView view, Bitmap bmp) {
        view.setPadding(0, 0, 0, 0);
        view.setImageTintList(null);
        view.setImageDrawable(null);
        view.setBackgroundColor(0xFF1A1210);
        view.setImageBitmap(bmp);
    }

    private static String keyFor(Song song, int sizePx) {
        String raw = song.path + "|" + song.fileSize + "|" + song.modified + "|" + sizePx;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(raw.hashCode()) + "-" + sizePx;
        }
    }

    private static Bitmap loadBlocking(Context app, Song song, int sizePx) {
        String key = keyFor(song, sizePx);
        Bitmap cached = MEMORY.get(key);
        if (cached != null) return cached;
        File dir = new File(app.getCacheDir(), "artwork");
        File disk = new File(dir, key + ".img");
        if (disk.exists()) {
            if (disk.length() == 0) return null;
            Bitmap fromDisk = decodeFile(disk, sizePx);
            if (fromDisk != null) {
                MEMORY.put(key, fromDisk);
                return fromDisk;
            }
        }
        Bitmap bmp = extract(song.path, sizePx);
        synchronized (DISK_LOCK) {
            try {
                if (!dir.exists()) dir.mkdirs();
                if (bmp == null) {
                    if (!disk.exists()) disk.createNewFile();
                } else {
                    File tmp = new File(dir, key + ".tmp");
                    try (FileOutputStream out = new FileOutputStream(tmp)) {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 86, out);
                    }
                    if (!tmp.renameTo(disk)) tmp.delete();
                    if (WRITE_COUNTER.incrementAndGet() % 40 == 0) prune(dir);
                }
            } catch (Exception ignored) {
            }
        }
        if (bmp != null) MEMORY.put(key, bmp);
        return bmp;
    }

    private static void prune(File dir) {
        File[] files = dir.listFiles();
        if (files == null || files.length <= MAX_DISK_FILES) return;
        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        int remove = files.length - MAX_DISK_FILES / 2;
        for (int i = 0; i < remove && i < files.length; i++) {
            files[i].delete();
        }
    }

    private static Bitmap decodeFile(File file, int sizePx) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), bounds);
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            if (maxDim <= 0) return null;
            int sample = 1;
            while (maxDim / (sample * 2) >= sizePx) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            if (sizePx <= 256) opts.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(file.getPath(), opts);
            return scaleDown(b, sizePx);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private static Bitmap extract(String path, int sizePx) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(path);
            byte[] picture = retriever.getEmbeddedPicture();
            if (picture == null || picture.length == 0) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(picture, 0, picture.length, bounds);
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            if (maxDim <= 0) return null;
            int sample = 1;
            while (maxDim / (sample * 2) >= sizePx) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            if (sizePx <= 256) opts.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeByteArray(picture, 0, picture.length, opts);
            return scaleDown(b, sizePx);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    private static Bitmap scaleDown(Bitmap b, int sizePx) {
        if (b == null) return null;
        int w = b.getWidth();
        int h = b.getHeight();
        int big = Math.max(w, h);
        if (big <= sizePx) return b;
        float scale = (float) sizePx / big;
        int nw = Math.max(1, Math.round(w * scale));
        int nh = Math.max(1, Math.round(h * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(b, nw, nh, true);
        if (scaled != b) b.recycle();
        return scaled;
    }
}
