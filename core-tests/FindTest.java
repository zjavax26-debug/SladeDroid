import com.sladedroid.core.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Recursive search (names / contents / inside archives) and toolbar order persistence. */
public class FindTest {
    static int fails = 0;
    static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }

    static void write(File f, String s) throws IOException { f.getParentFile().mkdirs(); try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes(StandardCharsets.UTF_8)); } }
    static void del(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) del(x); f.delete(); }

    static List<Find.Hit> run(File root, Find.Query q) {
        final ArrayList<Find.Hit> r = new ArrayList<>();
        Find.run(root, q, new Find.Sink() { public void hit(Find.Hit h) { r.add(h); } public void progress(int d, int f) {} }, new AtomicBoolean());
        return r;
    }
    static Find.Query q(int mode, String t) { Find.Query x = new Find.Query(); x.mode = mode; x.text = t; return x; }
    static Set<String> names(List<Find.Hit> l) { TreeSet<String> s = new TreeSet<>(); for (Find.Hit h : l) s.add(h.inner != null ? h.file.getName() + ">" + h.inner : h.file.getName()); return s; }

    public static void main(String[] args) throws Exception {
        File root = new File("/tmp/sdtest/find"); del(root); root.mkdirs();
        write(new File(root, "a.txt"), "hello world\nline two needle here\n");
        write(new File(root, "sub/b.png"), "PNGDATA\u0001\u0002");
        write(new File(root, "sub/deep/c.txt"), "nothing to see");
        write(new File(root, ".hidden/h.txt"), "needle");
        write(new File(root, "skip/.nosearch"), "");
        write(new File(root, "skip/d.txt"), "needle skipped");
        Archive w = new Archive(Archive.WAD);
        w.entries.add(new Entry("PLAYPAL", new byte[768])); w.entries.add(new Entry("TITLEPIC", new byte[20])); w.entries.add(new Entry("D_E1M1", new byte[4]));
        w.save(new File(root, "pack.wad"));
        Archive z = new Archive(Archive.ZIP);
        Entry e = new Entry("TROOA1.png", new byte[10]); e.dir = "sprites/"; z.entries.add(e);
        z.save(new File(root, "p.pk3"));

        check(names(run(root, q(Find.CONTAINS, "txt"))).equals(new TreeSet<>(Arrays.asList("a.txt", "c.txt", "d.txt"))), "contains: finds txt files recursively, skips hidden dirs");
        check(names(run(root, q(Find.PREFIX, "a."))).equals(new TreeSet<>(Arrays.asList("a.txt"))), "prefix");
        check(names(run(root, q(Find.SUFFIX, ".png"))).equals(new TreeSet<>(Arrays.asList("b.png"))), "suffix");
        check(names(run(root, q(Find.WORDS, "txt c"))).equals(new TreeSet<>(Arrays.asList("c.txt"))), "words: all words, any order");
        check(names(run(root, q(Find.REGEX, "^[ab]\\."))).equals(new TreeSet<>(Arrays.asList("a.txt", "b.png"))), "regex");
        check(run(root, q(Find.REGEX, "([")).isEmpty() && !new Find.Name(Find.REGEX, "([").valid, "invalid regex: no hits, flagged invalid");
        Find.Query cur = q(Find.CONTAINS, "txt"); cur.currentOnly = true;
        check(names(run(root, cur)).equals(new TreeSet<>(Arrays.asList("a.txt"))), "current folder only");
        Find.Query img = q(Find.CONTAINS, ""); img.type = Find.T_IMAGES;
        check(names(run(root, img)).equals(new TreeSet<>(Arrays.asList("b.png"))), "type filter: images (empty text = any name)");
        Find.Query dirs = q(Find.CONTAINS, "s"); dirs.type = Find.T_DIRS;
        check(names(run(root, dirs)).equals(new TreeSet<>(Arrays.asList("sub", "skip"))), "type filter: folders only");
        Find.Query hid = q(Find.CONTAINS, "h.txt"); hid.hidden = true;
        check(names(run(root, hid)).equals(new TreeSet<>(Arrays.asList("h.txt"))) && run(root, q(Find.CONTAINS, "h.txt")).isEmpty(), "hidden files only when asked");
        Find.Query ns = q(Find.CONTAINS, "d.txt"); ns.ignoreNoSearch = true;
        check(run(root, ns).isEmpty() && names(run(root, q(Find.CONTAINS, "d.txt"))).contains("d.txt"), ".nosearch folders ignored on request");

        Find.Query ct = q(Find.CONTAINS, "needle"); ct.contents = true;
        List<Find.Hit> ch = run(root, ct);
        check(names(ch).equals(new TreeSet<>(Arrays.asList("a.txt", "d.txt"))), "file contents: a.txt and d.txt (hidden dir excluded)");
        Find.Hit ah = null; for (Find.Hit h : ch) if (h.file.getName().equals("a.txt")) ah = h;
        check(ah != null && ah.note.startsWith("2: line two needle"), "content hit reports line number and text: " + (ah == null ? "-" : ah.note));
        Find.Query cr = q(Find.REGEX, "nee+dle"); cr.contents = true;
        check(names(run(root, cr)).contains("a.txt"), "regex also applies to contents");
        check(run(root, q(Find.CONTAINS, "needle")).isEmpty(), "contents off: name-only search");

        Find.Query in = q(Find.CONTAINS, "TITLE"); in.inner = true;
        List<Find.Hit> ih = run(root, in);
        check(ih.size() == 1 && ih.get(0).inner.equals("TITLEPIC") && ih.get(0).index == 1 && ih.get(0).file.getName().equals("pack.wad"), "inside WAD: lump name + index");
        Find.Query iz = q(Find.CONTAINS, "troo"); iz.inner = true;
        List<Find.Hit> izh = run(root, iz);
        check(izh.size() == 1 && izh.get(0).inner.equals("sprites/TROOA1.png") && izh.get(0).file.getName().equals("p.pk3"), "inside PK3: full entry path");
        check(run(root, q(Find.CONTAINS, "TITLE")).isEmpty(), "inner archives off by default");

        Find.Query sz = q(Find.CONTAINS, ""); sz.type = Find.T_FILES; sz.minSize = 700;
        check(names(run(root, sz)).equals(new TreeSet<>(Arrays.asList("pack.wad"))), "min size (only the 800-byte WAD)");
        Find.Query sm = q(Find.CONTAINS, "txt"); sm.maxSize = 14;
        check(names(run(root, sm)).equals(new TreeSet<>(Arrays.asList("c.txt", "d.txt"))), "max size filters files (a.txt is 33 bytes)");
        Find.Query fut = q(Find.CONTAINS, "txt"); fut.after = System.currentTimeMillis() + 86_400_000L;
        check(run(root, fut).isEmpty(), "date after (future) -> nothing");
        Find.Query old = q(Find.CONTAINS, "txt"); old.before = System.currentTimeMillis() + 86_400_000L;
        check(run(root, old).size() == 3, "date before (future) -> everything");

        final AtomicBoolean stop = new AtomicBoolean(true);
        final int[] n = {0};
        Find.run(root, q(Find.CONTAINS, ""), new Find.Sink() { public void hit(Find.Hit h) { n[0]++; } public void progress(int d, int f) {} }, stop);
        check(n[0] == 0, "cancel flag stops the walk");

        // ---- button order persistence
        String[] all = {"search", "view", "add", "refresh", "recent", "select_all", "sort"}, def = {"search", "view", "add", "refresh"};
        ArrayList<BtnPrefs.Item> d0 = BtnPrefs.load("", all, def);
        check(d0.size() == 7 && d0.get(0).id.equals("search") && d0.get(3).on && !d0.get(4).on, "default: defaults first and enabled, the rest disabled");
        d0.get(0).on = false; BtnPrefs.Item m = d0.remove(2); d0.add(0, m);
        String s = BtnPrefs.save(d0);
        ArrayList<BtnPrefs.Item> d1 = BtnPrefs.load(s, all, def);
        check(BtnPrefs.save(d1).equals(s) && d1.get(0).id.equals("add") && !d1.get(1).on, "save/load round trip keeps order and flags");
        ArrayList<BtnPrefs.Item> d2 = BtnPrefs.load("view:1,bogus:1,view:0,add:0", all, def);
        check(d2.get(0).id.equals("view") && d2.get(0).on && d2.get(1).id.equals("add") && !d2.get(1).on && d2.size() == 7, "unknown / duplicate ids dropped, missing ids appended");
        check(BtnPrefs.enabled("sort:1,view:1,search:0", all, def).equals(Arrays.asList("sort", "view", "add", "refresh")), "enabled(): ordered, newer default-on buttons appear");
        System.out.println(fails == 0 ? "ALL FIND TESTS PASSED" : fails + " FAILED");
        System.exit(fails);
    }
}
