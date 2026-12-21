package com.sladedroid.core;

/** Sprite / HUD helpers shared by the offset editor (ported from the Sprite Offset app). */
public final class SpriteTools {
    private SpriteTools() {}
    public static final int SPRITE = 0, HUD = 1;
    public static final float SCREEN_W = 320f, SCREEN_H = 200f, CENTER_X = 160f, STATUS_BAR_Y = 168f;

    /**
     * Guesses whether a patch is a world sprite or a first-person HUD graphic from its ORIGINAL offsets.
     * World sprites put the origin near the horizontal centre / bottom edge; HUD graphics are positioned on the
     * 320x200 screen (centre near x=160, bottom near the status bar at y=168). Ambiguous -> SPRITE.
     */
    public static int classify(int w, int h, int ox, int oy) {
        if (w <= 0 || h <= 0) return SPRITE;
        float tx = Math.max(14f, w * 0.35f), ty = Math.max(18f, h * 0.35f);
        float sx = (ox - w / 2f) / tx, sy = (oy - (float) h) / ty;
        float sprite = sx * sx + sy * sy;
        float hx = (-ox + w / 2f - CENTER_X) / 48f, hy = (-oy + h - STATUS_BAR_Y) / 36f;
        float hud = hx * hx + hy * hy;
        return hud <= 2.25f && hud + 0.75f < sprite ? HUD : SPRITE;
    }

    /**
     * Replaces every pixel whose RGB is within tolerance (0..100 %) of {@code src} by {@code repl}'s RGB, scaling the
     * pixel's own alpha by repl's alpha. Fully transparent pixels are skipped. Returns the number of changed pixels.
     */
    public static int replaceColors(int[] px, int src, int repl, int tolPercent) {
        int tol = Math.max(0, Math.min(100, tolPercent)) * 255 / 100;
        int sr = (src >>> 16) & 255, sg = (src >>> 8) & 255, sb = src & 255;
        int ra = (repl >>> 24) & 255, rr = (repl >>> 16) & 255, rg = (repl >>> 8) & 255, rb = repl & 255;
        int n = 0;
        for (int i = 0; i < px.length; i++) {
            int p = px[i], a = p >>> 24;
            if (a == 0) continue;
            if (Math.abs(((p >>> 16) & 255) - sr) <= tol && Math.abs(((p >>> 8) & 255) - sg) <= tol && Math.abs((p & 255) - sb) <= tol) {
                int na = (a * ra + 127) / 255;
                int q = (na << 24) | (rr << 16) | (rg << 8) | rb;
                if (q != p) { px[i] = q; n++; }
            }
        }
        return n;
    }

    /** Doom patch header offsets are signed 16-bit. */
    public static int clampPatch(int v) { return Math.max(-32768, Math.min(32767, v)); }
}
