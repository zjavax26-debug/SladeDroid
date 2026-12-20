package com.sladedroid;

import java.util.HashMap;

/** Tiny i18n table (English / Spanish) - no resource files, instant language switching. */
final class L {
    static final HashMap<String, String> m = new HashMap<>();
    static String lang = "en";

    static void set(String l) {
        lang = l;
        m.clear();
        int idx = l.equals("es") ? 2 : 1;
        for (String s : LText.T) {
            String[] p = s.split("\\|");
            m.put(p[0], p.length > idx ? p[idx] : p[1]);
        }
    }
    static String t(String k) { String v = m.get(k); return v == null ? k : v; }
    static String f(String k, Object... a) { return String.format(t(k), a); }
}
