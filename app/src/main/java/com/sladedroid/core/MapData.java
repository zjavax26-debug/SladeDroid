package com.sladedroid.core;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Doom / Hexen / UDMF map geometry (vertices, linedefs, things). UDMF is read-only. */
public class MapData {
    public static class V { public int x, y; public V() {} public V(int x, int y) { this.x = x; this.y = y; } }
    public static class L {
        public int v1, v2, flags, special, tag, front = -1, back = -1;
        public int[] args = new int[5];
    }
    public static class T {
        public int x, y, z, angle, type, flags, special, tid;
        public int[] args = new int[5];
    }

    public int format; // 0 Doom, 1 Hexen, 2 UDMF
    public final ArrayList<V> verts = new ArrayList<>();
    public final ArrayList<L> lines = new ArrayList<>();
    public final ArrayList<T> things = new ArrayList<>();

    public boolean editable() { return format != 2; }
    public String formatName() { return format == 0 ? "Doom" : format == 1 ? "Hexen" : "UDMF"; }

    public static MapData load(Archive a, int head) {
        int end = a.mapEnd(head);
        Entry th = null, ld = null, vx = null, tm = null;
        boolean beh = false;
        for (int i = head + 1; i < end; i++) {
            Entry e = a.entries.get(i);
            switch (e.name.toUpperCase(Locale.ROOT)) {
                case "THINGS": th = e; break;
                case "LINEDEFS": ld = e; break;
                case "VERTEXES": vx = e; break;
                case "TEXTMAP": tm = e; break;
                case "BEHAVIOR": beh = true; break;
                default: break;
            }
        }
        MapData m = new MapData();
        if (tm != null) { m.format = 2; m.parseUdmf(new String(tm.data(), StandardCharsets.UTF_8)); return m; }
        if (th == null || ld == null || vx == null) return null;
        m.format = beh ? 1 : 0;
        byte[] b = vx.data();
        for (int i = 0; i + 4 <= b.length; i += 4) m.verts.add(new V(Bin.s16(b, i), Bin.s16(b, i + 2)));
        b = ld.data();
        int rs = beh ? 16 : 14;
        for (int i = 0; i + rs <= b.length; i += rs) {
            L l = new L();
            l.v1 = Bin.u16(b, i); l.v2 = Bin.u16(b, i + 2); l.flags = Bin.u16(b, i + 4);
            if (beh) {
                l.special = b[i + 6] & 0xff;
                for (int k = 0; k < 5; k++) l.args[k] = b[i + 7 + k] & 0xff;
                l.tag = l.args[0]; l.front = Bin.s16(b, i + 12); l.back = Bin.s16(b, i + 14);
            } else {
                l.special = Bin.u16(b, i + 6); l.tag = Bin.u16(b, i + 8);
                l.front = Bin.s16(b, i + 10); l.back = Bin.s16(b, i + 12);
            }
            m.lines.add(l);
        }
        b = th.data();
        rs = beh ? 20 : 10;
        for (int i = 0; i + rs <= b.length; i += rs) {
            T t = new T();
            if (beh) {
                t.tid = Bin.u16(b, i); t.x = Bin.s16(b, i + 2); t.y = Bin.s16(b, i + 4); t.z = Bin.s16(b, i + 6);
                t.angle = Bin.s16(b, i + 8); t.type = Bin.u16(b, i + 10); t.flags = Bin.u16(b, i + 12);
                t.special = b[i + 14] & 0xff;
                for (int k = 0; k < 5; k++) t.args[k] = b[i + 15 + k] & 0xff;
            } else {
                t.x = Bin.s16(b, i); t.y = Bin.s16(b, i + 2); t.angle = Bin.s16(b, i + 4);
                t.type = Bin.u16(b, i + 6); t.flags = Bin.u16(b, i + 8);
            }
            m.things.add(t);
        }
        return m;
    }

    public MapData copy() {
        MapData m = new MapData();
        m.format = format;
        for (V v : verts) m.verts.add(new V(v.x, v.y));
        for (L l : lines) { L c = new L(); c.v1 = l.v1; c.v2 = l.v2; c.flags = l.flags; c.special = l.special; c.tag = l.tag; c.front = l.front; c.back = l.back; c.args = l.args.clone(); m.lines.add(c); }
        for (T t : things) { T c = new T(); c.x = t.x; c.y = t.y; c.z = t.z; c.angle = t.angle; c.type = t.type; c.flags = t.flags; c.special = t.special; c.tid = t.tid; c.args = t.args.clone(); m.things.add(c); }
        return m;
    }

    /** Writes THINGS / LINEDEFS / VERTEXES back into the archive (Doom & Hexen formats). */
    public void save(Archive a, int head) {
        if (!editable()) return;
        boolean hx = format == 1;
        int ls = hx ? 16 : 14, ts = hx ? 20 : 10;
        byte[] vb = new byte[verts.size() * 4], lb = new byte[lines.size() * ls], tb = new byte[things.size() * ts];
        for (int i = 0; i < verts.size(); i++) { Bin.p16(vb, i * 4, verts.get(i).x); Bin.p16(vb, i * 4 + 2, verts.get(i).y); }
        for (int i = 0; i < lines.size(); i++) {
            L l = lines.get(i); int o = i * ls;
            Bin.p16(lb, o, l.v1); Bin.p16(lb, o + 2, l.v2); Bin.p16(lb, o + 4, l.flags);
            if (hx) {
                lb[o + 6] = (byte) l.special;
                for (int k = 0; k < 5; k++) lb[o + 7 + k] = (byte) l.args[k];
                Bin.p16(lb, o + 12, l.front); Bin.p16(lb, o + 14, l.back);
            } else {
                Bin.p16(lb, o + 6, l.special); Bin.p16(lb, o + 8, l.tag); Bin.p16(lb, o + 10, l.front); Bin.p16(lb, o + 12, l.back);
            }
        }
        for (int i = 0; i < things.size(); i++) {
            T t = things.get(i); int o = i * ts;
            if (hx) {
                Bin.p16(tb, o, t.tid); Bin.p16(tb, o + 2, t.x); Bin.p16(tb, o + 4, t.y); Bin.p16(tb, o + 6, t.z);
                Bin.p16(tb, o + 8, t.angle); Bin.p16(tb, o + 10, t.type); Bin.p16(tb, o + 12, t.flags);
                tb[o + 14] = (byte) t.special;
                for (int k = 0; k < 5; k++) tb[o + 15 + k] = (byte) t.args[k];
            } else {
                Bin.p16(tb, o, t.x); Bin.p16(tb, o + 2, t.y); Bin.p16(tb, o + 4, t.angle); Bin.p16(tb, o + 6, t.type); Bin.p16(tb, o + 8, t.flags);
            }
        }
        int end = a.mapEnd(head);
        for (int i = head + 1; i < end; i++) {
            Entry e = a.entries.get(i);
            switch (e.name.toUpperCase(Locale.ROOT)) {
                case "VERTEXES": e.set(vb); break;
                case "LINEDEFS": e.set(lb); break;
                case "THINGS": e.set(tb); break;
                default: break;
            }
        }
        a.modified = true;
    }

    /** minX, minY, maxX, maxY */
    public int[] bounds() {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (V v : verts) { b[0] = Math.min(b[0], v.x); b[1] = Math.min(b[1], v.y); b[2] = Math.max(b[2], v.x); b[3] = Math.max(b[3], v.y); }
        if (verts.isEmpty()) for (T t : things) { b[0] = Math.min(b[0], t.x); b[1] = Math.min(b[1], t.y); b[2] = Math.max(b[2], t.x); b[3] = Math.max(b[3], t.y); }
        if (b[0] > b[2]) return new int[]{-128, -128, 128, 128};
        return b;
    }

    // ------------------------------------------------------------ UDMF (read only)
    void parseUdmf(String s) {
        s = s.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", " ");
        int i = 0, n = s.length();
        while (i < n) {
            int b = s.indexOf('{', i);
            if (b < 0) break;
            int e = s.indexOf('}', b);
            if (e < 0) break;
            String[] toks = s.substring(i, b).replace(';', ' ').trim().split("\\s+");
            String kind = toks.length == 0 ? "" : toks[toks.length - 1].toLowerCase(Locale.ROOT);
            HashMap<String, String> kv = new HashMap<>();
            for (String part : s.substring(b + 1, e).split(";")) {
                int q = part.indexOf('=');
                if (q > 0) kv.put(part.substring(0, q).trim().toLowerCase(Locale.ROOT), part.substring(q + 1).trim().replace("\"", ""));
            }
            switch (kind) {
                case "vertex": verts.add(new V(num(kv, "x", 0), num(kv, "y", 0))); break;
                case "linedef": {
                    L l = new L();
                    l.v1 = num(kv, "v1", 0); l.v2 = num(kv, "v2", 0); l.special = num(kv, "special", 0); l.tag = num(kv, "id", 0);
                    l.front = num(kv, "sidefront", -1); l.back = num(kv, "sideback", -1);
                    for (int k = 0; k < 5; k++) l.args[k] = num(kv, "arg" + k, 0);
                    if ("true".equals(kv.get("blocking"))) l.flags |= 1;
                    if ("true".equals(kv.get("twosided")) || l.back >= 0) l.flags |= 4;
                    lines.add(l);
                    break;
                }
                case "thing": {
                    T t = new T();
                    t.x = num(kv, "x", 0); t.y = num(kv, "y", 0); t.z = num(kv, "height", 0); t.angle = num(kv, "angle", 0);
                    t.type = num(kv, "type", 0); t.tid = num(kv, "id", 0); t.special = num(kv, "special", 0);
                    for (int k = 0; k < 5; k++) t.args[k] = num(kv, "arg" + k, 0);
                    things.add(t);
                    break;
                }
                default: break;
            }
            i = e + 1;
        }
    }

    static int num(HashMap<String, String> kv, String k, int def) {
        String v = kv.get(k);
        if (v == null) return def;
        try { return (int) Math.round(Double.parseDouble(v)); } catch (NumberFormatException e) { return def; }
    }

    // ------------------------------------------------------------ thing info
    static final HashMap<Integer, String> NAMES = new HashMap<>();
    static {
        String t = "1:Player 1 start,2:Player 2 start,3:Player 3 start,4:Player 4 start,11:Deathmatch start,14:Teleport destination,"
                + "5:Blue keycard,6:Yellow keycard,13:Red keycard,38:Red skull key,39:Yellow skull key,40:Blue skull key,"
                + "2001:Shotgun,2002:Chaingun,2003:Rocket launcher,2004:Plasma rifle,2005:Chainsaw,2006:BFG9000,82:Super shotgun,"
                + "2007:Ammo clip,2008:Shotgun shells,2010:Rocket,2047:Cell,2048:Box of bullets,2049:Box of shells,2046:Box of rockets,17:Cell pack,8:Backpack,"
                + "2011:Stimpack,2012:Medikit,2013:Soul sphere,2014:Health bonus,2015:Armor bonus,2018:Green armor,2019:Blue armor,83:Megasphere,"
                + "2022:Invulnerability,2023:Berserk,2024:Invisibility,2025:Radiation suit,2026:Computer map,2045:Light amp goggles,"
                + "3004:Zombieman,9:Shotgun guy,65:Chaingunner,3001:Imp,3002:Demon,58:Spectre,3006:Lost soul,3005:Cacodemon,69:Hell knight,"
                + "3003:Baron of Hell,64:Arch-vile,66:Revenant,67:Mancubus,68:Arachnotron,71:Pain elemental,84:Wolfenstein SS,72:Commander Keen,"
                + "16:Cyberdemon,7:Spider mastermind,88:Boss brain,89:Boss shooter,87:Spawn spot,2035:Barrel,70:Burning barrel,"
                + "10:Bloody mess,12:Bloody mess 2,15:Dead player,18:Dead zombieman,19:Dead sergeant,20:Dead imp,21:Dead demon,22:Dead cacodemon,23:Dead lost soul,"
                + "24:Pool of blood,25:Impaled human,26:Twitching impaled human,27:Skull on pole,28:Five skulls shish kebab,29:Pile of skulls and candles,"
                + "30:Tall techno pillar,31:Short green pillar,32:Tall red pillar,33:Short red pillar,34:Candle,35:Candelabra,36:Short green pillar w/ heart,"
                + "37:Short red pillar w/ skull,41:Evil eye,42:Floating skull,43:Burnt tree,44:Tall blue firestick,45:Tall green firestick,46:Tall red firestick,"
                + "47:Brown stump,48:Tall techno column,54:Large brown tree,55:Short blue firestick,56:Short green firestick,57:Short red firestick,"
                + "2028:Floor lamp,85:Tall techno floor lamp,86:Short techno floor lamp,2029:Hanging victim twitching";
        for (String s : t.split(",")) { int c = s.indexOf(':'); NAMES.put(Integer.parseInt(s.substring(0, c)), s.substring(c + 1)); }
    }

    public static String thingName(int type) { String n = NAMES.get(type); return n == null ? "#" + type : n; }

    /** 0 player, 1 monster, 2 item/weapon, 3 key, 4 other. */
    public static int thingCat(int t) {
        switch (t) {
            case 1: case 2: case 3: case 4: case 11: case 14: return 0;
            case 5: case 6: case 13: case 38: case 39: case 40: return 3;
            case 3004: case 9: case 65: case 3001: case 3002: case 58: case 3006: case 3005: case 69: case 3003: case 64:
            case 66: case 67: case 68: case 71: case 84: case 72: case 16: case 7: case 88: case 89: return 1;
            default:
                if ((t >= 2001 && t <= 2008) || (t >= 2010 && t <= 2015) || t == 2018 || t == 2019 || (t >= 2022 && t <= 2026)
                        || (t >= 2045 && t <= 2049) || t == 17 || t == 8 || t == 82 || t == 83) return 2;
                return 4;
        }
    }
}
