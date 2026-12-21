import com.sladedroid.core.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Sprite Offset features in the core: PNG grAb, Auto/HUD classification, colour replace, ENDOOM, dup policy, undo, .bk. */
public class SpriteTest {
    static int fails = 0;
    static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }

    public static void main(String[] a) throws Exception {
        File dir = new File("/tmp/sdtest/sprite"); dir.mkdirs();
        // ---- PNG grAb
        BufferedImage bi = new BufferedImage(5, 4, BufferedImage.TYPE_INT_ARGB);
        bi.setRGB(1, 1, 0xFFFF0000);
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); ImageIO.write(bi, "png", bo);
        byte[] png = bo.toByteArray();
        check(Png.isPng(png) && Png.readOffsets(png) == null, "plain PNG has no grAb");
        check(Arrays.equals(Png.size(png), new int[]{5, 4}), "IHDR size");
        byte[] g = Png.withOffsets(png, -12, 34);
        check(Arrays.equals(Png.readOffsets(g), new int[]{-12, 34}), "grAb written and read back (negative X)");
        byte[] g2 = Png.withOffsets(g, 7, -9);
        check(Arrays.equals(Png.readOffsets(g2), new int[]{7, -9}) && g2.length == g.length, "grAb replaced, not duplicated");
        BufferedImage back = ImageIO.read(new ByteArrayInputStream(g2));
        check(back != null && back.getWidth() == 5 && back.getRGB(1, 1) == 0xFFFF0000, "PNG with grAb still decodes (ImageIO + CRC ok)");
        boolean bad = false; try { Png.withOffsets(new byte[]{1, 2, 3}, 0, 0); } catch (IllegalArgumentException e) { bad = true; }
        check(bad, "withOffsets rejects non-PNG");

        // ---- Auto view mode
        check(SpriteTools.classify(40, 60, 20, 58) == SpriteTools.SPRITE, "monster sprite (centre/bottom origin) -> Sprite");
        check(SpriteTools.classify(80, 60, -120, -110) == SpriteTools.HUD, "weapon on 320x200 screen -> HUD");
        check(SpriteTools.classify(0, 0, 0, 0) == SpriteTools.SPRITE, "empty image -> Sprite");
        check(SpriteTools.classify(100, 40, 0, 0) == SpriteTools.SPRITE, "ambiguous -> Sprite");

        // ---- colour replace
        int[] px = {0xFFFF0000, 0xFFFE0301, 0xFF00FF00, 0x00FF0000, 0x80FF0000};
        int n = SpriteTools.replaceColors(px, 0xFFFF0000, 0xFF0000FF, 5);
        check(n == 3 && px[0] == 0xFF0000FF && px[1] == 0xFF0000FF && px[2] == 0xFF00FF00 && px[3] == 0x00FF0000 && (px[4] >>> 24) == 0x80 && (px[4] & 0xFFFFFF) == 0x0000FF, "replace with tolerance keeps alpha, skips transparent");
        int[] p2 = {0xFFFF0000};
        SpriteTools.replaceColors(p2, 0xFFFF0000, 0x80FFFFFF, 0);
        check((p2[0] >>> 24) == 0x80, "replacement alpha scales pixel alpha");

        // ---- ENDOOM
        Charset cp = Charset.forName("IBM437");
        boolean same = true;
        for (int i = 0x80; i < 0x100; i++) if (Endoom.CP437.charAt(i) != new String(new byte[]{(byte) i}, cp).charAt(0)) same = false;
        check(Endoom.CP437.length() == 256 && same, "CP437 table matches IBM437 for 0x80-0xFF");
        check(Endoom.CP437.charAt(0x41) == 'A' && Endoom.CP437.charAt(0xDB) == '\u2588' && Endoom.CP437.charAt(1) == '\u263a', "glyph samples (A, full block, smiley)");
        byte[] en = new byte[Endoom.SIZE];
        en[0] = 'H'; en[1] = 0x1E; en[2] = 'i'; en[3] = (byte) 0xF4;
        check(Endoom.fg(en, 0) == 14 && Endoom.bg(en, 0) == 1 && !Endoom.blink(en, 0) && Endoom.fg(en, 1) == 4 && Endoom.bg(en, 1) == 7 && Endoom.blink(en, 1), "attribute decoding (fg/bg/blink)");
        check(Endoom.text(en).startsWith("Hi\n") && Endoom.text(en).length() == 3 + 24, "text export trims trailing blanks");

        // ---- WAD duplicates: map-scoped lumps are NOT duplicates; repeated lump names are
        Archive w = new Archive(Archive.WAD);
        String[] names = {"S_START", "TROOA1", "TROOA1", "S_END", "MAP01", "THINGS", "LINEDEFS", "MAP02", "THINGS", "LINEDEFS", "README", "readme", "F_START", "F_END"};
        for (String nm : names) w.entries.add(new Entry(nm, new byte[1]));
        List<Archive.DupGroup> gs = w.duplicateGroups();
        check(gs.size() == 2, "WAD: TROOA1 and README are duplicated, THINGS/LINEDEFS per map and S_START/F_START markers are not (" + gs.size() + ")");
        Archive w2 = new Archive(Archive.WAD);
        for (String nm : new String[]{"MAP01", "THINGS", "MAP01", "THINGS", "LINEDEFS"}) w2.entries.add(new Entry(nm, new byte[1]));
        check(w2.duplicateGroups().size() == 1 && w2.duplicateGroups().get(0).key.equals("MAP01"), "two MAP01 headers = 1 duplicate; their lumps stay separate");
        // keep policy by key: first
        int rm = w.removeDuplicates(false, null);
        check(rm == 2 && w.entries.size() == names.length - 2, "remove duplicates keeps one of each, all others untouched");
        // preferred entry retained
        Archive w3 = new Archive(Archive.WAD);
        Entry x1 = new Entry("AAA", new byte[]{1}), x2 = new Entry("AAA", new byte[]{2});
        x1.dirty = false; x2.dirty = false; w3.entries.add(x1); w3.entries.add(x2);
        w3.removeDuplicates(false, x2);
        check(w3.entries.size() == 1 && w3.entries.get(0) == x2, "preferred (edited/selected) entry is retained");
        // ZIP: case-insensitive + backslash normalised
        Archive z = new Archive(Archive.ZIP);
        Entry z1 = new Entry("Tex.png", new byte[1]); z1.dir = "Graphics/"; Entry z2 = new Entry("tex.PNG", new byte[1]); z2.dir = "graphics/";
        z.entries.add(z1); z.entries.add(z2); z.entries.add(new Entry("other.png", new byte[1]));
        check(z.duplicateGroups().size() == 1, "ZIP duplicate keys are case-insensitive");

        // ---- undo / redo
        Archive u = new Archive(Archive.WAD);
        Entry e1 = new Entry("A", "one".getBytes()), e2 = new Entry("B", "two".getBytes());
        u.entries.add(e1); u.entries.add(e2);
        u.pushUndo(); e1.set("ONE".getBytes()); u.modified = true;
        u.pushUndo(); u.entries.remove(e2); u.entries.add(new Entry("C", new byte[0]));
        check(u.canUndo() && u.undo(), "undo (delete+add)");
        check(u.entries.size() == 2 && u.entries.get(1) == e2 && new String(e1.data()).equals("ONE"), "state restored after undo #1");
        check(u.undo() && new String(e1.data()).equals("one") && !u.modified, "undo #2 restores data and modified flag");
        check(!u.canUndo() && u.canRedo() && u.redo() && new String(e1.data()).equals("ONE"), "redo");
        check(u.redo() && u.entries.size() == 2 && u.entries.get(1).name.equals("C"), "redo #2");
        u.pushUndo(); u.entries.clear();
        check(u.undo() && u.entries.size() == 2, "undo after new action");

        // ---- save with backup + validation
        Archive s = new Archive(Archive.WAD);
        s.entries.add(new Entry("DATA", "v1".getBytes()));
        File f = new File(dir, "b.wad"); f.delete(); for (File q : dir.listFiles()) if (q.getName().startsWith("b.wad.bk")) q.delete();
        s.save(f, true);
        check(s.lastBackup == null && f.exists(), "first save: nothing to back up");
        s.entries.get(0).set("v2".getBytes()); s.save(f, true);
        check(s.lastBackup != null && s.lastBackup.getName().equals("b.wad.bk") && new String(Archive.open(s.lastBackup).entries.get(0).data()).equals("v1"), "second save keeps the previous version as .bk");
        s.entries.get(0).set("v3".getBytes()); s.save(f, true);
        check(s.lastBackup.getName().equals("b.wad.bk1") && new File(dir, "b.wad.bk").exists(), "existing backups are never overwritten (numbered)");
        check(new String(Archive.open(f).entries.get(0).data()).equals("v3") && !s.canUndo(), "latest data installed; undo history cleared after save");
        s.entries.get(0).set("v4".getBytes()); s.save(f, false);
        check(s.lastBackup == null && new String(Archive.open(f).entries.get(0).data()).equals("v4"), "save without backup replaces the file");

        System.out.println(fails == 0 ? "SPRITE TESTS PASSED" : fails + " SPRITE TESTS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
