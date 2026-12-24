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
    /** Size and time of the file as opened / last saved: lazy entries read from it, so a change behind our back must be noticed. */
    long sigLen = -1, sigTime;
    /** Set when this archive was opened from an entry of another one (e.g. maps/MAP01.wad inside a PK3). */
    public Archive host;
    public Entry hostEntry;

    /**
     * Opens a WAD or a PK3/ZIP. Only the directory is read (entries load on demand) and nothing is ever written.
     * Damaged parts are repaired in memory and counted in {@link #recovered}; the archive is then marked modified so
     * that saving writes a clean copy.
     */
    public static Archive open(File f) throws IOException {
        if (!f.isFile()) throw new ArchiveError("missing", f.getName());
        long len = f.length();
        if (len == 0) throw new ArchiveError("empty", f.getName());
        Archive a = null;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            if (len >= 12) {
                byte[] h = new byte[4];
                r.readFully(h);
                String id = new String(h, StandardCharsets.ISO_8859_1);
                if (id.equals("IWAD") || id.equals("PWAD")) a = readWad(f, r, id.equals("IWAD"), len);
            }
        }
        if (a == null) {
            try { a = readZip(f); } catch (IOException x) { throw new ArchiveError("not_archive", f.getName()); }
        }
        a.sigLen = len; a.sigTime = f.lastModified();
        return a;
    }

    static Archive readWad(File f, RandomAccessFile r, boolean iwad, long flen) throws IOException {
        byte[] h = new byte[12];
        r.seek(0); r.readFully(h);
        int n = Bin.i32(h, 4);
        long ofs = Bin.i32(h, 8) & 0xffffffffL;
        if (n < 0 || n > 4_000_000 || ofs < 12 || ofs + 16L * n > flen) throw new ArchiveError("bad_wad", f.getName());
        byte[] d = new byte[n * 16];
        r.seek(ofs); r.readFully(d);
        Archive a = new Archive(WAD);
        a.iwad = iwad; a.file = f;
        for (int i = 0; i < n; i++) {
            int p = i * 16;
            long pos = Bin.i32(d, p) & 0xffffffffL, sz = Bin.i32(d, p + 4) & 0xffffffffL;   // both unsigned in the format
            Entry e = new Entry(Bin.name8(d, p + 8));
            e.data = null; e.src = f; e.off = pos;
            if (sz > 0 && pos + sz > flen) {                                   // truncated lump: keep the bytes that exist
                long lim = pos < ofs ? ofs : flen;                              // (the directory is not lump data)
                sz = pos < lim ? lim - pos : 0;
                a.recovered++;
            }
            if (sz > Integer.MAX_VALUE) { sz = Integer.MAX_VALUE; a.recovered++; }
            e.len = (int) sz;
            a.entries.add(e);
        }
        if (a.recovered > 0) a.modified = true;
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
    static final class Cnt extends FilterOutputStream {
        long n;
        Cnt(OutputStream o) { super(o); }
        @Override public void write(int b) throws IOException { out.write(b); n++; }
        @Override public void write(byte[] b, int o, int l) throws IOException { out.write(b, o, l); n += l; }
    }

    static final OutputStream NULL = new OutputStream() {
        @Override public void write(int b) { }
        @Override public void write(byte[] b, int o, int l) { }
    };

    /**
     * Writes the archive to {@code dst} (the current file or a new one). The one and only save path:
     * <ol>
     *   <li>checks that the source file is unchanged and that the target folder is writable with enough free space;</li>
     *   <li>writes everything to a hidden temp file next to the target (entries are streamed, never all in memory);</li>
     *   <li>verifies the temp file: header / directory, every lump's CRC (WAD) or every record and edited entry (ZIP);</li>
     *   <li>swaps it in atomically ({@link FileIO#install}).</li>
     * </ol>
     * If anything fails, the temp file is deleted and the original is untouched - that is why no ".bk" copy is needed.
     * Duplicates (same path / same lump name) are written exactly as they are. On success the entries read from the new
     * file and the undo history is cleared (its lazy sources pointed into the old file).
     */
    public void save(File dst) throws IOException {
        dst = dst.getAbsoluteFile();
        checkSource();
        FileIO.prepare(dst, estimate());
        File tmp = FileIO.tempFor(dst);
        int n = entries.size();
        long[] offs = new long[n], crcs = new long[n];
        int[] lens = new int[n];
        Zip.Rec[] zrec = new Zip.Rec[n];
        boolean[] raw = new boolean[n];
        try {
            if (kind == WAD) writeWad(tmp, offs, lens, crcs); else writeZip(tmp, lens, zrec, raw);
            FileIO.sync(tmp);
            verify(tmp, offs, lens, crcs, zrec, raw);
            FileIO.install(tmp, dst);
        } catch (IOException | RuntimeException x) {
            tmp.delete();
            throw x;
        }
        // The new file is installed: from now on every entry reads from it.
        file = dst;
        for (int i = 0; i < n; i++) {
            Entry e = entries.get(i);
            e.src = dst; e.data = null; e.dirty = false;
            e.len = lens[i];
            if (kind == WAD) { e.off = offs[i]; e.zipName = null; }
            else { Zip.Rec z = zrec[i]; e.zipName = e.path(); e.zoff = z.off; e.zmethod = z.method; e.zcsize = z.csize; e.zcrc = z.crc; e.len = (int) z.usize; }
        }
        sigLen = dst.length(); sigTime = dst.lastModified();
        undoS.clear(); redoS.clear();
        modified = false;
    }

    /** Lazy entries read from the opened file: refuse to rebuild if another app changed it meanwhile (offsets would be wrong). */
    private void checkSource() throws IOException {
        if (file == null || sigLen < 0) return;
        boolean lazy = false;
        for (Entry e : entries) if (e.data == null && file.equals(e.src)) { lazy = true; break; }
        if (lazy && (!file.isFile() || file.length() != sigLen || file.lastModified() != sigTime)) throw new ArchiveError("changed", file.getName());
    }

    /** Upper bound of the bytes the new file needs (old and new files exist together while saving). */
    private long estimate() {
        long s = 16384L + 16L * entries.size();
        for (Entry e : entries) s += (e.data != null ? e.data.length : e.zipName != null ? Math.max(e.zcsize, 0) : e.len) + 128;
        return s;
    }

    private void writeWad(File tmp, long[] offs, int[] lens, long[] crcs) throws IOException {
        int n = entries.size();
        long dirOfs;
        try (Cnt out = new Cnt(new BufferedOutputStream(FileIO.create(tmp), 1 << 16))) {
            out.write(new byte[12]);
            for (int i = 0; i < n; i++) {
                Entry e = entries.get(i);
                offs[i] = out.n;
                CRC32 crc = new CRC32();
                e.writeTo(new CheckedOutputStream(out, crc));
                crcs[i] = crc.getValue();
                lens[i] = (int) (out.n - offs[i]);
                if (e.data == null && e.zipName == null && lens[i] != e.len) throw new ArchiveError("changed", e.name);   // source shrank while reading
            }
            dirOfs = out.n;
            if (dirOfs + 16L * n > 0xFFFFFFFFL) throw new ArchiveError("too_big", "");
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
    }

    private void writeZip(File tmp, int[] lens, Zip.Rec[] zrec, boolean[] raw) throws IOException {
        // Every entry is written, duplicates included (dropping repeated paths silently lost data in the old code).
        try (Zip.Out zo = new Zip.Out(new BufferedOutputStream(FileIO.create(tmp), 1 << 16))) {
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                lens[i] = e.size();
                if (e.data != null) zrec[i] = zo.addBytes(e.path(), e.data);
                else if (e.zipName != null && e.src != null && (e.zmethod == 0 || e.zmethod == 8)) {
                    zrec[i] = zo.addRaw(e.path(), e.src, e.zoff, e.zmethod, e.zcsize, e.zcrc, e.len);
                    raw[i] = true;                       // compressed bytes copied as they are
                } else zrec[i] = zo.addStream(e.path(), e);
            }
        }
    }

    static String wadName(String s) {
        byte[] b = new byte[8];
        Bin.putName8(b, 0, s);
        return Bin.name8(b, 0);
    }

    /** Reads the finished temp file back: nothing is installed unless it is exactly what was meant to be written. */
    private void verify(File tmp, long[] offs, int[] lens, long[] crcs, Zip.Rec[] zrec, boolean[] raw) throws IOException {
        int n = entries.size();
        if (kind == WAD) {
            try (RandomAccessFile r = new RandomAccessFile(tmp, "r")) {
                byte[] h = new byte[12];
                r.readFully(h);
                long dofs = Bin.i32(h, 8) & 0xffffffffL;
                if (!new String(h, 0, 4, StandardCharsets.ISO_8859_1).equals(iwad ? "IWAD" : "PWAD") || Bin.i32(h, 4) != n || dofs + 16L * n != r.length())
                    throw new ArchiveError("verify", "header");
                byte[] d = new byte[n * 16];
                r.seek(dofs); r.readFully(d);
                byte[] buf = new byte[65536];
                for (int i = 0; i < n; i++) {
                    int p = i * 16;
                    if ((Bin.i32(d, p) & 0xffffffffL) != offs[i] || Bin.i32(d, p + 4) != lens[i] || !Bin.name8(d, p + 8).equals(wadName(entries.get(i).name)))
                        throw new ArchiveError("verify", entries.get(i).name);
                    CRC32 crc = new CRC32();
                    r.seek(offs[i]);
                    for (int left = lens[i]; left > 0; ) {
                        int k = r.read(buf, 0, Math.min(buf.length, left));
                        if (k <= 0) throw new ArchiveError("verify", entries.get(i).name);
                        crc.update(buf, 0, k);
                        left -= k;
                    }
                    if (crc.getValue() != crcs[i]) throw new ArchiveError("verify", entries.get(i).name);
                }
            }
        } else {
            List<Zip.Rec> l = Zip.list(tmp);
            if (l.size() != n) throw new ArchiveError("verify", "entries");
            for (int i = 0; i < n; i++) {
                Zip.Rec z = l.get(i), w = zrec[i];
                String name = entries.get(i).path();
                if (z.recovered || !z.name.equals(name) || z.usize != w.usize || (z.crc & 0xffffffffL) != (w.crc & 0xffffffffL)) throw new ArchiveError("verify", name);
                if (!raw[i]) {                             // edited / new data: inflate it and compare the CRC
                    CRC32 crc = new CRC32();
                    Zip.extract(tmp, z.off, z.method, z.csize, new CheckedOutputStream(NULL, crc));
                    if (crc.getValue() != (z.crc & 0xffffffffL)) throw new ArchiveError("verify", name);
                }
            }
        }
    }

    /** Embedded archive: copies the saved file back into the entry of the archive that contains it. */
    public void syncHost() throws IOException {
        if (host == null || hostEntry == null || file == null) return;
        byte[] d = FileIO.readAll(file);
        host.pushUndo();
        hostEntry.set(d);
        host.modified = true;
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
