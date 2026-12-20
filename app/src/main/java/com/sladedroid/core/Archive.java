package com.sladedroid.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

/** WAD (IWAD/PWAD) or ZIP-based (PK3/PK7) archive with lazy entries. */
public class Archive {
    public static final int WAD = 0, ZIP = 1;
    public int kind = WAD;
    public boolean iwad;
    public File file;
    public boolean modified;
    public final ArrayList<Entry> entries = new ArrayList<>();

    public Archive() {}
    public Archive(int kind) { this.kind = kind; }

    public static boolean looksLikeArchive(String n) {
        n = n.toLowerCase(Locale.ROOT);
        return n.endsWith(".wad") || n.endsWith(".pk3") || n.endsWith(".pk7") || n.endsWith(".zip") || n.endsWith(".ipk3")
                || n.endsWith(".ipk7") || n.endsWith(".pke") || n.endsWith(".pkz");
    }

    // ---------------------------------------------------------------- open
    public static Archive open(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            if (r.length() >= 12) {
                byte[] h = new byte[4];
                r.readFully(h);
                String id = new String(h, StandardCharsets.ISO_8859_1);
                if (id.equals("IWAD") || id.equals("PWAD")) return readWad(f, r, id.equals("IWAD"));
            }
        }
        return readZip(f);
    }

    static Archive readWad(File f, RandomAccessFile r, boolean iwad) throws IOException {
        byte[] h = new byte[12];
        r.seek(0); r.readFully(h);
        int n = Bin.i32(h, 4);
        long ofs = Bin.i32(h, 8) & 0xffffffffL, flen = r.length();
        if (n < 0 || ofs < 12 || ofs + 16L * n > flen) throw new IOException("Invalid WAD directory");
        byte[] d = new byte[n * 16];
        r.seek(ofs); r.readFully(d);
        Archive a = new Archive(WAD);
        a.iwad = iwad; a.file = f;
        for (int i = 0; i < n; i++) {
            int p = i * 16;
            long pos = Bin.i32(d, p) & 0xffffffffL;
            int sz = Bin.i32(d, p + 4);
            Entry e = new Entry(Bin.name8(d, p + 8));
            e.data = null; e.src = f; e.off = pos; e.len = sz;
            if (sz < 0 || pos + sz > flen) { e.len = 0; e.off = 0; }
            a.entries.add(e);
        }
        return a;
    }

    static Archive readZip(File f) throws IOException {
        Archive a = new Archive(ZIP);
        a.file = f;
        try (ZipFile z = new ZipFile(f)) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                if (ze.isDirectory()) continue;
                String p = ze.getName();
                int s = p.lastIndexOf('/');
                Entry e = new Entry(p.substring(s + 1));
                e.dir = s >= 0 ? p.substring(0, s + 1) : "";
                e.data = null; e.src = f; e.zipName = p; e.len = (int) Math.max(0, ze.getSize());
                a.entries.add(e);
            }
        }
        Collections.sort(a.entries, (x, y) -> x.path().compareToIgnoreCase(y.path()));
        return a;
    }

    // ---------------------------------------------------------------- save
    static class Cnt extends FilterOutputStream {
        long n;
        Cnt(OutputStream o) { super(o); }
        @Override public void write(int b) throws IOException { out.write(b); n++; }
        @Override public void write(byte[] b, int o, int l) throws IOException { out.write(b, o, l); n += l; }
    }

    public void save(File dst) throws IOException {
        File tmp = new File(dst.getPath() + ".tmp");
        int n = entries.size();
        long[] offs = new long[n];
        int[] lens = new int[n];
        if (kind == WAD) {
            long dirOfs;
            try (Cnt out = new Cnt(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16))) {
                out.write(new byte[12]);
                for (int i = 0; i < n; i++) {
                    Entry e = entries.get(i);
                    offs[i] = out.n;
                    e.writeTo(out);
                    lens[i] = (int) (out.n - offs[i]);
                }
                dirOfs = out.n;
                byte[] dir = new byte[n * 16];
                for (int i = 0; i < n; i++) {
                    Bin.p32(dir, i * 16, (int) offs[i]);
                    Bin.p32(dir, i * 16 + 4, lens[i]);
                    Bin.putName8(dir, i * 16 + 8, entries.get(i).name);
                }
                out.write(dir);
            }
            try (RandomAccessFile r = new RandomAccessFile(tmp, "rw")) {
                byte[] h = new byte[12];
                System.arraycopy((iwad ? "IWAD" : "PWAD").getBytes(StandardCharsets.ISO_8859_1), 0, h, 0, 4);
                Bin.p32(h, 4, n); Bin.p32(h, 8, (int) dirOfs);
                r.seek(0); r.write(h);
            }
        } else {
            try (ZipOutputStream zo = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16))) {
                HashSet<String> seen = new HashSet<>();
                for (int i = 0; i < n; i++) {
                    Entry e = entries.get(i);
                    lens[i] = e.size();
                    if (!seen.add(e.path())) continue;
                    zo.putNextEntry(new ZipEntry(e.path()));
                    e.writeTo(zo);
                    zo.closeEntry();
                }
            }
        }
        replace(tmp, dst);
        file = dst;
        for (int i = 0; i < n; i++) {
            Entry e = entries.get(i);
            e.src = dst; e.data = null; e.dirty = false;
            e.len = lens[i];
            if (kind == WAD) { e.off = offs[i]; e.zipName = null; } else e.zipName = e.path();
        }
        modified = false;
    }

    static void replace(File tmp, File dst) throws IOException {
        if (dst.exists() && !dst.delete()) { tmp.delete(); throw new IOException("Cannot overwrite " + dst); }
        if (!tmp.renameTo(dst)) {
            try (InputStream in = new FileInputStream(tmp); OutputStream o = new FileOutputStream(dst)) {
                byte[] b = new byte[65536]; int k;
                while ((k = in.read(b)) > 0) o.write(b, 0, k);
            }
            tmp.delete();
        }
    }

    // ---------------------------------------------------------------- queries
    /** Last entry with the given name (later entries override earlier ones, like the engine). */
    public Entry find(String name) {
        String u = name.toUpperCase(Locale.ROOT);
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            String n = e.name;
            if (kind == ZIP) { int d = n.lastIndexOf('.'); if (d > 0) n = n.substring(0, d); }
            if (n.equalsIgnoreCase(u)) return e;
        }
        return null;
    }

    static String nsStart(String n) {
        switch (n) {
            case "S_START": case "SS_START": return "sprites";
            case "F_START": case "FF_START": case "F1_START": case "F2_START": case "F3_START": return "flats";
            case "P_START": case "PP_START": case "P1_START": case "P2_START": case "P3_START": return "patches";
            case "TX_START": return "textures";
            case "C_START": return "colormaps";
            case "A_START": return "acs";
            case "V_START": return "voices";
            case "VX_START": return "voxels";
            case "HI_START": return "hires";
            default: return null;
        }
    }

    /** Namespace of every entry ("" = global). */
    public String[] namespaces() {
        String[] r = new String[entries.size()];
        String cur = "";
        for (int i = 0; i < r.length; i++) {
            String n = entries.get(i).name.toUpperCase(Locale.ROOT);
            String s = nsStart(n);
            if (s != null) { cur = s; r[i] = ""; continue; }
            if (n.endsWith("_END") && nsStart(n.substring(0, n.length() - 4) + "_START") != null) { cur = ""; r[i] = ""; continue; }
            r[i] = cur;
        }
        return r;
    }

    public static boolean isMapLump(String n) {
        switch (n.toUpperCase(Locale.ROOT)) {
            case "THINGS": case "LINEDEFS": case "SIDEDEFS": case "VERTEXES": case "SEGS": case "SSECTORS": case "NODES":
            case "SECTORS": case "REJECT": case "BLOCKMAP": case "BEHAVIOR": case "SCRIPTS": case "TEXTMAP": case "ZNODES":
            case "DIALOGUE": case "ENDMAP": return true;
            default: return false;
        }
    }

    /** Indices of map header entries. */
    public int[] maps() {
        ArrayList<Integer> r = new ArrayList<>();
        for (int i = 0; i + 1 < entries.size(); i++) {
            String nx = entries.get(i + 1).name.toUpperCase(Locale.ROOT);
            if ((nx.equals("THINGS") || nx.equals("TEXTMAP")) && !isMapLump(entries.get(i).name)) r.add(i);
        }
        int[] a = new int[r.size()];
        for (int i = 0; i < a.length; i++) a[i] = r.get(i);
        return a;
    }

    public int mapEnd(int head) {
        int j = head + 1;
        while (j < entries.size() && isMapLump(entries.get(j).name)) j++;
        return j;
    }

    /** Background classification of unknown lumps by content. */
    public void sniffAll(AtomicBoolean cancel) {
        if (kind != WAD) return;
        RandomAccessFile r = null; File rf = null;
        try {
            for (int i = 0; i < entries.size() && !cancel.get(); i++) {
                Entry e = entries.get(i);
                if (e.sniffed) continue;
                e.sniffed = true;
                if (e.type != Types.UNKNOWN || e.size() == 0) continue;
                byte[] h;
                if (e.data != null) h = Arrays.copyOf(e.data, Math.min(e.data.length, 4096));
                else {
                    if (r == null || !e.src.equals(rf)) { if (r != null) r.close(); rf = e.src; r = new RandomAccessFile(rf, "r"); }
                    h = new byte[Math.min(e.len, 4096)];
                    r.seek(e.off); r.readFully(h);
                }
                e.type = Types.sniff(h, e.size(), Types.UNKNOWN);
            }
        } catch (Exception ignored) {
        } finally {
            try { if (r != null) r.close(); } catch (IOException ignored) {}
        }
    }
}
