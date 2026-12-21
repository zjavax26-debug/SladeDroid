import com.sladedroid.core.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** ZIP/PK3 tests: duplicate paths (old SLADE), data descriptors, damaged directory, SFX prefix, Zip64, streaming. */
public class ZipTest {
    static int fails = 0;
    static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }
    static long crc(byte[] b) { CRC32 c = new CRC32(); c.update(b); return c.getValue(); }
    static byte[] rnd(int n, long seed) { byte[] b = new byte[n]; new Random(seed).nextBytes(b); return b; }

    public static void main(String[] a) throws Exception {
        File dir = new File("/tmp/sdtest/zip"); dir.mkdirs();
        File fixture = new File(a.length > 0 ? a[0] : "core-tests/fixtures/duplicate.zip");

        // ---- 1. the user's real file: same path twice (5235 and 17863 bytes)
        Archive d = Archive.open(fixture);
        check(d.kind == Archive.ZIP && d.entries.size() == 2, "duplicate.zip opens with BOTH entries");
        check(d.entries.get(0).path().equals(d.entries.get(1).path()), "both entries share the same path");
        check(d.entries.get(0).data().length == 5235 && d.entries.get(1).data().length == 17863, "each copy reads its OWN data (5235 / 17863 bytes)");
        check(d.duplicatePaths().size() == 1 && d.duplicateGroups().get(0).entries.size() == 2, "duplicateGroups() reports the repeated path");
        byte[] first = d.entries.get(0).data(), second = d.entries.get(1).data();
        // PNG signature on both
        check(first[1] == 'P' && first[2] == 'N' && first[3] == 'G' && second[1] == 'P' && second[2] == 'N' && second[3] == 'G', "both are valid PNG data");

        // ---- 2. save keeps both (old code dropped the second copy)
        File o1 = new File(dir, "dup_saved.zip");
        d.save(o1);
        Archive d2 = Archive.open(o1);
        check(d2.entries.size() == 2 && Arrays.equals(d2.entries.get(0).data(), first) && Arrays.equals(d2.entries.get(1).data(), second), "save+reopen keeps both copies byte-exact");
        // ---- 3. edit one copy, the other must stay
        d2.entries.get(1).set("edited".getBytes());
        d2.save(o1);
        Archive d3 = Archive.open(o1);
        check(d3.entries.size() == 2 && Arrays.equals(d3.entries.get(0).data(), first) && new String(d3.entries.get(1).data()).equals("edited"), "editing one duplicate leaves the other intact");
        // ---- 4. dedupe keeps the last
        Archive d4 = Archive.open(fixture);
        int rem = d4.removeDuplicates(true, null);
        check(rem == 1 && d4.entries.size() == 1 && d4.entries.get(0).data().length == 17863, "removeDuplicates(keepLast) keeps the last copy");
        Archive d4b = Archive.open(fixture);
        check(d4b.removeDuplicates(false, null) == 1 && d4b.entries.get(0).data().length == 5235, "removeDuplicates keeps the first copy by default");
        Archive d4c = Archive.open(fixture);
        d4c.entries.get(1).set("edited".getBytes());
        d4c.removeDuplicates(false, null);
        check(d4c.entries.size() == 1 && new String(d4c.entries.get(0).data()).equals("edited"), "the edited copy is the one retained");
        // ---- 5. repeated saves in place
        Archive d5 = Archive.open(fixture);
        File o5 = new File(dir, "dup_inplace.zip"); Files.copy(fixture.toPath(), o5.toPath(), StandardCopyOption.REPLACE_EXISTING);
        d5.file = o5; d5.save(o5); d5.save(o5);
        Archive d5b = Archive.open(o5);
        check(d5b.entries.size() == 2 && Arrays.equals(d5b.entries.get(1).data(), second), "two consecutive saves over the same file");

        // ---- 6. archive made by java.util.zip (data descriptors) with duplicate names via raw writer
        File dd = new File(dir, "descr.zip");
        byte[] b1 = rnd(100000, 1), b2 = new byte[300000], b3 = "hello".getBytes();
        try (ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(dd))) {
            zo.putNextEntry(new ZipEntry("sprites/A.lmp")); zo.write(b1); zo.closeEntry();
            zo.putNextEntry(new ZipEntry("textures/B.png")); zo.write(b2); zo.closeEntry();
            zo.putNextEntry(new ZipEntry("empty/")); zo.closeEntry();
            zo.putNextEntry(new ZipEntry("readme.txt")); zo.write(b3); zo.closeEntry();
        }
        Archive da = Archive.open(dd);
        check(da.entries.size() == 3 && Arrays.equals(da.find("A").data(), b1) && Arrays.equals(da.find("B").data(), b2) && Arrays.equals(da.find("readme").data(), b3), "zip with data descriptors, folders skipped");
        check(da.find("A").dir.equals("sprites/"), "folder prefix preserved");

        // ---- 7. damaged central directory: recover from local headers
        byte[] raw = Files.readAllBytes(dd.toPath());
        File dmg = new File(dir, "damaged.zip");
        int cut = lastIndexOf(raw, new byte[]{'P', 'K', 1, 2}) ;           // start of central directory
        Files.write(dmg.toPath(), Arrays.copyOf(raw, cut));                  // no central dir, no EOCD
        Archive dr = Archive.open(dmg);
        check(dr.recovered >= 3 && dr.entries.size() == 3 && Arrays.equals(dr.find("A").data(), b1) && Arrays.equals(dr.find("B").data(), b2), "recovery without central directory (" + dr.entries.size() + " entries)");
        check(dr.modified, "recovered archive is flagged so the user saves a clean copy");
        File fixed = new File(dir, "recovered_saved.zip"); dr.save(fixed);
        Archive df = Archive.open(fixed);
        check(df.recovered == 0 && df.entries.size() == 3 && Arrays.equals(df.find("B").data(), b2), "saving a recovered archive writes a proper directory");
        // truncated in the middle of the last entry: keeps the complete ones
        File trunc = new File(dir, "trunc.zip");
        Files.write(trunc.toPath(), Arrays.copyOf(raw, 100000 + 300000 / 4));
        Archive dt = Archive.open(trunc);
        check(dt.entries.size() >= 1 && Arrays.equals(dt.find("A").data(), b1), "truncated file: complete entries recovered");

        // ---- 8. SFX / prefixed data
        File sfx = new File(dir, "prefixed.zip");
        byte[] junk = rnd(1234, 9), all = new byte[junk.length + raw.length];
        System.arraycopy(junk, 0, all, 0, junk.length); System.arraycopy(raw, 0, all, junk.length, raw.length);
        Files.write(sfx.toPath(), all);
        Archive ds = Archive.open(sfx);
        check(ds.entries.size() == 3 && Arrays.equals(ds.find("A").data(), b1), "zip with prepended data");

        // ---- 9. Zip64 (70000 entries -> zip64 end record), written by us, read by us and by java.util.zip
        File big = new File(dir, "many.zip");
        try (Zip.Out zo = new Zip.Out(new BufferedOutputStream(new FileOutputStream(big)))) {
            for (int i = 0; i < 70000; i++) zo.addBytes("f/" + i + ".txt", ("n" + i).getBytes());
        }
        Archive dm = Archive.open(big);
        check(dm.entries.size() == 70000, "70000 entries (zip64 directory) read back: " + dm.entries.size());
        try (ZipFile jz = new ZipFile(big)) { check(jz.size() == 70000, "java.util.zip agrees with our zip64 writer"); }

        // ---- 10. lazy non-zip source streamed into a zip (addStream) + big entry
        File src = new File(dir, "big.bin"); byte[] bigData = new byte[3_000_000];
        for (int i = 0; i < bigData.length; i++) bigData[i] = (byte) ((i * 31) ^ (i >> 7));
        Files.write(src.toPath(), bigData);
        Archive ls = new Archive(Archive.ZIP);
        Entry le = Entry.ofFile(src); le.dir = "data/"; ls.entries.add(le);
        ls.entries.add(new Entry("small.txt", "x".getBytes()));
        File lo = new File(dir, "streamed.zip"); ls.save(lo);
        Archive lr = Archive.open(lo);
        check(lr.entries.size() == 2 && Arrays.equals(lr.find("big").data(), bigData), "file streamed into zip with data descriptor");
        // pass-through copy (raw) keeps compressed bytes
        Entry bigE = lr.find("big"); long cs = bigE.zcsize, cc = bigE.zcrc;
        lr.save(lo);
        Entry bigE2 = Archive.open(lo).find("big");
        check(bigE2.zcsize == cs && bigE2.zcrc == cc && Arrays.equals(bigE2.data(), bigData), "unmodified entries are copied raw (same compressed bytes after re-save)");

        // ---- 11. unicode names
        Archive u = new Archive(Archive.ZIP);
        Entry ue = new Entry("ñandú_日本.txt", "x".getBytes()); ue.dir = "música/"; u.entries.add(ue);
        File uf = new File(dir, "uni.zip"); u.save(uf);
        check(Archive.open(uf).entries.get(0).path().equals("música/ñandú_日本.txt"), "UTF-8 names round-trip");
        try (ZipFile jz = new ZipFile(uf)) { check(jz.getEntry("música/ñandú_日本.txt") != null, "other readers see UTF-8 names"); }

        // ---- 12. garbage is rejected, not crashed
        File g = new File(dir, "garbage.zip"); Files.write(g.toPath(), rnd(5000, 3));
        boolean thrown = false; try { Archive.open(g); } catch (IOException e) { thrown = true; }
        check(thrown, "non-zip data -> IOException");

        System.out.println(fails == 0 ? "ZIP TESTS PASSED" : fails + " ZIP TESTS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static int lastIndexOf(byte[] h, byte[] n) {
        outer:
        for (int i = h.length - n.length; i >= 0; i--) { for (int j = 0; j < n.length; j++) if (h[i + j] != n[j]) continue outer; return i; }
        return -1;
    }
}
