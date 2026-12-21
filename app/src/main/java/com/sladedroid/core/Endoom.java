package com.sladedroid.core;

/** ENDOOM (80x25 text-mode screen) helpers: IBM CP437 glyph table and the 16 VGA colours. */
public final class Endoom {
    private Endoom() {}
    public static final int COLS = 80, ROWS = 25, SIZE = COLS * ROWS * 2;

    /** Unicode glyph for each CP437 code (0x01..0x1F and 0x7F use the graphic symbols, as on a VGA card). */
    public static final String CP437 = "\u0000\u263a\u263b\u2665\u2666\u2663\u2660\u2022\u25d8\u25cb\u25d9\u2642\u2640\u266a\u266b\u263c\u25ba\u25c4\u2195\u203c\u00b6\u00a7\u25ac\u21a8\u2191\u2193\u2192\u2190\u221f\u2194\u25b2\u25bc !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u2302\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00a2\u00a3\u00a5\u20a7\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u2310\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580\u03b1\u00df\u0393\u03c0\u03a3\u03c3\u00b5\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u03c6\u03b5\u2229\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u00a0";

    /** Standard VGA text palette (ARGB). */
    public static final int[] VGA = {
        0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA, 0xFFAA0000, 0xFFAA00AA, 0xFFAA5500, 0xFFAAAAAA,
        0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, 0xFFFFFFFF};

    public static boolean valid(byte[] d) { return d != null && d.length >= SIZE; }
    public static char glyph(byte[] d, int cell) { return CP437.charAt(d[cell * 2] & 0xff); }
    public static int fg(byte[] d, int cell) { return d[cell * 2 + 1] & 0x0f; }
    public static int bg(byte[] d, int cell) { return (d[cell * 2 + 1] >> 4) & 0x07; }
    public static boolean blink(byte[] d, int cell) { return (d[cell * 2 + 1] & 0x80) != 0; }

    /** Plain text of the screen (trailing blanks trimmed), one line per row. */
    public static String text(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < ROWS; r++) {
            int end = COLS;
            while (end > 0 && (d[(r * COLS + end - 1) * 2] & 0xff) <= 0x20) end--;
            for (int c = 0; c < end; c++) { int b = d[(r * COLS + c) * 2] & 0xff; sb.append(b == 0 ? ' ' : CP437.charAt(b)); }
            sb.append('\n');
        }
        return sb.toString();
    }
}
