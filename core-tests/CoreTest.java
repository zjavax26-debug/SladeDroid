import com.sladedroid.core.*;
import java.io.*;
import java.util.*;

public class CoreTest {
    static int fails = 0;
    static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }

    public static void main(String[] a) throws Exception {
        File dir = new File("/tmp/sdtest"); dir.mkdirs();
        // ---- WAD roundtrip
        Archive w = new Archive(Archive.WAD);
        w.entries.add(new Entry("MAP01", new byte[0]));
        w.entries.add(new Entry("THINGS", new byte[0]));
        w.entries.add(new Entry("LINEDEFS", new byte[0]));
        w.entries.add(new Entry("SIDEDEFS", new byte[0]));
        w.entries.add(new Entry("VERTEXES", new byte[0]));
        w.entries.add(new Entry("SECTORS", new byte[0]));
        w.entries.add(new Entry("F_START", new byte[0]));
        w.entries.add(new Entry("FLAT1", new byte[4096]));
        w.entries.add(new Entry("F_END", new byte[0]));
        w.entries.add(new Entry("README", "hello world\n".getBytes()));
        File f = new File(dir, "t.wad");
        // build a map: square with 4 lines, 2 things
        MapData m = new MapData();
        m.verts.add(new MapData.V(0, 0)); m.verts.add(new MapData.V(128, 0)); m.verts.add(new MapData.V(128, 128)); m.verts.add(new MapData.V(0, 128));
        for (int i = 0; i < 4; i++) { MapData.L l = new MapData.L(); l.v1 = i; l.v2 = (i + 1) % 4; l.flags = 1; l.front = 0; m.lines.add(l); }
        MapData.T t = new MapData.T(); t.x = 64; t.y = 64; t.angle = 90; t.type = 1; t.flags = 7; m.things.add(t);
        m.save(w, 0);
        w.save(f);
        Archive r = Archive.open(f);
        check(r.entries.size() == 10 && r.kind == Archive.WAD && !r.iwad, "wad reopen: 10 entries");
        check(new String(r.find("README").data()).equals("hello world\n"), "lump data preserved");
        check(r.maps().length == 1 && r.maps()[0] == 0, "map header detected");
        check(r.namespaces()[7].equals("flats"), "flat namespace");
        MapData m2 = MapData.load(r, 0);
        check(m2 != null && m2.verts.size() == 4 && m2.lines.size() == 4 && m2.things.size() == 1 && m2.things.get(0).angle == 90, "map load/save doom format");
        m2.things.get(0).x = 100; m2.save(r, 0); r.save(f);
        Archive r2 = Archive.open(f);
        check(MapData.load(r2, 0).things.get(0).x == 100, "map edit persisted after 2nd save");
        // hexen format
        r2.entries.add(5, new Entry("BEHAVIOR", new byte[16]));
        MapData hx = MapData.load(r2, 0); check(hx.format == 1, "hexen detected via BEHAVIOR");
        // ---- ZIP roundtrip
        Archive z = new Archive(Archive.ZIP);
        Entry e1 = new Entry("a.txt", "abc".getBytes()); e1.dir = "docs/"; z.entries.add(e1);
        z.entries.add(new Entry("root.bin", new byte[]{1, 2, 3}));
        File zf = new File(dir, "t.pk3"); z.save(zf);
        Archive zr = Archive.open(zf);
        check(zr.kind == Archive.ZIP && zr.entries.size() == 2, "zip reopen");
        check(zr.find("a") != null && new String(zr.find("a").data()).equals("abc") && zr.find("a").dir.equals("docs/"), "zip folder + data");
        zr.entries.get(0).set("changed".getBytes()); zr.save(zf);
        check(new String(Archive.open(zf).entries.get(0).data()).length() > 0, "zip save after lazy read");
        // ---- Gfx
        int[] pal = new int[256]; for (int i = 0; i < 256; i++) pal[i] = 0xFF000000 | (i << 16) | ((255 - i) << 8) | (i * 7 & 255);
        int[] px = new int[16 * 8]; for (int i = 0; i < px.length; i++) px[i] = (i % 5 == 0) ? 0 : pal[(i * 3) & 255];
        byte[] pic = Gfx.encodePic(px, 16, 8, -3, 5, pal);
        check(Types.isDoomPic(pic, pic.length), "encoded pic is recognised as Doom picture");
        Gfx.Img im = Gfx.decodePic(pic, pal);
        boolean same = im.w == 16 && im.h == 8 && im.ox == -3 && im.oy == 5;
        for (int i = 0; i < px.length && same; i++) same = im.px[i] == px[i];
        check(same, "pic encode/decode roundtrip incl. transparency + offsets");
        check(Gfx.decodeFlat(new byte[4096], pal).w == 64, "flat 64x64");
        // ---- Snd
        byte[] wav = new byte[44 + 100]; System.arraycopy(new byte[0], 0, wav, 0, 0);
        byte[] wv = Snd.dmxToWav(Snd.wavToDmx(makeWav(22050, 200)));
        check(Types.isDmx(Snd.wavToDmx(makeWav(22050, 200)), 8 + 32 + 200), "wav->dmx valid header");
        check(Bin.i32(wv, 24) == 22050 && Bin.i32(wv, 40) == 200, "dmx->wav rate/len roundtrip");
        // ---- MUS
        byte[] mus = {'M', 'U', 'S', 0x1A, 0, 0, 16, 0, 1, 0, 0, 0, 1, 0, 0, 0,
                (byte) 0x40, 0, 5,                 // ch0 controller 0 (program) = 5
                (byte) 0x90, (byte) 0xBC, 100, 10, // ch0 play note 60 vol 100, last, delay 10
                (byte) 0x80, 60, 20,               // ch0 release note 60, last, delay 20
                (byte) 0x60};                      // score end
        byte[] mid = Mus.toMidi(mus);
        check(mid.length > 30 && mid[0] == 'M' && mid[14] == 'M' && mid[mid.length - 3] == (byte) 0xFF && mid[mid.length - 2] == 0x2F, "MUS->MIDI structure (header, track, end-of-track)");
        int trkLen = ((mid[18] & 255) << 24) | ((mid[19] & 255) << 16) | ((mid[20] & 255) << 8) | (mid[21] & 255);
        check(trkLen == mid.length - 22, "MIDI track length field matches");
        // note-on present with velocity 100, then delta 10 before note-off
        boolean on = false, off = false;
        for (int i = 22; i < mid.length - 2; i++) { if (mid[i] == (byte) 0x90 && mid[i + 1] == 60 && mid[i + 2] == 100) on = true; if (mid[i - 1] == 10 && mid[i] == (byte) 0x80 && mid[i + 1] == 60) off = true; }
        check(on && off, "note on (vel 100) and timed note off found");
        // ---- Types
        check(Types.quick("DSPISTOL", "", false) == Types.SOUND && Types.quick("D_E1M1", "", false) == Types.MUS && Types.quick("FLAT1", "flats", false) == Types.FLAT, "type by name/namespace");
        check(Types.sniff("MThd....".getBytes(), 8, 0) == Types.MIDI && Types.sniff("just text here\n".getBytes(), 15, 0) == Types.TEXT, "type by magic/text");
        // ---- TextureX
        byte[] pn = new byte[4 + 8]; Bin.p32(pn, 0, 1); Bin.putName8(pn, 4, "WALL00_1");
        byte[] tx = new byte[4 + 4 + 22 + 10]; Bin.p32(tx, 0, 1); Bin.p32(tx, 4, 8);
        Bin.putName8(tx, 8, "STARTAN1"); Bin.p16(tx, 20, 16); Bin.p16(tx, 22, 8); Bin.p16(tx, 28, 1);
        Bin.p16(tx, 30, 0); Bin.p16(tx, 32, 0); Bin.p16(tx, 34, 0);
        ArrayList<TextureX.Tex> tl = TextureX.parse(tx, TextureX.pnames(pn));
        check(tl.size() == 1 && tl.get(0).name.equals("STARTAN1") && tl.get(0).w == 16 && tl.get(0).patches.get(0).name.equals("WALL00_1"), "TEXTURE1 parse");
        int[] rend = TextureX.render(tl.get(0), n -> pic, pal);
        check(rend.length == 128 && rend[1] == px[1], "texture render uses patch pixels");
        check(TextureX.toZdoom(tl).contains("Texture \"STARTAN1\", 16, 8"), "ZDoom TEXTURES export");
        // ---- UDMF
        Archive u = new Archive(Archive.WAD);
        u.entries.add(new Entry("MAP01", new byte[0]));
        u.entries.add(new Entry("TEXTMAP", "namespace = \"zdoom\";\nvertex { x = 0.0; y = 0.0; }\nvertex { x = 64.0; y = 32.0; }\nlinedef { v1 = 0; v2 = 1; sidefront = 0; }\nthing { x = 8.0; y = 8.0; type = 3001; angle = 45; }\n".getBytes()));
        u.entries.add(new Entry("ENDMAP", new byte[0]));
        MapData um = MapData.load(u, 0);
        check(um != null && um.format == 2 && um.verts.size() == 2 && um.lines.size() == 1 && um.things.get(0).type == 3001, "UDMF parse");
        System.out.println(fails == 0 ? "ALL TESTS PASSED" : fails + " FAILED");
        System.exit(fails);
    }

    static byte[] makeWav(int rate, int n) {
        byte[] w = new byte[44 + n * 2];
        String h = "RIFF"; for (int i = 0; i < 4; i++) w[i] = (byte) h.charAt(i);
        Bin.p32(w, 4, 36 + n * 2); for (int i = 0; i < 4; i++) w[8 + i] = (byte) "WAVE".charAt(i); for (int i = 0; i < 4; i++) w[12 + i] = (byte) "fmt ".charAt(i);
        Bin.p32(w, 16, 16); Bin.p16(w, 20, 1); Bin.p16(w, 22, 1); Bin.p32(w, 24, rate); Bin.p32(w, 28, rate * 2); Bin.p16(w, 32, 2); Bin.p16(w, 34, 16);
        for (int i = 0; i < 4; i++) w[36 + i] = (byte) "data".charAt(i); Bin.p32(w, 40, n * 2);
        for (int i = 0; i < n; i++) Bin.p16(w, 44 + i * 2, (int) (Math.sin(i / 10.0) * 12000));
        return w;
    }
}
