package com.sladedroid;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import com.sladedroid.core.Archive;

/** File explorer tab (Mix-Silver style): breadcrumbs, typed icons, multi-select with action bar, copy/cut/paste. */
class ExplorerView extends Panel {
    File dir;
    final ArrayList<File> items = new ArrayList<>();
    final LinkedHashSet<File> sel = new LinkedHashSet<>();
    static final ArrayList<File> clip = new ArrayList<>();
    static boolean cut;
    final MainActivity c = MainActivity.I;
    final LinearLayout root, crumbs, selBar, pasteBar;
    final HorizontalScrollView crumbScroll, selScroll;
    final ListView list; final TextView empty, pasteTv;
    final BaseAdapter ad;
    int sort = Prefs.i("sort", 0); boolean hidden = Prefs.b("hidden", false);
    final SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

    ExplorerView(File start) {
        dir = start;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        LinearLayout top = new LinearLayout(c); top.setBackgroundColor(Theme.surface); top.setGravity(Gravity.CENTER_VERTICAL);
        crumbScroll = new HorizontalScrollView(c); crumbScroll.setHorizontalScrollBarEnabled(false);
        crumbs = new LinearLayout(c); crumbs.setGravity(Gravity.CENTER_VERTICAL); crumbScroll.addView(crumbs);
        top.addView(crumbScroll, new LinearLayout.LayoutParams(0, Ui.dp(44), 1));
        TextView more = Ui.ibtn(c, "⋮", v -> menu(v)); more.setTextColor(Theme.text);
        top.addView(more);
        root.addView(top);
        list = new ListView(c);
        list.setDivider(new android.graphics.drawable.ColorDrawable(Theme.line)); list.setDividerHeight(1);
        ad = new BaseAdapter() {
            public int getCount() { return items.size(); }
            public Object getItem(int i) { return items.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) { Row r = v == null ? new Row() : (Row) v; r.bind(items.get(i)); return r; }
        };
        list.setAdapter(ad);
        list.setOnItemClickListener((p, v, i, id) -> click(items.get(i)));
        list.setOnItemLongClickListener((p, v, i, id) -> { toggle(items.get(i)); return true; });
        FrameLayout fl = new FrameLayout(c);
        fl.addView(list);
        empty = Ui.tv(c, L.t("empty_folder"), 15, Theme.sub); empty.setGravity(Gravity.CENTER);
        fl.addView(empty, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        root.addView(fl, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        pasteBar = new LinearLayout(c); pasteBar.setBackgroundColor(Theme.bar); pasteBar.setGravity(Gravity.CENTER_VERTICAL);
        pasteTv = Ui.tv(c, "", 14, Theme.barText); pasteTv.setPadding(Ui.dp(14), 0, 0, 0);
        pasteBar.addView(pasteTv, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        pasteBar.addView(Ui.btn(c, L.t("paste"), v -> paste()));
        pasteBar.addView(Ui.btn(c, L.t("cancel"), v -> { clip.clear(); upd(); }));
        root.addView(pasteBar);
        selScroll = new HorizontalScrollView(c); selScroll.setBackgroundColor(Theme.bar); selScroll.setHorizontalScrollBarEnabled(false);
        selBar = new LinearLayout(c); selScroll.addView(selBar);
        root.addView(selScroll);
        go(start);
    }

    class Row extends LinearLayout {
        final FileIcon ic; final TextView n, s;
        Row() {
            super(c);
            setOrientation(HORIZONTAL); setGravity(Gravity.CENTER_VERTICAL); setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(12), Ui.dp(7));
            ic = new FileIcon(c); addView(ic);
            LinearLayout col = new LinearLayout(c); col.setOrientation(VERTICAL); col.setPadding(Ui.dp(12), 0, 0, 0);
            n = Ui.tv(c, "", 16, Theme.text); n.setSingleLine(true);
            s = Ui.tv(c, "", 12, Theme.sub); s.setSingleLine(true);
            col.addView(n); col.addView(s);
            addView(col, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        }
        void bind(File f) {
            boolean d = f.isDirectory();
            ic.set(d, d ? "" : Fmt.ftag(f), d ? 0xFFFFB300 : Fmt.fcolor(f));
            n.setText(f.getName());
            s.setText((d ? "" : Fmt.size(f.length()) + " · ") + df.format(new Date(f.lastModified())));
            setBackgroundColor(sel.contains(f) ? Theme.sel : 0);
        }
    }

    View view() { return root; }

    void onShow() { reload(); }

    void go(File d) {
        if (d == null || !d.isDirectory()) return;
        dir = d; sel.clear();
        title = d.getName().isEmpty() ? "/" : d.getName();
        reload();
        MainActivity.I.refreshTabs();
    }

    void reload() {
        items.clear();
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) if (hidden || !f.getName().startsWith(".")) items.add(f);
        Collections.sort(items, (x, y) -> {
            if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
            switch (sort) {
                case 1: return Long.compare(y.lastModified(), x.lastModified());
                case 2: return Long.compare(y.length(), x.length());
                case 3: { int r = Fmt.fext(x).compareTo(Fmt.fext(y)); if (r != 0) return r; break; }
                default: break;
            }
            return x.getName().compareToIgnoreCase(y.getName());
        });
        buildCrumbs();
        upd();
    }

    void buildCrumbs() {
        crumbs.removeAllViews();
        ArrayList<File> chain = new ArrayList<>();
        for (File f = dir; f != null; f = f.getParentFile()) chain.add(0, f);
        for (int i = 0; i < chain.size(); i++) {
            final File f = chain.get(i);
            String nm = f.getName().isEmpty() ? "/" : f.getName();
            TextView t = Ui.btn(c, nm, v -> go(f));
            t.setTextColor(i == chain.size() - 1 ? Theme.text : Theme.accent);
            t.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
            crumbs.addView(t);
            if (i < chain.size() - 1) crumbs.addView(Ui.tv(c, "›", 16, Theme.sub));
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(View.FOCUS_RIGHT));
    }

    void upd() {
        ad.notifyDataSetChanged();
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        pasteBar.setVisibility(clip.isEmpty() ? View.GONE : View.VISIBLE);
        pasteTv.setText((cut ? "✂ " : "⎘ ") + clip.size());
        selScroll.setVisibility(sel.isEmpty() ? View.GONE : View.VISIBLE);
        selBar.removeAllViews();
        if (sel.isEmpty()) return;
        TextView n = Ui.tv(c, sel.size() + "", 15, Theme.barText); n.setPadding(Ui.dp(14), 0, Ui.dp(6), 0); n.setGravity(Gravity.CENTER_VERTICAL);
        selBar.addView(n, new LinearLayout.LayoutParams(-2, Ui.dp(46)));
        add(L.t("copy"), () -> { clipSel(false); }); add(L.t("cut"), () -> { clipSel(true); });
        add(L.t("delete"), this::delete);
        if (sel.size() == 1) add(L.t("rename"), this::rename);
        add(L.t("select_all"), () -> { sel.addAll(items); upd(); });
        File one = sel.size() == 1 ? sel.iterator().next() : null;
        if (one != null && one.isFile() && Archive.looksLikeArchive(one.getName())) {
            add(L.t("set_base"), () -> { Prefs.put("base", one.getPath()); Ui.toast(L.t("base_set")); sel.clear(); upd(); });
        }
        if (one != null && one.isFile()) add(L.t("open_hex"), () -> MainActivity.I.openHexFile(one));
        add("✕", () -> { sel.clear(); upd(); });
    }

    void add(String s, Runnable r) { selBar.addView(Ui.btn(c, s, v -> r.run())); ((TextView) selBar.getChildAt(selBar.getChildCount() - 1)).setTextColor(Theme.barText); }

    void toggle(File f) { if (!sel.remove(f)) sel.add(f); upd(); }

    void click(File f) {
        if (!sel.isEmpty()) { toggle(f); return; }
        if (f.isDirectory()) go(f); else MainActivity.I.openFile(f);
    }

    boolean back() {
        if (!sel.isEmpty()) { sel.clear(); upd(); return true; }
        File p = dir.getParentFile();
        if (p != null && p.canRead()) { go(p); return true; }
        return false;
    }

    void clipSel(boolean c) { clip.clear(); clip.addAll(sel); cut = c; sel.clear(); upd(); }

    void delete() {
        ArrayList<File> l = new ArrayList<>(sel);
        Ui.confirm(c, L.f("delete_n", l.size()), () -> work(() -> { for (File f : l) del(f); }));
    }

    void rename() {
        File f = sel.iterator().next();
        Ui.prompt(c, L.t("rename"), f.getName(), s -> {
            if (!s.isEmpty() && !f.renameTo(new File(dir, s))) Ui.toast(L.t("failed"));
            sel.clear(); reload();
        });
    }

    void paste() {
        ArrayList<File> l = new ArrayList<>(clip);
        boolean mv = cut;
        clip.clear();
        work(() -> {
            for (File f : l) {
                File t = new File(dir, f.getName());
                for (int k = 1; t.exists(); k++) t = new File(dir, "copy" + k + "_" + f.getName());
                if (mv && f.renameTo(t)) continue;
                copy(f, t);
                if (mv) del(f);
            }
        });
    }

    void work(MainActivity.Job j) {
        MainActivity.I.busy(L.t("working"), j, err -> { if (err != null) Ui.toast(String.valueOf(err.getMessage())); sel.clear(); reload(); });
    }

    static void copy(File s, File d) throws IOException {
        if (s.isDirectory()) {
            d.mkdirs();
            File[] l = s.listFiles();
            if (l != null) for (File f : l) copy(f, new File(d, f.getName()));
        } else {
            try (InputStream in = new FileInputStream(s); OutputStream o = new FileOutputStream(d)) {
                byte[] b = new byte[65536]; int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
            }
        }
    }
    static void del(File f) {
        File[] l = f.isDirectory() ? f.listFiles() : null;
        if (l != null) for (File x : l) del(x);
        f.delete();
    }

    void menu(View v) {
        String[] sorts = {L.t("sort_name"), L.t("sort_date"), L.t("sort_size"), L.t("sort_type")};
        Ui.menu(c, v, new String[]{L.t("new_folder"), L.t("new_file"), L.t("new_wad_here"), L.t("sort") + ": " + sorts[sort], (hidden ? "☑ " : "☐ ") + L.t("hidden"), L.t("select_all"), L.t("refresh")}, new Runnable[]{
                () -> Ui.prompt(c, L.t("new_folder"), "", s -> { if (!s.isEmpty()) new File(dir, s).mkdirs(); reload(); }),
                () -> Ui.prompt(c, L.t("new_file"), "new.txt", s -> { try { if (!s.isEmpty()) new File(dir, s).createNewFile(); } catch (IOException x) { Ui.toast(L.t("failed")); } reload(); }),
                () -> MainActivity.I.newArchive(Archive.WAD, dir),
                () -> { sort = (sort + 1) % 4; Prefs.put("sort", sort); reload(); },
                () -> { hidden = !hidden; Prefs.put("hidden", hidden); reload(); },
                () -> { sel.addAll(items); upd(); },
                this::reload});
    }
}
