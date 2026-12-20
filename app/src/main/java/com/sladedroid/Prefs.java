package com.sladedroid;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static SharedPreferences sp;
    static void init(Context c) { sp = c.getSharedPreferences("sladedroid", 0); }
    static String s(String k, String d) { return sp.getString(k, d); }
    static int i(String k, int d) { return sp.getInt(k, d); }
    static boolean b(String k, boolean d) { return sp.getBoolean(k, d); }
    static void put(String k, String v) { sp.edit().putString(k, v).apply(); }
    static void put(String k, int v) { sp.edit().putInt(k, v).apply(); }
    static void put(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
}
