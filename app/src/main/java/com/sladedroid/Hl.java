package com.sladedroid;

import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import java.util.*;

/** Lightweight syntax highlighter for ACS / ZScript / DECORATE / MAPINFO-style lumps and DeHackEd files. */
final class Hl {
    private Hl() {}
    static final class Span extends ForegroundColorSpan { Span(int c) { super(c); } }

    static final int NONE = 0, CODE = 1, DEH = 2;
    static final HashSet<String> KW = set("script function int str bool void if else while for do switch case default break continue return special global world "
            + "define include libdefine library import open enter death respawn lightning unloading disconnect net clientside const static goto until terminate restart suspend "
            + "class struct enum extend native abstract override virtual action states loop stop wait fail var readonly private protected play ui clearscope version "
            + "float double string name color sound state vector2 vector3 array map true false null self super replaces actor "
            + "defaultmap adddefaultmap episode cluster clusterdef skill gameinfo next secretnext sky1 sky2 music levelnum titlepatch par cdtrack nojump nocrouch lookup "
            + "flags var.int var.float const.int new delete in out ignore auto transient deprecated");
    static final HashSet<String> TYPES = set("int8 uint8 int16 uint16 int32 uint32 float double bool string name color sound state textureid spriteid actor class vector2 vector3 quat");
    static final HashSet<String> DEHK = set("thing frame sound weapon ammo pointer cheat misc text patch doom include");

    static HashSet<String> set(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }

    /** NONE for plain text, otherwise the highlighting mode for this lump / file name. */
    static int mode(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        String b = n.contains(".") ? n.substring(0, n.lastIndexOf('.')) : n;
        String x = n.contains(".") ? n.substring(n.lastIndexOf('.') + 1) : "";
        if (x.equals("deh") || x.equals("bex") || b.equals("dehacked")) return DEH;
        switch (x) {
            case "acs": case "zs": case "zsc": case "dec": case "txt": case "cfg": case "ini": case "lua": case "js": case "json": case "gldefs": case "mapinfo": case "decorate": case "zscript": return x.equals("txt") ? NONE : CODE;
            default: break;
        }
        switch (b) {
            case "decorate": case "zscript": case "mapinfo": case "zmapinfo": case "umapinfo": case "gldefs": case "sndinfo": case "sndseq": case "keyconf": case "animdefs": case "textures":
            case "language": case "scripts": case "gameinfo": case "menudef": case "terrain": case "sbarinfo": case "lockdefs": case "cvarinfo": case "modeldef": case "voxeldef": case "fontdefs": return CODE;
            default: return NONE;
        }
    }

    /** Computes colour runs as {start, end, argb} triples (no Android objects: safe on any thread). */
    static int[] scan(CharSequence s, int mode) {
        boolean dark = Theme.dark;
        int cCom = dark ? 0xFF6A9955 : 0xFF2E7D32, cStr = dark ? 0xFFCE9178 : 0xFFB5651D, cNum = dark ? 0xFFB5CEA8 : 0xFF1565C0,
                cKw = dark ? 0xFF569CD6 : 0xFF0D47A1, cType = dark ? 0xFF4EC9B0 : 0xFF00796B, cPre = dark ? 0xFFC586C0 : 0xFF8E24AA, cKey = dark ? 0xFF9CDCFE : 0xFF4527A0;
        int n = s.length();
        int[] out = new int[256 * 3]; int k = 0;
        int i = 0; boolean bol = true;
        while (i < n) {
            char ch = s.charAt(i);
            if (ch == '\n') { bol = true; i++; continue; }
            int st = i, col = 0;
            if (mode == DEH) {
                if (bol && ch == '#') { i = eol(s, i); col = cCom; }
                else if (bol && Character.isLetter(ch)) {
                    int e = i; while (e < n && Character.isLetter(s.charAt(e))) e++;
                    if (DEHK.contains(s.subSequence(i, e).toString().toLowerCase(Locale.ROOT))) { i = eol(s, i); col = cKw; }
                    else {
                        int eq = i; while (eq < n && s.charAt(eq) != '\n' && s.charAt(eq) != '=') eq++;
                        if (eq < n && s.charAt(eq) == '=') { i = eq; col = cKey; } else { i = e; }
                    }
                } else if (ch == '[') { int e = i; while (e < n && s.charAt(e) != ']' && s.charAt(e) != '\n') e++; i = Math.min(n, e + 1); col = cPre; }
                else if (Character.isDigit(ch)) { while (i < n && Character.isDigit(s.charAt(i))) i++; col = cNum; }
                else i++;
                bol = false;
            } else {
                if (ch == '/' && i + 1 < n && s.charAt(i + 1) == '/') { i = eol(s, i); col = cCom; }
                else if (ch == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                    int e = i + 2; while (e + 1 < n && !(s.charAt(e) == '*' && s.charAt(e + 1) == '/')) e++;
                    i = Math.min(n, e + 2); col = cCom;
                } else if (ch == '#' && bol) { i = eol(s, i); col = cPre; }
                else if (ch == '"') {
                    i++; while (i < n && s.charAt(i) != '"' && s.charAt(i) != '\n') { if (s.charAt(i) == '\\' && i + 1 < n) i++; i++; }
                    if (i < n && s.charAt(i) == '"') i++;
                    col = cStr;
                } else if (Character.isDigit(ch)) {
                    i++; while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '.' || s.charAt(i) == '_')) i++;
                    col = cNum;
                } else if (Character.isLetter(ch) || ch == '_') {
                    while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_' || s.charAt(i) == '.')) i++;
                    String w = s.subSequence(st, i).toString().toLowerCase(Locale.ROOT);
                    col = KW.contains(w) ? cKw : TYPES.contains(w) ? cType : 0;
                } else i++;
                if (!Character.isWhitespace(ch)) bol = false;
            }
            if (i <= st) i = st + 1;
            if (col != 0) {
                if (k + 3 > out.length) out = Arrays.copyOf(out, out.length * 2);
                out[k++] = st; out[k++] = i; out[k++] = col;
            }
        }
        return Arrays.copyOf(out, k);
    }

    static int eol(CharSequence s, int i) { while (i < s.length() && s.charAt(i) != '\n') i++; return i; }

    /** Replaces the highlight spans of the editable with the given runs. Must run on the UI thread. */
    static void apply(Editable e, int[] runs) {
        for (Span sp : e.getSpans(0, e.length(), Span.class)) e.removeSpan(sp);
        int n = e.length();
        for (int i = 0; i + 2 < runs.length; i += 3)
            if (runs[i] < n) e.setSpan(new Span(runs[i + 2]), runs[i], Math.min(runs[i + 1], n), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    static void clear(Editable e) { for (Span sp : e.getSpans(0, e.length(), Span.class)) e.removeSpan(sp); }
}
