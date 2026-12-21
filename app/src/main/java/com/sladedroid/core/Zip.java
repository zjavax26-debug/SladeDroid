package com.sladedroid.core;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;

/**
 * Small, tolerant ZIP reader/writer used for PK3/PK7-style archives.
 *
 * Why not java.util.zip.ZipFile?  Old SLADE versions wrote archives that contain the SAME path more than once.
 * Android's ZipFile throws "Duplicate entry name" on those, and ZipFile.getEntry(name) can only ever return one of the
 * copies, so even where it opens, the second copy would be read (and saved) with the first copy's data.
 * Here every central-directory record is kept, and each entry is read by its own local-header offset.
 *
 * Also handled: Zip64, data descriptors, archives with prefixed data (self-extractors), and archives whose central
 * directory is missing or damaged (entries are then recovered by scanning the local headers).
 */
public final class Zip {
    private Zip() {}

    static final int SIG_LFH = 0x04034b50, SIG_CEN = 0x02014b50, SIG_EOCD = 0x06054b50,
            SIG_EOCD64 = 0x06064b50, SIG_LOC64 = 0x07064b50, SIG_DESC = 0x08074b50;

    /** One central-directory (or recovered local-header) record. */
    public static final class Rec {
        public String name;
        public int flags, method;
        public long crc, csize, usize, off;   // off = offset of the LOCAL header
        public boolean dir, recovered;
    }

    static long u32(byte[] b, int o) { return Bin.i32(b, o) & 0xffffffffL; }
    static long i64(byte[] b, int o) { return u32(b, o) | (u32(b, o + 4) << 32); }
    static void p64(byte[] b, int o, long v) { Bin.p32(b, o, (int) v); Bin.p32(b, o + 4, (int) (v >>> 32)); }

    // ------------------------------------------------------------------ reading
    /** Lists every entry, duplicates included, in archive order. */
    public static List<Rec> list(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            List<Rec> l = null;
            try { l = readCentral(r); } catch (IOException | RuntimeException ignored) { }
            if (l == null || l.isEmpty()) {
                List<Rec> s = scanLocal(r);
                if (!s.isEmpty()) return s;
                if (l == null) throw new IOException("Not a valid ZIP/PK3 file");
            }
            return l;
        }
    }

    static List<Rec> readCentral(RandomAccessFile r) throws IOException {
        long len = r.length();
        if (len < 22) throw new IOException("Too short");
        int back = (int) Math.min(len, 65535L + 22);
        byte[] tail = new byte[back];
        r.seek(len - back); r.readFully(tail);
        int p = -1;
        for (int i = back - 22; i >= 0; i--) {
            if (Bin.i32(tail, i) == SIG_EOCD && i + 22 + Bin.u16(tail, i + 20) <= back) { p = i; break; }
        }
        if (p < 0) throw new IOException("No end-of-central-directory record");
        long eocd = len - back + p;
        long total = Bin.u16(tail, p + 10), cdSize = u32(tail, p + 12), cdOff = u32(tail, p + 16);
        boolean z64 = false;
        if (total == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOff == 0xFFFFFFFFL) {
            if (eocd >= 20) {
                byte[] b = new byte[20];
                r.seek(eocd - 20); r.readFully(b);
                if (Bin.i32(b, 0) == SIG_LOC64) {
                    byte[] z = new byte[56];
                    r.seek(i64(b, 8)); r.readFully(z);
                    if (Bin.i32(z, 0) == SIG_EOCD64) { total = i64(z, 32); cdSize = i64(z, 40); cdOff = i64(z, 48); z64 = true; }
                }
            }
        }
        if (cdSize > Integer.MAX_VALUE - 16) throw new IOException("Central directory too large");
        long adj = 0;
        if (!sigAt(r, cdOff, SIG_CEN)) {
            // data prepended to the zip (SFX stub etc.): offsets are relative to the real start
            long cand = eocd - cdSize;
            if (!z64 && cand >= 0 && sigAt(r, cand, SIG_CEN)) { adj = cand - cdOff; cdOff = cand; }
            else if (total == 0) return new ArrayList<>();
            else throw new IOException("Central directory not found");
        }
        byte[] cd = new byte[(int) cdSize];
        r.seek(cdOff); r.readFully(cd);
        ArrayList<Rec> out = new ArrayList<>();
        int pos = 0;
        while (pos + 46 <= cd.length && Bin.i32(cd, pos) == SIG_CEN) {
            Rec x = new Rec();
            x.flags = Bin.u16(cd, pos + 8); x.method = Bin.u16(cd, pos + 10);
            x.crc = u32(cd, pos + 16); x.csize = u32(cd, pos + 20); x.usize = u32(cd, pos + 24);
            int nl = Bin.u16(cd, pos + 28), el = Bin.u16(cd, pos + 30), cl = Bin.u16(cd, pos + 32);
            x.off = u32(cd, pos + 42);
            if (pos + 46 + nl + el + cl > cd.length) break;
            int ep = pos + 46 + nl, ee = ep + el;
            while (ep + 4 <= ee) {                                   // zip64 extended info
                int id = Bin.u16(cd, ep), sz = Bin.u16(cd, ep + 2), q = ep + 4;
                if (id == 1) {
                    if (x.usize == 0xFFFFFFFFL && q + 8 <= ee) { x.usize = i64(cd, q); q += 8; }
                    if (x.csize == 0xFFFFFFFFL && q + 8 <= ee) { x.csize = i64(cd, q); q += 8; }
                    if (x.off == 0xFFFFFFFFL && q + 8 <= ee) { x.off = i64(cd, q); }
                }
                ep += 4 + sz;
            }
            x.name = decode(cd, pos + 46, nl, x.flags);
            x.off += adj;
            x.dir = x.name.endsWith("/");
            out.add(x);
            pos += 46 + nl + el + cl;
        }
        return out;
    }

    static boolean sigAt(RandomAccessFile r, long pos, int sig) throws IOException {
        if (pos < 0 || pos + 4 > r.length()) return false;
        byte[] b = new byte[4];
        r.seek(pos); r.readFully(b);
        return Bin.i32(b, 0) == sig;
    }

    /** Recovery mode: walk local headers one after another (central directory missing / truncated archive). */
    static List<Rec> scanLocal(RandomAccessFile r) throws IOException {
        ArrayList<Rec> out = new ArrayList<>();
        long len = r.length(), pos = 0;
        byte[] h = new byte[30];
        while (pos + 30 <= len) {
            r.seek(pos); r.readFully(h);
            if (Bin.i32(h, 0) != SIG_LFH) break;
            Rec x = new Rec();
            x.recovered = true;
            x.flags = Bin.u16(h, 6); x.method = Bin.u16(h, 8);
            x.crc = u32(h, 14); x.csize = u32(h, 18); x.usize = u32(h, 22);
            int nl = Bin.u16(h, 26), el = Bin.u16(h, 28);
            byte[] nb = new byte[nl];
            r.readFully(nb);
            x.name = decode(nb, 0, nl, x.flags);
            x.off = pos;
            x.dir = x.name.endsWith("/");
            long ds = pos + 30 + nl + el;
            if (ds > len) break;
            long next;
            if ((x.flags & 8) != 0) {                                  // sizes live in a trailing descriptor
                if (x.method != 8) break;
                long[] res = measureDeflate(r, ds);
                if (res == null) break;
                x.csize = res[0]; x.usize = res[1];
                long dp = ds + x.csize;
                if (dp + 12 > len) break;
                byte[] d = new byte[16];
                r.seek(dp); r.readFully(d, 0, (int) Math.min(16, len - dp));
                int skip;
                if (Bin.i32(d, 0) == SIG_DESC) { x.crc = u32(d, 4); skip = 16; } else { x.crc = u32(d, 0); skip = 12; }
                next = dp + skip;
            } else {
                next = ds + x.csize;
            }
            if (next > len) break;                                     // truncated entry: keep what is complete
            out.add(x);
            pos = next;
        }
        return out;
    }

    /** Inflates from {@code start} just to learn how many compressed bytes the stream takes. {compressed, uncompressed} */
    static long[] measureDeflate(RandomAccessFile r, long start) throws IOException {
        Inflater inf = new Inflater(true);
        try {
            byte[] in = new byte[8192], out = new byte[8192];
            long p = start, len = r.length();
            while (!inf.finished()) {
                if (inf.needsInput()) {
                    if (p >= len) return null;
                    r.seek(p);
                    int k = r.read(in, 0, (int) Math.min(in.length, len - p));
                    if (k <= 0) return null;
                    inf.setInput(in, 0, k);
                    p += k;
                }
                inf.inflate(out);
            }
            return new long[]{inf.getBytesRead(), inf.getBytesWritten()};
        } catch (DataFormatException e) {
            return null;
        } finally { inf.end(); }
    }

    static String decode(byte[] b, int o, int n, int flags) {
        String s;
        if ((flags & 0x800) != 0) s = new String(b, o, n, StandardCharsets.UTF_8);
        else {
            try {
                s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b, o, n)).toString();
            } catch (CharacterCodingException e) { s = new String(b, o, n, StandardCharsets.ISO_8859_1); }
        }
        s = s.replace('\\', '/');
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    // ------------------------------------------------------------------ extraction
    /** Reads up to n bytes of a file region, plus one dummy byte at the end for raw-deflate inflaters. */
    static final class Region extends InputStream {
        final RandomAccessFile r; long left; boolean dummy;
        Region(RandomAccessFile r, long n, boolean dummy) { this.r = r; this.left = n; this.dummy = dummy; }
        @Override public int read() throws IOException { byte[] b = new byte[1]; int k = read(b, 0, 1); return k < 0 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int o, int l) throws IOException {
            if (l == 0) return 0;
            if (left > 0) {
                int k = r.read(b, o, (int) Math.min(l, left));
                if (k > 0) { left -= k; return k; }
                left = 0;
            }
            if (dummy) { dummy = false; b[o] = 0; return 1; }
            return -1;
        }
    }

    static long dataStart(RandomAccessFile r, long lfhOff) throws IOException {
        byte[] h = new byte[30];
        r.seek(lfhOff); r.readFully(h);
        if (Bin.i32(h, 0) != SIG_LFH) throw new IOException("Bad local header at " + lfhOff);
        return lfhOff + 30 + Bin.u16(h, 26) + Bin.u16(h, 28);
    }

    /** Writes the uncompressed data of the entry whose local header is at lfhOff. */
    public static void extract(File src, long lfhOff, int method, long csize, OutputStream o) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(src, "r")) {
            long ds = dataStart(r, lfhOff);
            r.seek(ds);
            byte[] buf = new byte[1 << 16];
            if (method == 0) {
                Region g = new Region(r, csize, false);
                int k;
                while ((k = g.read(buf, 0, buf.length)) > 0) o.write(buf, 0, k);
            } else if (method == 8) {
                Inflater inf = new Inflater(true);
                try (InflaterInputStream in = new InflaterInputStream(new Region(r, csize, true), inf, 1 << 16)) {
                    int k;
                    while ((k = in.read(buf)) > 0) o.write(buf, 0, k);
                } finally { inf.end(); }
            } else throw new IOException("Unsupported ZIP compression method " + method);
        }
    }

    // ------------------------------------------------------------------ writing
    /** Streaming writer. Every entry added is stored, duplicates included. */
    public static final class Out implements Closeable {
        private final OutputStream raw;
        private long pos;
        private final ArrayList<Rec> recs = new ArrayList<>();
        private final int dosTime, dosDate;
        private File cacheFile; private RandomAccessFile cache;
        private boolean closed;

        public Out(OutputStream o) {
            raw = o;
            Calendar c = Calendar.getInstance();
            int y = Math.max(1980, c.get(Calendar.YEAR));
            dosDate = ((y - 1980) << 9) | ((c.get(Calendar.MONTH) + 1) << 5) | c.get(Calendar.DAY_OF_MONTH);
            dosTime = (c.get(Calendar.HOUR_OF_DAY) << 11) | (c.get(Calendar.MINUTE) << 5) | (c.get(Calendar.SECOND) / 2);
        }

        private void w(byte[] b, int o, int l) throws IOException { raw.write(b, o, l); pos += l; }
        private void w(byte[] b) throws IOException { w(b, 0, b.length); }

        private final OutputStream posOut = new OutputStream() {
            @Override public void write(int b) throws IOException { raw.write(b); pos++; }
            @Override public void write(byte[] b, int o, int l) throws IOException { raw.write(b, o, l); pos += l; }
        };

        private Rec header(String name, int method, boolean desc, long crc, long csize, long usize) throws IOException {
            byte[] nb = name.getBytes(StandardCharsets.UTF_8);
            boolean ascii = true;
            for (byte b : nb) if (b < 0) { ascii = false; break; }
            Rec x = new Rec();
            x.name = name; x.method = method; x.flags = (ascii ? 0 : 0x800) | (desc ? 8 : 0);
            x.crc = crc; x.csize = csize; x.usize = usize; x.off = pos;
            byte[] h = new byte[30];
            Bin.p32(h, 0, SIG_LFH); Bin.p16(h, 4, 20); Bin.p16(h, 6, x.flags); Bin.p16(h, 8, method);
            Bin.p16(h, 10, dosTime); Bin.p16(h, 12, dosDate);
            Bin.p32(h, 14, desc ? 0 : (int) crc); Bin.p32(h, 18, desc ? 0 : (int) csize); Bin.p32(h, 22, desc ? 0 : (int) usize);
            Bin.p16(h, 26, nb.length); Bin.p16(h, 28, 0);
            w(h); w(nb);
            return x;
        }

        /** Entry whose bytes are in memory: stored or deflated, whichever is smaller. */
        public Rec addBytes(String name, byte[] d) throws IOException {
            CRC32 c = new CRC32();
            c.update(d, 0, d.length);
            Rec x;
            byte[] z = null;
            if (d.length > 0) {
                Deflater df = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
                ByteArrayOutputStream bo = new ByteArrayOutputStream(d.length / 2 + 16);
                try (DeflaterOutputStream dos = new DeflaterOutputStream(bo, df, 1 << 15)) { dos.write(d); }
                finally { df.end(); }
                z = bo.toByteArray();
            }
            if (z == null || z.length >= d.length) { x = header(name, 0, false, c.getValue(), d.length, d.length); w(d); }
            else { x = header(name, 8, false, c.getValue(), z.length, d.length); w(z); }
            recs.add(x);
            return x;
        }

        /** Entry streamed from a lazy source (not a ZIP record): deflated on the fly with a data descriptor. */
        public Rec addStream(String name, Entry e) throws IOException {
            Rec x = header(name, 8, true, 0, 0, 0);
            long start = pos;
            CRC32 crc = new CRC32();
            final long[] n = {0};
            Deflater df = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
            DeflaterOutputStream dos = new DeflaterOutputStream(posOut, df, 1 << 16);
            try {
                e.writeTo(new OutputStream() {
                    @Override public void write(int b) throws IOException { dos.write(b); crc.update(b); n[0]++; }
                    @Override public void write(byte[] b, int o, int l) throws IOException { dos.write(b, o, l); crc.update(b, o, l); n[0] += l; }
                });
                dos.finish();
            } finally { df.end(); }
            x.csize = pos - start; x.usize = n[0]; x.crc = crc.getValue();
            byte[] dd = new byte[16];
            Bin.p32(dd, 0, SIG_DESC); Bin.p32(dd, 4, (int) x.crc); Bin.p32(dd, 8, (int) x.csize); Bin.p32(dd, 12, (int) x.usize);
            w(dd);
            recs.add(x);
            return x;
        }

        /** Copies the already-compressed bytes of an entry of another ZIP: no recompression, byte-exact. */
        public Rec addRaw(String name, File src, long lfhOff, int method, long csize, long crc, long usize) throws IOException {
            if (cache == null || !src.equals(cacheFile)) {
                if (cache != null) cache.close();
                cache = new RandomAccessFile(src, "r"); cacheFile = src;
            }
            long ds = dataStart(cache, lfhOff);
            cache.seek(ds);
            Rec x = header(name, method, false, crc, csize, usize);
            byte[] buf = new byte[1 << 16];
            long left = csize;
            while (left > 0) {
                int k = cache.read(buf, 0, (int) Math.min(buf.length, left));
                if (k <= 0) throw new EOFException("Source ZIP truncated while copying " + name);
                w(buf, 0, k);
                left -= k;
            }
            recs.add(x);
            return x;
        }

        @Override public void close() throws IOException {
            if (closed) return;
            closed = true;
            if (cache != null) { cache.close(); cache = null; }
            long cdOff = pos;
            ByteArrayOutputStream cd = new ByteArrayOutputStream(recs.size() * 64 + 64);
            for (Rec x : recs) {
                byte[] nb = x.name.getBytes(StandardCharsets.UTF_8);
                boolean big = x.off >= 0xFFFFFFFFL;
                byte[] h = new byte[46 + (big ? 12 : 0)];
                Bin.p32(h, 0, SIG_CEN); Bin.p16(h, 4, 20); Bin.p16(h, 6, big ? 45 : 20); Bin.p16(h, 8, x.flags); Bin.p16(h, 10, x.method);
                Bin.p16(h, 12, dosTime); Bin.p16(h, 14, dosDate);
                Bin.p32(h, 16, (int) x.crc); Bin.p32(h, 20, (int) x.csize); Bin.p32(h, 24, (int) x.usize);
                Bin.p16(h, 28, nb.length); Bin.p16(h, 30, big ? 12 : 0);
                Bin.p32(h, 42, big ? -1 : (int) x.off);
                if (big) { Bin.p16(h, 46, 1); Bin.p16(h, 48, 8); p64(h, 50, x.off); }
                cd.write(h, 0, h.length); cd.write(nb, 0, nb.length);
            }
            byte[] c = cd.toByteArray();
            w(c);
            long n = recs.size(), cdSize = c.length;
            boolean z64 = n >= 0xFFFF || cdOff >= 0xFFFFFFFFL;
            if (z64) {
                long z64Pos = pos;
                byte[] z = new byte[56];
                Bin.p32(z, 0, SIG_EOCD64); p64(z, 4, 44); Bin.p16(z, 12, 45); Bin.p16(z, 14, 45);
                p64(z, 24, n); p64(z, 32, n); p64(z, 40, cdSize); p64(z, 48, cdOff);
                w(z);
                byte[] l = new byte[20];
                Bin.p32(l, 0, SIG_LOC64); p64(l, 8, z64Pos); Bin.p32(l, 16, 1);
                w(l);
            }
            byte[] e = new byte[22];
            Bin.p32(e, 0, SIG_EOCD);
            Bin.p16(e, 8, z64 ? 0xFFFF : (int) n); Bin.p16(e, 10, z64 ? 0xFFFF : (int) n);
            Bin.p32(e, 12, (int) cdSize); Bin.p32(e, 16, z64 && cdOff >= 0xFFFFFFFFL ? -1 : (int) cdOff);
            w(e);
            raw.flush();
        }
    }
}
