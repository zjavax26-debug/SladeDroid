package com.sladedroid;

import com.sladedroid.core.*;
import java.io.File;

/** Palette / patch lookup: current archive first, then the "base resource archive" (e.g. DOOM2.WAD). */
final class Res {
    static Archive base; static String basePath;

    static Archive base() {
        String p = Prefs.s("base", "");
        if (p.isEmpty()) return null;
        if (base != null && p.equals(basePath)) return base;
        try { base = Archive.open(new File(p)); basePath = p; } catch (Exception e) { base = null; basePath = null; }
        return base;
    }
    static byte[] patch(Archive a, String name) {
        Entry e = a == null ? null : a.find(name);
        if (e == null) { Archive b = base(); if (b != null) e = b.find(name); }
        return e == null ? null : e.data();
    }
    static byte[] playpal(Archive a) { return patch(a, "PLAYPAL"); }
}
