package com.sladedroid;

import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.sladedroid.core.*;
import java.util.Locale;

class HexPanel extends EntryPanel {
    final LinearLayout root; final ListView list; byte[] d; boolean dirty; final BaseAdapter ad;

    HexPanel(Archive a, Entry en) {
        super(a, en);
        d = en.data().clone();
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        root.addView(Ui.bar(c, en.name + " (hex)", Ui.ibtn(c, "⇥", v -> goTo()), Ui.ibtn(c, "✓", v -> save()), Ui.ibtn(c, "⋮", v -> menu(v))));
        list = new ListView(c);
        ad = new BaseAdapter() {
            public int getCount() { return (d.length + 15) / 16; }
            public Object getItem(int i) { return null; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) {
                TextView t = v != null ? (TextView) v : new TextView(MainActivity.I);
                t.setTypeface(Typeface.MONOSPACE); t.setTextSize(11.5f); t.setTextColor(Theme.text); t.setPadding(Ui.dp(8), Ui.dp(5), Ui.dp(4), Ui.dp(5));
                t.setText(row(i));
                return t;
            }
        };
        list.setAdapter(ad); list.setDivider(null);
        list.setOnItemClickListener((p, v, i, id) -> editRow(i));
        root.addView(list, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
    }

    String row(int i) {
        StringBuilder h = new StringBuilder(), s = new StringBuilder();
        int o = i * 16;
        for (int k = 0; k < 16; k++) {
            if (o + k < d.length) {
                int b = d[o + k] & 0xff;
                h.append(String.format(Locale.US, "%02X ", b));
                s.append(b >= 32 && b < 127 ? (char) b : '.');
            } else h.append("   ");
        }
        return String.format(Locale.US, "%06X  %s %s", o, h, s);
    }

    void editRow(int i) {
        int o = i * 16, n = Math.min(16, d.length - o);
        StringBuilder h = new StringBuilder();
        for (int k = 0; k < n; k++) h.append(String.format(Locale.US, "%02X ", d[o + k] & 0xff));
        Ui.prompt(MainActivity.I, String.format(Locale.US, "%06X", o), h.toString().trim(), s -> {
            String[] p = s.trim().split("\\s+");
            try {
                byte[] nb = new byte[p.length];
                for (int k = 0; k < p.length; k++) nb[k] = (byte) Integer.parseInt(p[k], 16);
                byte[] r = new byte[d.length - n + nb.length];
                System.arraycopy(d, 0, r, 0, o);
                System.arraycopy(nb, 0, r, o, nb.length);
                System.arraycopy(d, o + n, r, o + nb.length, d.length - o - n);
                d = r; dirty = true; ad.notifyDataSetChanged(); MainActivity.I.refreshTabs();
            } catch (NumberFormatException x) { Ui.toast(L.t("bad_hex")); }
        });
    }

    void goTo() {
        Ui.prompt(MainActivity.I, L.t("goto_offset"), "0", s -> {
            try { list.setSelection(Integer.parseInt(s.trim(), 16) / 16); } catch (NumberFormatException x) { Ui.toast(L.t("bad_hex")); }
        });
    }

    void save() { if (commit(d)) dirty = false; MainActivity.I.refreshTabs(); }
    void saveThen(Runnable ok) { if (dirty) save(); if (!dirty) ok.run(); }
    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("export")}, new Runnable[]{() -> export(Fmt.fileName(e, a), d)});
    }

    View view() { return root; }
    boolean dirty() { return dirty; }
    String label() { return dirty ? title + " •" : title; }
}
