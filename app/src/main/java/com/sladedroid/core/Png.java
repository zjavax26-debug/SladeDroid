package com.sladedroid.core;

import java.io.ByteArrayOutputStream;
import java.util.zip.CRC32;

/**
 * PNG helpers for Doom ports: reads/writes the private "grAb" chunk (ZDoom / SLADE sprite offsets).
 * grAb holds two signed big-endian 32-bit ints (X, Y) and sits between IHDR and the first IDAT.
 */
public final class Png {
    private Png() {}
    private static final byte[] SIG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    public static boolean isPng(byte[] b) {
        if (b == null || b.length < 8) return false;
        for (int i = 0; i < 8; i++) if (b[i] != SIG[i]) return false;
        return true;
    }

    static long u32(byte[] b, int o) { return ((b[o] & 0xffL) << 24) | ((b[o + 1] & 0xffL) << 16) | ((b[o + 2] & 0xffL) << 8) | (b[o + 3] & 0xffL); }
    static int i32(byte[] b, int o) { return (int) u32(b, o); }
    static boolean is(byte[] b, int o, String t) {
        if (o < 0 || o + 4 > b.length) return false;
        for (int i = 0; i < 4; i++) if (b[o + i] != (byte) t.charAt(i)) return false;
        return true;
    }

    /** {x, y} from grAb, or null when the PNG has none (stale CRCs are tolerated, like SLADE does). */
    public static int[] readOffsets(byte[] png) {
        if (!isPng(png)) return null;
        int p = 8;
        while (p <= png.length - 12) {
            long len = u32(png, p);
            if (len > Integer.MAX_VALUE) return null;
            long end = (long) p + 12 + len;
            if (end > png.length) return null;
            if (is(png, p + 4, "grAb")) return len < 8 ? null : new int[]{i32(png, p + 8), i32(png, p + 12)};
            if (is(png, p + 4, "IDAT")) return null;
            p = (int) end;
        }
        return null;
    }

    /** {width, height} from IHDR, or null. */
    public static int[] size(byte[] png) {
        if (!isPng(png) || png.length < 24 || !is(png, 12, "IHDR")) return null;
        return new int[]{i32(png, 16), i32(png, 20)};
    }

    /** Copy of the PNG with its grAb chunk replaced (or inserted before the first IDAT). */
    public static byte[] withOffsets(byte[] png, int ox, int oy) {
        if (!isPng(png)) throw new IllegalArgumentException("Not a PNG file");
        ByteArrayOutputStream o = new ByteArrayOutputStream(png.length + 20);
        o.write(SIG, 0, 8);
        int p = 8;
        boolean done = false;
        while (p <= png.length - 12) {
            long len = u32(png, p);
            if (len > Integer.MAX_VALUE) throw new IllegalArgumentException("PNG chunk too large");
            long endL = (long) p + 12 + len;
            if (endL > png.length) throw new IllegalArgumentException("Truncated PNG chunk");
            int end = (int) endL;
            if (is(png, p + 4, "IDAT") && !done) { o.write(grab(ox, oy), 0, 20); done = true; }
            if (!is(png, p + 4, "grAb")) o.write(png, p, end - p);
            p = end;
        }
        if (!done) throw new IllegalArgumentException("PNG has no IDAT chunk");
        if (p != png.length) throw new IllegalArgumentException("Trailing data after PNG");
        return o.toByteArray();
    }

    static byte[] grab(int ox, int oy) {
        byte[] c = new byte[20];
        c[3] = 8;
        c[4] = 'g'; c[5] = 'r'; c[6] = 'A'; c[7] = 'b';
        be32(c, 8, ox); be32(c, 12, oy);
        CRC32 crc = new CRC32();
        crc.update(c, 4, 12);
        be32(c, 16, (int) crc.getValue());
        return c;
    }

    static void be32(byte[] b, int o, int v) { b[o] = (byte) (v >>> 24); b[o + 1] = (byte) (v >>> 16); b[o + 2] = (byte) (v >>> 8); b[o + 3] = (byte) v; }
}
