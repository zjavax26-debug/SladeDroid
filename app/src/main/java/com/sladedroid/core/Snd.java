package com.sladedroid.core;

import java.io.IOException;

/** DMX sound <-> WAV conversion. */
public final class Snd {
    private Snd() {}

    public static int dmxRate(byte[] d) { return Bin.u16(d, 2); }

    public static byte[] dmxToWav(byte[] d) {
        int rate = Bin.u16(d, 2);
        int cnt = Math.min(Bin.i32(d, 4), d.length - 8), start = 8;
        if (cnt > 32) { start = 24; cnt -= 32; }
        return wav(d, start, Math.max(cnt, 0), rate);
    }

    static byte[] wav(byte[] src, int off, int n, int rate) {
        byte[] w = new byte[44 + n];
        put(w, 0, "RIFF"); Bin.p32(w, 4, 36 + n); put(w, 8, "WAVE"); put(w, 12, "fmt ");
        Bin.p32(w, 16, 16); Bin.p16(w, 20, 1); Bin.p16(w, 22, 1); Bin.p32(w, 24, rate); Bin.p32(w, 28, rate);
        Bin.p16(w, 32, 1); Bin.p16(w, 34, 8); put(w, 36, "data"); Bin.p32(w, 40, n);
        System.arraycopy(src, off, w, 44, n);
        return w;
    }

    static void put(byte[] b, int o, String s) { for (int i = 0; i < s.length(); i++) b[o + i] = (byte) s.charAt(i); }

    /** PCM WAV (8/16 bit, any channels) -> DMX (mono 8-bit). */
    public static byte[] wavToDmx(byte[] w) throws IOException {
        if (w.length < 44 || w[0] != 'R' || w[8] != 'W') throw new IOException("Not a WAV file");
        int ch = 1, rate = 11025, bits = 8, fmt = 1, p = 12, dOff = -1, dLen = 0;
        while (p + 8 <= w.length) {
            String id = new String(w, p, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
            int sz = Bin.i32(w, p + 4);
            if (id.equals("fmt ")) { fmt = Bin.u16(w, p + 8); ch = Bin.u16(w, p + 10); rate = Bin.i32(w, p + 12); bits = Bin.u16(w, p + 22); }
            else if (id.equals("data")) { dOff = p + 8; dLen = Math.min(sz < 0 ? Integer.MAX_VALUE : sz, w.length - dOff); break; }
            p += 8 + sz + (sz & 1);
        }
        if (dOff < 0 || fmt != 1 || (bits != 8 && bits != 16) || ch < 1) throw new IOException("Unsupported WAV (use PCM 8/16 bit)");
        int bps = bits / 8, frames = dLen / (bps * ch);
        byte[] s = new byte[frames];
        for (int i = 0; i < frames; i++) {
            int sum = 0;
            for (int c = 0; c < ch; c++) {
                int q = dOff + (i * ch + c) * bps;
                sum += bits == 8 ? (w[q] & 0xff) : (((short) Bin.u16(w, q)) >> 8) + 128;
            }
            s[i] = (byte) (sum / ch);
        }
        byte[] o = new byte[8 + 32 + frames];
        Bin.p16(o, 0, 3); Bin.p16(o, 2, rate); Bin.p32(o, 4, frames + 32);
        byte first = frames > 0 ? s[0] : (byte) 128, last = frames > 0 ? s[frames - 1] : (byte) 128;
        for (int i = 0; i < 16; i++) { o[8 + i] = first; o[8 + 16 + frames + i] = last; }
        System.arraycopy(s, 0, o, 24, frames);
        return o;
    }
}
