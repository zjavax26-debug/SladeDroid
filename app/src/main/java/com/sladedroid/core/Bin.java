package com.sladedroid.core;

import java.nio.charset.StandardCharsets;

/** Little-endian helpers. */
public final class Bin {
    private Bin() {}
    public static int u16(byte[] b, int o) { return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8); }
    public static int s16(byte[] b, int o) { return (short) u16(b, o); }
    public static int i32(byte[] b, int o) { return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8) | ((b[o + 2] & 0xff) << 16) | ((b[o + 3] & 0xff) << 24); }
    public static void p16(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); }
    public static void p32(byte[] b, int o, int v) { p16(b, o, v); p16(b, o + 2, v >> 16); }
    public static String name8(byte[] b, int o) {
        int e = o;
        while (e < o + 8 && e < b.length && b[e] != 0) e++;
        return new String(b, o, e - o, StandardCharsets.ISO_8859_1);
    }
    public static void putName8(byte[] b, int o, String s) {
        byte[] n = s.getBytes(StandardCharsets.ISO_8859_1);
        for (int i = 0; i < 8; i++) b[o + i] = i < n.length ? n[i] : 0;
    }
}
