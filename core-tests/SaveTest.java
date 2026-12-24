import com.sladedroid.core.*;
import java.io.*;
import java.util.*;

/** Opening and saving WAD / PK3: atomic replace, verification, damaged input, files changed behind our back, embedded archives. */
public class SaveTest {
    static int fails = 0;
    static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }
    static byte[] bytes(String s) { return s.getBytes(); }
    static String str(Entry e) { return new String(e.data()); }
    static void del(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) del(x); f.delete(); }
    static Set<String> names(File d) { TreeSet<String> s = new TreeSet<>(); String[] l = d.list(); if (l != null) s.addAll(Arrays.asList(l)); return s; }
    static String code(IOException x) { return x instanceof ArchiveError ? ((ArchiveError) x).code : "other:" + x; }
    static byte[] filled(int n, int seed) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 31 + seed); return b; }

    public static void main(String[] args) throws Exception {
        File dir = new File("/tmp/sdtest/save"); del(dir); dir.mkdirs();

        // ---------------------------------------------------------------- WAD: save, reopen, save again over itself
        Archive w = new Archive(Archive.WAD);
        w.entries.add(new Entry("MAP01", new byte[0]));
        w.entries.add(new Entry("THINGS", filled(100, 1)));
        w.entries.add(new Entry("DATA", filled(70000, 2)));
        w.entries.add(new Entry("DATA", filled(5, 3)));                       // duplicate lump names are normal in WADs
        File f = new File(dir, "a.wad");
        w.save(f);
        check(names(dir).equals(new TreeSet<>(Arrays.asList("a.wad"))), "save leaves exactly one file (no .bk, no temp)");
        Archive r = Archive.open(f);
        check(r.entries.size() == 4 && Arrays.equals(r.entries.get(2).data(), filled(70000, 2)) && Arrays.equals(r.entries.get(3).data(), filled(5, 3)), "reopen: data and duplicate lumps intact");
        r.entries.get(1).set(filled(300, 9));
        r.save(f);                                                            // lazy entries read from the file that is being replaced
        r.entries.add(new Entry("NEW", bytes("hello")));
        r.save(f);
        Archive r2 = Archive.open(f);
        check(r2.entries.size() == 5 && Arrays.equals(r2.entries.get(2).data(), filled(70000, 2)) && Arrays.equals(r2.entries.get(1).data(), filled(300, 9)) && str(r2.entries.get(4)).equals("hello"), "saving over the file it was opened from keeps every lump");
        check(names(dir).equals(new TreeSet<>(Arrays.asList("a.wad"))), "still no leftovers after repeated saves");
        check(!r.modified && !r.canUndo(), "saved: not modified, undo cleared");

        // ---------------------------------------------------------------- Save As keeps the original
        File g = new File(dir, "sub/b.wad");                                  // folder does not exist yet
        r2.entries.get(0).set(bytes("changed"));
        r2.save(g);
        check(g.exists() && str(Archive.open(f).entries.get(0)).isEmpty() && str(Archive.open(g).entries.get(0)).equals("changed"), "Save As creates the folder and leaves the original untouched");
        check(r2.file.equals(g.getAbsoluteFile()) && str(r2.entries.get(3)).length() == 5, "after Save As the entries read from the new file");

        // ---------------------------------------------------------------- failures never touch the original
        Archive x = Archive.open(f);
        byte[] before = FileIO.readAll(f);
        File asDir = new File(dir, "isdir"); asDir.mkdirs();
        String c1 = "none";
        try { x.save(asDir); } catch (IOException e) { c1 = code(e); }
        check(c1.equals("replace") && names(dir).contains("isdir") && asDir.isDirectory(), "target is a folder: refused (" + c1 + ")");
        File blocker = new File(dir, "blocker"); try (FileOutputStream o = new FileOutputStream(blocker)) { o.write(1); }
        String c2 = "none";
        try { x.save(new File(blocker, "c.wad")); } catch (IOException e) { c2 = code(e); }
        check(c2.equals("readonly"), "folder cannot be created: readonly (" + c2 + ")");
        check(Arrays.equals(before, FileIO.readAll(f)) && names(dir).equals(new TreeSet<>(Arrays.asList("a.wad", "sub", "isdir", "blocker"))), "failed saves leave the original and no temp files");

        // source file changed by another app while it is open -> refuse instead of writing garbage
        Archive y = Archive.open(f);
        try (RandomAccessFile t = new RandomAccessFile(f, "rw")) { t.setLength(t.length() - 20); }
        String c3 = "none";
        try { y.save(f); } catch (IOException e) { c3 = code(e); }
        check(c3.equals("changed"), "file truncated behind our back: save refused (" + c3 + ")");
        check(names(dir).stream().noneMatch(n -> n.endsWith(".sdtmp")), "refused save leaves no temp file");

        // ---------------------------------------------------------------- damaged WADs
        File bad = new File(dir, "trunc.wad");
        Archive tw = new Archive(Archive.WAD);
        tw.entries.add(new Entry("AAA", filled(1000, 4))); tw.entries.add(new Entry("BBB", filled(1000, 5)));
        tw.save(bad);
        byte[] raw = FileIO.readAll(bad);
        Bin.p32(raw, 12 + 2000 + 16 + 4, 5000);                               // lump BBB claims 5000 bytes: only 1000 exist
        FileIO.writeAtomic(bad, raw);
        Archive tr = Archive.open(bad);
        check(tr.recovered == 1 && tr.modified && tr.entries.get(1).len == 1000 && tr.entries.get(0).len == 1000, "lump bigger than the file: clamped to the real bytes, counted, archive marked modified");
        tr.save(new File(dir, "trunc_fixed.wad"));
        check(Archive.open(new File(dir, "trunc_fixed.wad")).recovered == 0, "saved copy is clean");

        File junk = new File(dir, "junk.wad"); FileIO.writeAtomic(junk, bytes("IWAD\u0010\u0000\u0000\u0000\u00ff\u00ff\u00ff\u007f......"));
        String c4 = "none"; try { Archive.open(junk); } catch (IOException e) { c4 = code(e); }
        check(c4.equals("bad_wad"), "directory beyond the end of the file: bad_wad (" + c4 + ")");
        File empty = new File(dir, "empty.pk3"); empty.createNewFile();
        String c5 = "none"; try { Archive.open(empty); } catch (IOException e) { c5 = code(e); }
        File txt = new File(dir, "notes.txt"); FileIO.writeAtomic(txt, bytes("just text, not an archive"));
        String c6 = "none"; try { Archive.open(txt); } catch (IOException e) { c6 = code(e); }
        String c7 = "none"; try { Archive.open(new File(dir, "nope.wad")); } catch (IOException e) { c7 = code(e); }
        check(c5.equals("empty") && c6.equals("not_archive") && c7.equals("missing"), "empty / not an archive / missing: " + c5 + ", " + c6 + ", " + c7);

        // ---------------------------------------------------------------- PK3: duplicates are kept, edits are verified
        Archive z = new Archive(Archive.ZIP);
        Entry e1 = new Entry("a.txt", bytes("first")); e1.dir = "docs/"; z.entries.add(e1);
        Entry e2 = new Entry("a.txt", bytes("second")); e2.dir = "docs/"; z.entries.add(e2);
        z.entries.add(new Entry("big.bin", filled(200000, 7)));
        File zf = new File(dir, "p.pk3");
        z.save(zf);
        Archive zr = Archive.open(zf);
        ArrayList<Entry> aa = new ArrayList<>();
        for (Entry q : zr.entries) if (q.name.equals("a.txt")) aa.add(q);
        check(zr.entries.size() == 3 && aa.size() == 2 && str(aa.get(0)).equals("first") && str(aa.get(1)).equals("second"), "PK3 keeps both copies of a duplicate path, in order");
        Entry big = null;
        for (Entry q : zr.entries) if (q.name.equals("big.bin")) big = q;
        big.set(filled(1234, 8));
        zr.save(zf);
        zr.save(zf);                                                          // raw-copied entries are re-pointed correctly
        Archive zr2 = Archive.open(zf);
        Entry big2 = null; ArrayList<Entry> bb = new ArrayList<>();
        for (Entry q : zr2.entries) { if (q.name.equals("big.bin")) big2 = q; if (q.name.equals("a.txt")) bb.add(q); }
        check(zr2.entries.size() == 3 && Arrays.equals(big2.data(), filled(1234, 8)) && bb.size() == 2 && str(bb.get(1)).equals("second"), "PK3 save / save again: edited and untouched entries correct");
        check(names(dir).stream().noneMatch(n -> n.contains(".sdtmp") || n.contains(".sdold") || n.endsWith(".bk")), "no leftovers in the PK3 folder either");

        // ---------------------------------------------------------------- interrupted-save leftovers
        File lf = new File(dir, "left.wad");
        Archive la = new Archive(Archive.WAD); la.entries.add(new Entry("X", bytes("1"))); la.save(lf);
        File stale = new File(dir, ".left.wad.1234.sdtmp"); FileIO.writeAtomic(stale, bytes("partial"));
        File old = new File(dir, ".left.wad.sdold"); FileIO.writeAtomic(old, bytes("old"));
        lf.delete();                                                          // crash in the middle of a swap: target missing, side copy present
        FileIO.prepare(lf, 100);
        check(lf.exists() && new String(FileIO.readAll(lf)).equals("old") && !stale.exists() && !old.exists(), "next save recovers the side copy and removes stale temp files");

        // ---------------------------------------------------------------- embedded archive writes back into its container
        Archive host = new Archive(Archive.ZIP);
        File inner = new File(dir, "inner.wad");
        Archive ia = new Archive(Archive.WAD); ia.entries.add(new Entry("M", bytes("map v1"))); ia.save(inner);
        Entry holder = new Entry("MAP01.wad", FileIO.readAll(inner)); holder.dir = "maps/"; host.entries.add(holder);
        File emb = new File(dir, "emb.wad"); FileIO.writeAtomic(emb, FileIO.readAll(inner));
        Archive ea = Archive.open(emb); ea.host = host; ea.hostEntry = holder;
        ea.entries.get(0).set(bytes("map v2")); ea.save(emb); ea.syncHost();
        Archive back = Archive.open(writeTmp(dir, holder.data()));
        check(host.modified && str(back.entries.get(0)).equals("map v2") && host.canUndo(), "embedded WAD: save writes it back into the container (undoable)");

        // ---------------------------------------------------------------- atomic whole-file write
        File sf = new File(dir, "plain.txt");
        FileIO.writeAtomic(sf, bytes("one")); FileIO.writeAtomic(sf, bytes("two"));
        check(new String(FileIO.readAll(sf)).equals("two") && names(dir).stream().noneMatch(n -> n.startsWith(".plain.txt")), "writeAtomic replaces the file and cleans up");

        System.out.println(fails == 0 ? "ALL SAVE TESTS PASSED" : fails + " SAVE TESTS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static File writeTmp(File dir, byte[] d) throws IOException { File t = new File(dir, "tmp_check.wad"); FileIO.writeAtomic(t, d); return t; }
}
