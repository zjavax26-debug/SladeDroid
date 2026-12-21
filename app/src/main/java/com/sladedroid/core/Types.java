package com.sladedroid.core;

import java.util.*;

/** Entry type detection (by name / namespace / magic bytes). */
public final class Types {
    private Types() {}
    public static final int UNKNOWN = 0, MARKER = 1, TEXT = 2, PALETTE = 3, COLORMAP = 4, PNAMES = 5, TEXTURES = 6,
            ENDOOM = 7, DEMO = 8, GFX = 9, FLAT = 10, IMAGE = 11, SOUND = 12, WAV = 13, AUDIO = 14, MUS = 15,
            MIDI = 16, MAPHEAD = 17, MAPLUMP = 18, BEHAVIOR = 19, ARCHIVE = 20, GENMIDI = 21, FOLDER = 22, VIDEO = 23, COUNT = 24;

    static final HashSet<String> TXT = new HashSet<>(Arrays.asList("DECORATE", "ZSCRIPT", "MAPINFO", "ZMAPINFO",
            "UMAPINFO", "EMAPINFO", "SNDINFO", "SNDSEQ", "GAMEINFO", "KEYCONF", "LOADACS", "LANGUAGE", "ANIMDEFS",
            "DEHACKED", "GLDEFS", "MENUDEF", "CVARINFO", "TERRAIN", "SBARINFO", "LOCKDEFS", "MODELDEF", "VOXELDEF",
            "TEXTMAP", "SCRIPTS", "DIALOGUE", "DMXGUS", "TEXTURES", "FONTDEFS", "REVERBS", "PALVERS", "IWADINFO",
            "COMPAT", "DEHSUPP", "README", "CREDITS"));

    public static int quick(String name, String ns, boolean zip) {
        String n = name.toUpperCase(Locale.ROOT);
        if (zip) return byExt(n, ns.toLowerCase(Locale.ROOT));
        if (n.endsWith("_START") || n.endsWith("_END")) return MARKER;
        switch (n) {
            case "PLAYPAL": return PALETTE;
            case "COLORMAP": return COLORMAP;
            case "PNAMES": return PNAMES;
            case "TEXTURE1": case "TEXTURE2": return TEXTURES;
            case "ENDOOM": return ENDOOM;
            case "GENMIDI": return GENMIDI;
            case "THINGS": case "LINEDEFS": case "SIDEDEFS": case "VERTEXES": case "SEGS": case "SSECTORS":
            case "NODES": case "SECTORS": case "REJECT": case "BLOCKMAP": return MAPLUMP;
            case "BEHAVIOR": return BEHAVIOR;
            case "ENDMAP": return MARKER;
            default: break;
        }
        if (TXT.contains(n)) return TEXT;
        if (n.startsWith("D_")) return MUS;
        if (n.startsWith("DS")) return SOUND;
        if (n.length() == 5 && n.startsWith("DEMO") && Character.isDigit(n.charAt(4))) return DEMO;
        switch (ns) {
            case "flats": return FLAT;
            case "sprites": case "patches": case "textures": case "hires": return GFX;
            case "colormaps": return COLORMAP;
            case "acs": return BEHAVIOR;
            default: return UNKNOWN;
        }
    }

    static int byExt(String n, String dir) {
        int i = n.lastIndexOf('.');
        String x = i < 0 ? "" : n.substring(i + 1);
        switch (x) {
            case "TXT": case "CFG": case "INI": case "MD": case "LUA": case "JSON": case "XML": case "ZS": case "ACS":
            case "DEC": case "HTML": case "CSS": case "JS": case "LOG": case "DEH": case "BEX": case "CSV": case "YML":
            case "YAML": case "GLDEFS": case "ZSC": return TEXT;
            case "PNG": case "JPG": case "JPEG": case "GIF": case "BMP": case "WEBP": return IMAGE;
            case "WAV": return WAV;
            case "OGG": case "MP3": case "FLAC": case "OPUS": return AUDIO;
            case "MP4": case "M4V": case "MKV": case "WEBM": case "3GP": case "MOV": case "AVI": return VIDEO;
            case "MID": case "MIDI": return MIDI;
            case "MUS": return MUS;
            case "WAD": case "PK3": case "PK7": case "ZIP": case "IPK3": case "PKE": return ARCHIVE;
            default: break;
        }
        String b = i < 0 ? n : n.substring(0, i);
        if (TXT.contains(b)) return TEXT;
        if (dir.startsWith("flats/")) return FLAT;
        if (dir.startsWith("sprites/") || dir.startsWith("patches/") || dir.startsWith("graphics/") || dir.startsWith("textures/")) return GFX;
        return UNKNOWN;
    }

    /** Refine type using the first bytes (or the whole lump) of the entry. */
    public static int sniff(byte[] d, int total, int quick) {
        int n = d.length;
        if (n >= 4) {
            int a = d[0] & 0xff, b = d[1] & 0xff, c = d[2] & 0xff, e = d[3] & 0xff;
            if (a == 0x89 && b == 'P' && c == 'N' && e == 'G') return IMAGE;
            if (a == 0xFF && b == 0xD8 && c == 0xFF) return IMAGE;
            if (a == 'G' && b == 'I' && c == 'F' && e == '8') return IMAGE;
            if (a == 'M' && b == 'T' && c == 'h' && e == 'd') return MIDI;
            if (a == 'M' && b == 'U' && c == 'S' && e == 0x1A) return MUS;
            if (a == 'O' && b == 'g' && c == 'g' && e == 'S') return AUDIO;
            if (a == 'f' && b == 'L' && c == 'a' && e == 'C') return AUDIO;
            if (a == 'I' && b == 'D' && c == '3') return AUDIO;
            if (a == 'R' && b == 'I' && c == 'F' && e == 'F' && n >= 12 && d[8] == 'W' && d[9] == 'A' && d[10] == 'V' && d[11] == 'E') return WAV;
            if (a == 0x1A && b == 0x45 && c == 0xDF && e == 0xA3) return VIDEO;                       // Matroska / WebM
            if (n >= 12 && d[4] == 'f' && d[5] == 't' && d[6] == 'y' && d[7] == 'p') return VIDEO;       // MP4 / MOV / 3GP
            if (a == 'R' && b == 'I' && c == 'F' && e == 'F' && n >= 12 && d[8] == 'A' && d[9] == 'V' && d[10] == 'I') return VIDEO;
            if (a == 'P' && b == 'K' && c == 3 && e == 4) return ARCHIVE;
            if ((a == 'I' || a == 'P') && b == 'W' && c == 'A' && e == 'D') return ARCHIVE;
        }
        if (quick != UNKNOWN) return quick;
        if (isDmx(d, total)) return SOUND;
        if (isDoomPic(d, total)) return GFX;
        if (n >= 2 && (d[0] & 0xff) == 0xFF && (d[1] & 0xe0) == 0xe0 && ((d[1] >> 1) & 3) != 0) return AUDIO;
        if (total == 4096 || total == 4160 || total == 8192) return FLAT;
        if (looksText(d)) return TEXT;
        return UNKNOWN;
    }

    public static boolean isDmx(byte[] d, int total) {
        if (d.length < 8 || d[0] != 3 || d[1] != 0) return false;
        int rate = Bin.u16(d, 2), cnt = Bin.i32(d, 4);
        return rate >= 4000 && rate <= 48000 && cnt > 0 && cnt + 8 <= total && total - (cnt + 8) < 64;
    }

    public static boolean isDoomPic(byte[] d, int total) {
        if (d.length < 12 || total < 12) return false;
        int w = Bin.u16(d, 0), h = Bin.u16(d, 2);
        if (w < 1 || w > 4096 || h < 1 || h > 4096) return false;
        int tab = 8 + 4 * w;
        if (total < tab + 1) return false;
        for (int x = 0; x < w && 12 + 4 * x <= d.length; x++) {
            int o = Bin.i32(d, 8 + 4 * x);
            if (o < tab || o >= total) return false;
        }
        int p = Bin.i32(d, 8), guard = 0;
        while (p >= 0 && p < d.length) {
            int row = d[p] & 0xff;
            if (row == 0xff) return true;
            if (p + 3 >= d.length) return true;
            p += 4 + (d[p + 1] & 0xff);
            if (++guard > 512) break;
        }
        return p <= total;
    }

    public static boolean looksText(byte[] d) {
        int n = Math.min(d.length, 1024);
        if (n == 0) return false;
        int bad = 0, hi = 0;
        for (int i = 0; i < n; i++) {
            int c = d[i] & 0xff;
            if (c == 0) return false;
            if (c < 32 && c != 9 && c != 10 && c != 13) bad++;
            else if (c >= 127) hi++;
        }
        return bad == 0 && hi * 20 < n;
    }
}
