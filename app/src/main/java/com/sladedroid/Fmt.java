package com.sladedroid;

import com.sladedroid.core.*;
import java.io.File;
import java.util.Locale;

final class Fmt {
    static String size(long n) {
        if (n < 1024) return n + " B";
        if (n < 1048576) return String.format(Locale.US, "%.1f KB", n / 1024.0);
        return String.format(Locale.US, "%.1f MB", n / 1048576.0);
    }
    static final String[] TAG = {"LMP", "MRK", "TXT", "PAL", "CMP", "PNM", "TEX", "END", "DEM", "GFX", "FLT", "IMG", "SND", "WAV", "AUD", "MUS", "MID", "MAP", "MPL", "BEH", "ARC", "GMD", "", "VID"};
    static final int[] COL = {0xFF78909C, 0xFFB0BEC5, 0xFF5C6BC0, 0xFFEC407A, 0xFF8D6E63, 0xFF26A69A, 0xFF26A69A, 0xFF7E57C2, 0xFFBDBDBD,
            0xFF43A047, 0xFF9CCC65, 0xFF66BB6A, 0xFFFB8C00, 0xFFFFA726, 0xFFF57C00, 0xFF8E24AA, 0xFFAB47BC, 0xFFE53935, 0xFFEF9A9A,
            0xFF6D4C41, 0xFFD32F2F, 0xFF9575CD, 0xFFFFB300, 0xFF00ACC1};
    static String tag(int t) { return t >= 0 && t < TAG.length ? TAG[t] : ""; }
    static int color(int t) { return t >= 0 && t < COL.length ? COL[t] : COL[0]; }

    static String ext(int type) {
        switch (type) {
            case Types.TEXT: return ".txt";
            case Types.IMAGE: return ".png";
            case Types.WAV: return ".wav";
            case Types.MIDI: return ".mid";
            case Types.MUS: return ".mus";
            case Types.AUDIO: return ".ogg";
            case Types.ARCHIVE: return ".wad";
            case Types.VIDEO: return ".mp4";
            default: return ".lmp";
        }
    }
    static String safe(String s, boolean keepSlash) { return s.replaceAll(keepSlash ? "[\\\\:*?\"<>|]" : "[/\\\\:*?\"<>|]", "_"); }

    static String fileName(Entry e, Archive a) {
        if (a != null && a.kind == Archive.ZIP) return safe(e.path(), true);
        String n = safe(e.name, false);
        return n.contains(".") ? n : n + ext(e.type);
    }

    // explorer icons
    static String fext(File f) { String n = f.getName(); int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }
    static String ftag(File f) { String x = fext(f).toUpperCase(Locale.ROOT); return x.length() > 4 ? x.substring(0, 4) : (x.isEmpty() ? "FILE" : x); }
    static int fcolor(File f) {
        String x = fext(f);
        if (Archive.looksLikeArchive(f.getName())) return 0xFFD32F2F;
        switch (x) {
            case "png": case "jpg": case "jpeg": case "gif": case "bmp": case "webp": return 0xFF43A047;
            case "wav": case "ogg": case "mp3": case "mid": case "midi": case "mus": case "flac": return 0xFF8E24AA;
            case "txt": case "cfg": case "ini": case "md": case "json": case "xml": case "lua": case "acs": return 0xFF5C6BC0;
            case "apk": return 0xFF00897B;
            case "mp4": case "m4v": case "mkv": case "webm": case "3gp": case "mov": case "avi": case "ts": case "flv": case "wmv": case "mpg": case "mpeg": return 0xFF00ACC1;
            case "lmp": case "deh": case "bex": return 0xFF78909C;
            default: return 0xFF90A4AE;
        }
    }
}
