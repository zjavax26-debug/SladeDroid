package com.sladedroid.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/** Doom MUS -> Standard MIDI File (format 0). */
public final class Mus {
    private Mus() {}

    static final int[] CTL = {-1, 0, 1, 7, 10, 11, 91, 93, 64, 67};
    static final int[] SYS = {120, 123, 126, 127, 121};

    static class Tr {
        final ByteArrayOutputStream o = new ByteArrayOutputStream();
        int delta;
        void vlq(int v) {
            int buf = v & 0x7f;
            while ((v >>= 7) > 0) { buf <<= 8; buf |= 0x80 | (v & 0x7f); }
            while (true) { o.write(buf & 0xff); if ((buf & 0x80) != 0) buf >>= 8; else break; }
        }
        void ev(int... b) { vlq(delta); delta = 0; for (int x : b) o.write(x); }
    }

    public static byte[] toMidi(byte[] m) throws IOException {
        if (m.length < 16 || m[0] != 'M' || m[1] != 'U' || m[2] != 'S') throw new IOException("Not a MUS lump");
        int p = Bin.u16(m, 6);
        Tr t = new Tr();
        t.ev(0xFF, 0x51, 3, 0x07, 0xA1, 0x20);
        int[] map = new int[16], vol = new int[16];
        Arrays.fill(map, -1); Arrays.fill(vol, 127);
        map[15] = 9;
        int next = 0;
        boolean done = false;
        try {
            while (!done && p < m.length) {
                int ev = m[p++] & 0xff;
                boolean last = (ev & 0x80) != 0;
                int type = (ev >> 4) & 7, mc = ev & 15;
                if (map[mc] < 0) { if (next == 9) next++; map[mc] = Math.min(next++, 15); }
                int ch = map[mc];
                switch (type) {
                    case 0: t.ev(0x80 | ch, m[p++] & 0x7f, 0); break;
                    case 1: {
                        int b = m[p++] & 0xff;
                        if ((b & 0x80) != 0) vol[mc] = m[p++] & 0x7f;
                        t.ev(0x90 | ch, b & 0x7f, vol[mc]);
                        break;
                    }
                    case 2: { int bend = (m[p++] & 0xff) << 6; t.ev(0xE0 | ch, bend & 0x7f, (bend >> 7) & 0x7f); break; }
                    case 3: { int c = (m[p++] & 0x7f) - 10; if (c >= 0 && c < SYS.length) t.ev(0xB0 | ch, SYS[c], 0); break; }
                    case 4: {
                        int c = m[p++] & 0x7f, v = m[p++] & 0x7f;
                        if (c == 0) t.ev(0xC0 | ch, v);
                        else if (c < CTL.length) t.ev(0xB0 | ch, CTL[c], v);
                        break;
                    }
                    case 6: done = true; break;
                    default: break;
                }
                if (last && !done) {
                    int d = 0, b;
                    do { b = m[p++] & 0xff; d = (d << 7) | (b & 0x7f); } while ((b & 0x80) != 0);
                    t.delta += d;
                }
            }
        } catch (ArrayIndexOutOfBoundsException ignored) { /* truncated lump: keep what we have */ }
        t.ev(0xFF, 0x2F, 0);
        byte[] tr = t.o.toByteArray();
        byte[] out = new byte[14 + 8 + tr.length];
        byte[] hd = {'M', 'T', 'h', 'd', 0, 0, 0, 6, 0, 0, 0, 1, 0, 70, 'M', 'T', 'r', 'k'};
        System.arraycopy(hd, 0, out, 0, hd.length);
        out[18] = (byte) (tr.length >>> 24); out[19] = (byte) (tr.length >>> 16); out[20] = (byte) (tr.length >>> 8); out[21] = (byte) tr.length;
        System.arraycopy(tr, 0, out, 22, tr.length);
        return out;
    }
}
