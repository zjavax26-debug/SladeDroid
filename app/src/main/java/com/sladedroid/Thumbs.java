package com.sladedroid;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Async thumbnails for the file explorer (images and videos) with a small in-memory LRU cache. */
final class Thumbs {
    private Thumbs() {}
    interface Cb { void on(Bitmap b); }

    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);
    private static final Handler main = new Handler(Looper.getMainLooper());

    static boolean isImage(String n) {
        n = n.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif") || n.endsWith(".bmp") || n.endsWith(".webp");
    }

    static boolean wanted(File f) { return f.isFile() && (isImage(f.getName()) || VideoPanel.isVideo(f.getName())); }

    private static String key(File f, int px) { return f.getPath() + "|" + f.lastModified() + "|" + px; }

    static Bitmap peek(File f, int px) { return cache.get(key(f, px)); }

    static void load(File f, int px, Cb cb) {
        final String k = key(f, px);
        pool.execute(() -> {
            Bitmap out = cache.get(k);
            if (out == null) {
                try { out = make(f, px); } catch (Throwable ignored) { out = null; }
                if (out != null) cache.put(k, out);
            }
            final Bitmap res = out;
            if (res != null) main.post(() -> cb.on(res));
        });
    }

    private static Bitmap make(File f, int px) {
        if (VideoPanel.isVideo(f.getName())) return ThumbnailUtils.createVideoThumbnail(f.getPath(), MediaStore.Video.Thumbnails.MICRO_KIND);
        if (f.length() > 40L * 1024 * 1024) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int ss = 1;
        while (o.outWidth / (ss * 2) >= px && o.outHeight / (ss * 2) >= px) ss *= 2;
        o.inJustDecodeBounds = false; o.inSampleSize = ss;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) return null;
        float k = Math.min((float) px / b.getWidth(), (float) px / b.getHeight());
        if (k >= 1f) return b;                                                // small sprites: keep pixels, drawn without smoothing
        Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
        if (s != b) b.recycle();
        return s;
    }
}
