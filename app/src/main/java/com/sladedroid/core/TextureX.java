package com.sladedroid.core;

import java.util.ArrayList;

/** PNAMES + TEXTURE1/2 (Doom format) parsing, rendering and ZDoom TEXTURES export. */
public final class TextureX {
    private TextureX() {}
    public static class Patch { public String name; public int x, y, idx; }
    public static class Tex { public String name; public int w, h; public final ArrayList<Patch> patches = new ArrayList<>(); }
    public interface Src { byte[] patch(String name); }

    public static String[] pnames(byte[] d) {
        if (d == null || d.length < 4) return new String[0];
        int n = Math.max(0, Math.min(Bin.i32(d, 0), (d.length - 4) / 8));
        String[] r = new String[n];
        for (int i = 0; i < n; i++) r[i] = Bin.name8(d, 4 + 8 * i);
        return r;
    }

    public static ArrayList<Tex> parse(byte[] d, String[] pn) {
        ArrayList<Tex> r = new ArrayList<>();
        if (d == null || d.length < 4) return r;
        int n = Bin.i32(d, 0);
        for (int i = 0; i < n && 4 + 4 * i + 4 <= d.length; i++) {
            int o = Bin.i32(d, 4 + 4 * i);
            if (o < 0 || o + 22 > d.length) continue;
            Tex t = new Tex();
            t.name = Bin.name8(d, o); t.w = Bin.s16(d, o + 12); t.h = Bin.s16(d, o + 14);
            int pc = Bin.u16(d, o + 20);
            for (int k = 0; k < pc && o + 22 + 10 * k + 10 <= d.length; k++) {
                int q = o + 22 + 10 * k;
                Patch p = new Patch();
                p.x = Bin.s16(d, q); p.y = Bin.s16(d, q + 2); p.idx = Bin.u16(d, q + 4);
                p.name = p.idx < pn.length ? pn[p.idx] : "?" + p.idx;
                t.patches.add(p);
            }
            r.add(t);
        }
        return r;
    }

    public static int[] render(Tex t, Src src, int[] pal) {
        if (t.w <= 0 || t.h <= 0 || (long) t.w * t.h > 4_000_000) return new int[0];
        int[] out = new int[t.w * t.h];
        for (Patch p : t.patches) {
            byte[] pd = src.patch(p.name);
            if (pd == null) continue;
            Gfx.Img im = Gfx.decodePic(pd, pal);
            if (im == null) continue;
            for (int y = 0; y < im.h; y++) {
                int dy = p.y + y;
                if (dy < 0 || dy >= t.h) continue;
                for (int x = 0; x < im.w; x++) {
                    int dx = p.x + x;
                    if (dx < 0 || dx >= t.w) continue;
                    int px = im.px[y * im.w + x];
                    if (px != 0) out[dy * t.w + dx] = px;
                }
            }
        }
        return out;
    }

    public static String toZdoom(ArrayList<Tex> l) {
        StringBuilder sb = new StringBuilder();
        for (Tex t : l) {
            sb.append("Texture \"").append(t.name).append("\", ").append(t.w).append(", ").append(t.h).append("\n{\n");
            for (Patch p : t.patches) sb.append("\tPatch \"").append(p.name).append("\", ").append(p.x).append(", ").append(p.y).append("\n");
            sb.append("}\n\n");
        }
        return sb.toString();
    }
}
