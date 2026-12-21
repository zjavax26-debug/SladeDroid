package com.sladedroid.core;

import java.io.*;

/** One lump / file inside an archive. Data is loaded lazily from the source file. */
public class Entry {
    public String name;
    public String dir = "";          // ZIP/PK3 folder prefix, "" or "a/b/"
    public byte[] data = new byte[0]; // in-memory data (null = lazy)
    public File src; public long off; public int len; // lazy source (WAD lump: off/len)
    public String zipName;           // non-null = lazy source is a ZIP record (see zoff/zmethod/zcsize/zcrc)
    public long zoff, zcsize, zcrc;  // ZIP local-header offset, compressed size, CRC-32
    public int zmethod;              // ZIP compression method (0 stored, 8 deflate)
    public File backing;             // standalone file opened from the explorer
    public int type = -1;            // cached Types id (-1 = not computed)
    public boolean dirty, sniffed;

    public Entry(String name) { this.name = name; }
    public Entry(String name, byte[] d) { this.name = name; this.data = d; this.dirty = true; }

    public static Entry ofFile(File f) {
        Entry e = new Entry(f.getName());
        e.data = null; e.src = f; e.len = (int) Math.min(f.length(), Integer.MAX_VALUE); e.backing = f;
        return e;
    }

    public int size() { return data != null ? data.length : len; }
    public String path() { return dir + name; }

    public byte[] data() { try { return bytes(); } catch (IOException e) { return new byte[0]; } }

    public byte[] bytes() throws IOException {
        if (data != null) return data;
        ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(len, 32));
        writeTo(bo);
        return bo.toByteArray();
    }

    public void set(byte[] d) { data = d; dirty = true; type = -1; sniffed = false; }

    public void writeTo(OutputStream o) throws IOException {
        if (data != null) { o.write(data); return; }
        byte[] buf = new byte[65536];
        if (zipName != null) {
            Zip.extract(src, zoff, zmethod, zcsize, o);
        } else {
            try (RandomAccessFile r = new RandomAccessFile(src, "r")) {
                r.seek(off);
                int left = len;
                while (left > 0) {
                    int n = r.read(buf, 0, Math.min(buf.length, left));
                    if (n <= 0) break;
                    o.write(buf, 0, n);
                    left -= n;
                }
            }
        }
    }

    /** Copy that shares the (immutable-by-convention) data array or the lazy source. */
    public Entry copy() {
        Entry e = new Entry(name);
        e.dir = dir; e.data = data; e.src = src; e.off = off; e.len = len; e.zipName = zipName;
        e.zoff = zoff; e.zcsize = zcsize; e.zcrc = zcrc; e.zmethod = zmethod;
        e.dirty = true; e.type = type;
        return e;
    }
}
