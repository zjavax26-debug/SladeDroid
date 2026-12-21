package com.sladedroid;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.util.*;

/** "Archive information" window: container details, compatible image/sprite totals and duplicate counts with Show lists. */
final class ArchiveInfo {
    private ArchiveInfo() {}

    static boolean isImage(int t) { return t == Types.GFX || t == Types.IMAGE; }

    /** Entry types without needing the (slow) content sniff: by name / namespace. */
    static int typeOf(Archive a, Entry e, String ns) {
        if (e.type >= 0) return e.type;
        return Types.quick(e.name, ns, a.kind == Archive.ZIP);
    }

    static void head(LinearLayout b, String t) {
        TextView h = Ui.tv(b.getContext(), t, 13, Theme.accent);
        h.setAllCaps(true); h.setPadding(0, Ui.dp(10), 0, Ui.dp(2));
        b.addView(h);
    }

    static void row(LinearLayout b, String k, String v, Runnable show, Runnable tap) {
        Context c = b.getContext();
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, Ui.dp(5), 0, Ui.dp(5));
        TextView kt = Ui.tv(c, k, 14, Theme.sub);
        r.addView(kt, new LinearLayout.LayoutParams(0, Ui.WC, 4));
        TextView vt = Ui.tv(c, v, 14, Theme.text);
        vt.setGravity(Gravity.END); vt.setMaxLines(2); vt.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        r.addView(vt, new LinearLayout.LayoutParams(0, Ui.WC, 6));
        if (tap != null) { vt.setOnClickListener(x -> tap.run()); vt.setTextColor(Theme.accent); }
        if (show != null) {
            TextView s = Ui.tv(c, L.t("show"), 14, Theme.accent);
            s.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(2), Ui.dp(4));
            s.setOnClickListener(x -> show.run());
            r.addView(s);
        }
        b.addView(r);
    }

    /** Container section rows (type, size, entries, sprites, duplicates). */
    static void addArchive(LinearLayout box, Archive a) {
        Context c = box.getContext();
        head(box, L.t("arch_info"));
        if (a.file != null) row(box, L.t("path"), a.file.getPath(), null, () -> {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("path", a.file.getPath())); Ui.toast(L.t("path_copied")); }
        });
        row(box, L.t("type"), a.kind == Archive.WAD ? (a.iwad ? "IWAD" : "PWAD") : "PK3/ZIP", null, null);
        long size = 0;
        if (a.file != null && a.file.exists()) size = a.file.length(); else for (Entry e : a.entries) size += e.size();
        row(box, L.t("size"), Fmt.size(size), null, null);
        row(box, L.t("entries"), String.valueOf(a.entries.size()), null, null);
        if (a.kind == Archive.WAD) row(box, L.t("m_maps"), String.valueOf(a.maps().length), null, null);

        String[] ns = a.kind == Archive.WAD ? a.namespaces() : null;
        int total = 0;
        for (int i = 0; i < a.entries.size(); i++) if (isImage(typeOf(a, a.entries.get(i), ns == null ? a.entries.get(i).dir : ns[i]))) total++;
        row(box, L.t("sprites_total"), String.valueOf(total), null, null);

        List<Archive.DupGroup> groups = a.duplicateGroups();
        ArrayList<Archive.DupGroup> img = new ArrayList<>();
        for (Archive.DupGroup g : groups) {
            Entry e = g.entries.get(0);
            if (isImage(typeOf(a, e, a.kind == Archive.WAD ? ns[a.entries.indexOf(e)] : e.dir))) img.add(g);
        }
        row(box, L.t("sprites_dup"), String.valueOf(img.size()), img.isEmpty() ? null : () -> list(c, L.t("sprites_dup"), a, img), null);
        row(box, L.t("lumps_dup"), String.valueOf(groups.size()), groups.isEmpty() ? null : () -> list(c, L.t("lumps_dup"), a, groups), null);
        if (a.recovered > 0) row(box, L.t("recovered"), String.valueOf(a.recovered), null, null);
    }

    static void list(Context c, String title, Archive a, List<Archive.DupGroup> gs) {
        ArrayList<String> l = new ArrayList<>();
        for (Archive.DupGroup g : gs) {
            Entry e = g.entries.get(0);
            l.add((a.kind == Archive.ZIP ? e.path() : e.name) + "   ×" + g.entries.size());
        }
        ListView lv = new ListView(c);
        lv.setAdapter(new ArrayAdapter<String>(c, android.R.layout.simple_list_item_1, l) {
            @Override public View getView(int p, View v, android.view.ViewGroup g) {
                TextView t = (TextView) super.getView(p, v, g);
                t.setTextColor(Theme.text); t.setTextSize(14); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                return t;
            }
        });
        new AlertDialog.Builder(c).setTitle(title + " (" + l.size() + ")").setView(lv).setPositiveButton(L.t("close"), null).show();
    }

    static void show(Context c, String title, Archive a, String[][] extra) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(20), Ui.dp(4), Ui.dp(20), Ui.dp(4));
        if (a != null) addArchive(box, a);
        if (extra != null && extra.length > 0) {
            head(box, L.t("sprite_info"));
            for (String[] kv : extra) row(box, kv[0], kv[1], null, null);
        }
        ScrollView sv = new ScrollView(c);
        sv.addView(box);
        new AlertDialog.Builder(c).setTitle(title).setView(sv).setPositiveButton(L.t("ok"), null).show();
    }
}
