package com.sladedroid.core;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;

/** Doom picture / flat / palette helpers. Pixels are ARGB ints; 0 = transparent. */
public final class Gfx {
    private Gfx() {}
    public static class Img { public int w, h, ox, oy; public int[] px; }

    public static int[] gray() {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) p[i] = 0xFF000000 | (i << 16) | (i << 8) | i;
        return p;
    }

    public static int count(byte[] pp) { return pp == null ? 1 : Math.max(1, pp.length / 768); }

    public static int[] palette(byte[] pp, int idx) {
        if (pp == null || pp.length < 768) return gray();
        int base = Math.max(0, Math.min(idx, pp.length / 768 - 1)) * 768;
        int[] p = new int[256];
        for (int i = 0; i < 256; i++)
            p[i] = 0xFF000000 | ((pp[base + i * 3] & 0xff) << 16) | ((pp[base + i * 3 + 1] & 0xff) << 8) | (pp[base + i * 3 + 2] & 0xff);
        return p;
    }

    public static Img decodePic(byte[] d, int[] pal) {
        if (d.length < 8) return null;
        int w = Bin.u16(d, 0), h = Bin.u16(d, 2);
        if (w < 1 || h < 1 || w > 4096 || h > 4096 || (long) w * h > 4_000_000 || d.length < 8 + 4 * w) return null;
        Img im = new Img();
        im.w = w; im.h = h; im.ox = Bin.s16(d, 4); im.oy = Bin.s16(d, 6);
        im.px = new int[w * h];
        for (int x = 0; x < w; x++) {
            int p = Bin.i32(d, 8 + 4 * x);
            while (p >= 0 && p + 3 < d.length) {
                int row = d[p] & 0xff;
                if (row == 0xff) break;
                int cnt = d[p + 1] & 0xff;
                p += 3;
                for (int k = 0; k < cnt && p < d.length; k++, p++) {
                    int y = row + k;
                    if (y < h) im.px[y * w + x] = pal[d[p] & 0xff];
                }
                p++;
            }
        }
        return im;
    }

    public static Img decodeFlat(byte[] d, int[] pal) {
        int w = 64, h;
        int s = (int) Math.round(Math.sqrt(d.length));
        if (d.length >= 4096 && s * s == d.length) { w = s; h = s; } else h = Math.max(1, d.length / 64);
        Img im = new Img();
        im.w = w; im.h = h; im.px = new int[w * h];
        for (int i = 0; i < w * h && i < d.length; i++) im.px[i] = pal[d[i] & 0xff];
        return im;
    }

    public static int nearest(int[] pal, int argb, HashMap<Integer, Integer> cache) {
        int key = argb & 0xFFFFFF;
        Integer c = cache.get(key);
        if (c != null) return c;
        int r = (key >> 16) & 255, g = (key >> 8) & 255, b = key & 255, best = 0;
        long bd = Long.MAX_VALUE;
        for (int i = 0; i < 256; i++) {
            int dr = r - ((pal[i] >> 16) & 255), dg = g - ((pal[i] >> 8) & 255), db = b - (pal[i] & 255);
            long dd = (long) dr * dr + (long) dg * dg + (long) db * db;
            if (dd < bd) { bd = dd; best = i; if (dd == 0) break; }
        }
        cache.put(key, best);
        return best;
    }

    public static byte[] encodePic(int[] px, int w, int h, int ox, int oy, int[] pal) {
        HashMap<Integer, Integer> cache = new HashMap<>();
        ByteArrayOutputStream cols = new ByteArrayOutputStream();
        int[] offs = new int[w];
        int base = 8 + 4 * w;
        for (int x = 0; x < w; x++) {
            offs[x] = base + cols.size();
            int y = 0;
            while (y < h) {
                if ((px[y * w + x] >>> 24) < 128) { y++; continue; }
                int s = y;
                while (y < h && y - s < 128 && (px[y * w + x] >>> 24) >= 128) y++;
                cols.write(s); cols.write(y - s); cols.write(0);
                for (int k = s; k < y; k++) cols.write(nearest(pal, px[k * w + x], cache));
                cols.write(0);
            }
            cols.write(0xff);
        }
        byte[] out = new byte[base + cols.size()];
        Bin.p16(out, 0, w); Bin.p16(out, 2, h); Bin.p16(out, 4, ox); Bin.p16(out, 6, oy);
        for (int x = 0; x < w; x++) Bin.p32(out, 8 + 4 * x, offs[x]);
        System.arraycopy(cols.toByteArray(), 0, out, base, cols.size());
        return out;
    }

    public static byte[] encodeFlat(int[] px, int w, int h, int[] pal) {
        HashMap<Integer, Integer> cache = new HashMap<>();
        byte[] o = new byte[w * h];
        for (int i = 0; i < o.length; i++) o[i] = (byte) nearest(pal, px[i], cache);
        return o;
    }
}
