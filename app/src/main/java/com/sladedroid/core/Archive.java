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
    public int recovered;                 // ZIP entries rebuilt from local headers (central directory was damaged)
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
        // Own reader (not java.util.zip.ZipFile): keeps duplicate paths written by old SLADE versions and reads each copy
        // from its own local header, and can recover archives whose central directory is damaged.
        for (Zip.Rec z : Zip.list(f)) {
            if (z.dir || z.name.isEmpty()) continue;
            String p = z.name;
            int s = p.lastIndexOf('/');
            Entry e = new Entry(p.substring(s + 1));
            e.dir = s >= 0 ? p.substring(0, s + 1) : "";
            e.data = null; e.src = f; e.zipName = p;
            e.zoff = z.off; e.zmethod = z.method; e.zcsize = z.csize; e.zcrc = z.crc;
            e.len = (int) Math.min(Integer.MAX_VALUE, Math.max(0, z.usize));
            if (z.recovered) a.recovered++;
            a.entries.add(e);
        }
        Collections.sort(a.entries, (x, y) -> x.path().compareToIgnoreCase(y.path()));   // stable: duplicates keep file order
        if (a.recovered > 0) a.modified = true;   // damaged directory: offer to save a clean copy
        return a;
    }

    // ---------------------------------------------------------------- duplicates
    /** Entries that share one key (ZIP: normalized path, case-insensitive; WAD: lump name, map lumps scoped per map). */
    public static final class DupGroup {
        public final String key;
        public final ArrayList<Entry> entries = new ArrayList<>();
        DupGroup(String key) { this.key = key; }
    }

    static String pathKey(String p) {
        p = p.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        return p.toLowerCase(Locale.ROOT);
    }

    // (no Map.computeIfAbsent: it needs API 24 and the app supports Android 5)
    private static DupGroup group(Map<String, DupGroup> m, String k) {
        DupGroup g = m.get(k);
        if (g == null) { g = new DupGroup(k); m.put(k, g); }
        return g;
    }

    /** Duplicate groups in first-seen order. Namespace markers (S_START, F_END...) are structural and never reported. */
    public List<DupGroup> duplicateGroups() {
        LinkedHashMap<String, DupGroup> m = new LinkedHashMap<>();
        if (kind == ZIP) {
            for (Entry e : entries) group(m, pathKey(e.path())).entries.add(e);
        } else {
            HashSet<Integer> heads = new HashSet<>();
            for (int h : maps()) heads.add(h);
            String scope = "";
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                String n = e.name.toUpperCase(Locale.ROOT), key;
                if (n.endsWith("_START") || n.endsWith("_END")) { scope = ""; continue; }
                if (heads.contains(i)) { scope = n + "#" + i; key = n; }
                else if (!scope.isEmpty() && isMapLump(n)) key = scope + "/" + n;
                else { scope = ""; key = n; }
                group(m, key).entries.add(e);
            }
        }
        ArrayList<DupGroup> r = new ArrayList<>();
        for (DupGroup g : m.values()) if (g.entries.size() > 1) r.add(g);
        return r;
    }

    /** Paths / lump names that occur more than once (display form of the first copy). */
    public List<String> duplicatePaths() {
        ArrayList<String> r = new ArrayList<>();
        for (DupGroup g : duplicateGroups()) r.add(kind == ZIP ? g.entries.get(0).path() : g.entries.get(0).name);
        return r;
    }

    /**
     * Keeps ONE entry per duplicate group and drops the rest; every other entry and the original order are untouched.
     * Kept entry: {@code preferred} if it belongs to the group, else an edited (dirty) one, else the first copy
     * (or the last copy when {@code keepLast}: engines use the last one). Returns how many entries were removed.
     */
    public int removeDuplicates(boolean keepLast, Entry preferred) {
        IdentityHashMap<Entry, Boolean> drop = new IdentityHashMap<>();
        for (DupGroup g : duplicateGroups()) {
            Entry keep = null;
            if (preferred != null) for (Entry e : g.entries) if (e == preferred) { keep = e; break; }
            if (keep == null) for (Entry e : g.entries) if (e.dirty) { keep = e; if (!keepLast) break; }
            if (keep == null) keep = keepLast ? g.entries.get(g.entries.size() - 1) : g.entries.get(0);
            for (Entry e : g.entries) if (e != keep) drop.put(e, Boolean.TRUE);
        }
        if (drop.isEmpty()) return 0;
        ArrayList<Entry> kept = new ArrayList<>(entries.size());
        for (Entry e : entries) if (!drop.containsKey(e)) kept.add(e);
        entries.clear(); entries.addAll(kept);
        modified = true;
        return drop.size();
    }

    // ---------------------------------------------------------------- undo / redo (whole-archive snapshots)
    static final class St {
        Entry e; String name, dir, zipName; byte[] data; File src, backing; long off, zoff, zcsize, zcrc; int len, zmethod; boolean dirty;
    }
    public static final class Snap { St[] st; boolean iwad, modified; }
    private final ArrayDeque<Snap> undoS = new ArrayDeque<>(), redoS = new ArrayDeque<>();

    Snap snapshot() {
        Snap s = new Snap();
        s.iwad = iwad; s.modified = modified;
        s.st = new St[entries.size()];
        for (int i = 0; i < s.st.length; i++) {
            Entry e = entries.get(i);
            St t = new St();
            t.e = e; t.name = e.name; t.dir = e.dir; t.data = e.data; t.src = e.src; t.backing = e.backing; t.off = e.off; t.len = e.len;
            t.zipName = e.zipName; t.zoff = e.zoff; t.zcsize = e.zcsize; t.zcrc = e.zcrc; t.zmethod = e.zmethod; t.dirty = e.dirty;
            s.st[i] = t;
        }
        return s;
    }

    void restore(Snap s) {
        entries.clear();
        for (St t : s.st) {
            Entry e = t.e;
            e.name = t.name; e.dir = t.dir; e.data = t.data; e.src = t.src; e.backing = t.backing; e.off = t.off; e.len = t.len;
            e.zipName = t.zipName; e.zoff = t.zoff; e.zcsize = t.zcsize; e.zcrc = t.zcrc; e.zmethod = t.zmethod; e.dirty = t.dirty;
            e.type = -1; e.sniffed = false;
            entries.add(e);
        }
        iwad = s.iwad; modified = s.modified;
    }

    /** Call BEFORE changing the archive so the change can be undone. */
    public void pushUndo() {
        int max = Math.max(5, Math.min(50, 1_000_000 / Math.max(1, entries.size())));
        undoS.push(snapshot());
        while (undoS.size() > max) undoS.removeLast();
        redoS.clear();
    }
    public boolean canUndo() { return !undoS.isEmpty(); }
    public boolean canRedo() { return !redoS.isEmpty(); }
    public boolean undo() { if (undoS.isEmpty()) return false; redoS.push(snapshot()); restore(undoS.pop()); return true; }
    public boolean redo() { if (redoS.isEmpty()) return false; undoS.push(snapshot()); restore(redoS.pop()); return true; }

    // ---------------------------------------------------------------- save
    static class Cnt extends FilterOutputStream {
        long n;
        Cnt(OutputStream o) { super(o); }
        @Override public void write(int b) throws IOException { out.write(b); n++; }
        @Override public void write(byte[] b, int o, int l) throws IOException { out.write(b, o, l); n += l; }
    }

    public void save(File dst) throws IOException { save(dst, false); }

    /** Rebuilds into a temp file, validates it, then installs it; with {@code backup} the old file is kept as name.bk. */
    public void save(File dst, boolean backup) throws IOException {
        File tmp = new File(dst.getPath() + ".tmp");
        int n = entries.size();
        long[] offs = new long[n];
        int[] lens = new int[n];
        Zip.Rec[] zrec = new Zip.Rec[n];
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
            // Every entry is written, duplicates included (the old code silently dropped repeated paths = data loss).
            try (Zip.Out zo = new Zip.Out(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16))) {
                for (int i = 0; i < n; i++) {
                    Entry e = entries.get(i);
                    lens[i] = e.size();
                    Zip.Rec z;
                    if (e.data != null) z = zo.addBytes(e.path(), e.data);
                    else if (e.zipName != null && e.src != null && (e.zmethod == 0 || e.zmethod == 8))
                        z = zo.addRaw(e.path(), e.src, e.zoff, e.zmethod, e.zcsize, e.zcrc, e.len);
                    else z = zo.addStream(e.path(), e);
                    zrec[i] = z;
                }
            }
        }
        validate(tmp, kind == ZIP ? countNamed() : n);
        lastBackup = null;
        install(tmp, dst, backup);
        file = dst;
        undoS.clear(); redoS.clear();   // lazy sources just moved to the new file: old snapshots would point at stale offsets
        for (int i = 0; i < n; i++) {
            Entry e = entries.get(i);
            e.src = dst; e.data = null; e.dirty = false;
            e.len = lens[i];
            if (kind == WAD) { e.off = offs[i]; e.zipName = null; }
            else { Zip.Rec z = zrec[i]; e.zipName = e.path(); e.zoff = z.off; e.zmethod = z.method; e.zcsize = z.csize; e.zcrc = z.crc; e.len = (int) z.usize; }
        }
        modified = false;
    }

    /** Backup written by the last save(…, true), or null. */
    public File lastBackup;

    int countNamed() { int c = 0; for (Entry e : entries) if (!e.name.isEmpty()) c++; return c; }

    static void validate(File tmp, int expected) throws IOException {
        Archive v;
        try { v = open(tmp); } catch (IOException x) { tmp.delete(); throw new IOException("Validation failed: " + x.getMessage()); }
        if (v.entries.size() != expected) { tmp.delete(); throw new IOException("Validation failed: " + v.entries.size() + " of " + expected + " entries"); }
    }

    /** name.bk, or name.bk1, name.bk2... so an existing backup is never overwritten. */
    public static File backupName(File f) {
        File b = new File(f.getPath() + ".bk");
        for (int i = 1; b.exists(); i++) b = new File(f.getPath() + ".bk" + i);
        return b;
    }

    void install(File tmp, File dst, boolean backup) throws IOException {
        if (!backup || !dst.exists()) { replace(tmp, dst); return; }
        File bk = backupName(dst);
        if (!dst.renameTo(bk)) { tmp.delete(); throw new IOException("Cannot create backup " + bk.getName()); }
        if (!tmp.renameTo(dst)) {
            try (InputStream in = new FileInputStream(tmp); OutputStream o = new FileOutputStream(dst)) {
                byte[] b = new byte[65536]; int k;
                while ((k = in.read(b)) > 0) o.write(b, 0, k);
            } catch (IOException x) { dst.delete(); bk.renameTo(dst); tmp.delete(); throw x; }
            tmp.delete();
        }
        lastBackup = bk;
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
