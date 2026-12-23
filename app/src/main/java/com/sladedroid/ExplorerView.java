package com.sladedroid;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import com.sladedroid.core.Archive;
import com.sladedroid.core.Find;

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
    final ListView list; final GridView grid; final TextView empty, pasteTv, status;
    FilterBar fbar; Toolbar.Bar tbar; int seenRev, qMode;
    final BaseAdapter ad;
    final HashMap<String, Integer> counts = new HashMap<>();
    int sort = Prefs.i("sort", 0), viewMode = Prefs.i("view", 0); boolean hidden = Prefs.b("hidden", false), desc = Prefs.b("sort_desc", false);
    String query = "";
    final SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

    ExplorerView(File start) {
        dir = start;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        LinearLayout top = new LinearLayout(c); top.setBackgroundColor(Theme.surface); top.setGravity(Gravity.CENTER_VERTICAL);
        TextView up = Ui.ibtn(c, "↑", v -> { File p = dir.getParentFile(); if (p != null && p.canRead()) go(p); }); up.setTextColor(Theme.text);
        top.addView(up);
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
        grid = new GridView(c);
        grid.setNumColumns(GridView.AUTO_FIT); grid.setColumnWidth(Ui.dp(96)); grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(Ui.dp(4)); grid.setPadding(Ui.dp(4), Ui.dp(6), Ui.dp(4), Ui.dp(6)); grid.setClipToPadding(false);
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return items.size(); }
            public Object getItem(int i) { return items.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) { Cell r = v == null ? new Cell() : (Cell) v; r.bind(items.get(i)); return r; }
        });
        grid.setOnItemClickListener((p, v, i, id) -> click(items.get(i)));
        grid.setOnItemLongClickListener((p, v, i, id) -> { toggle(items.get(i)); return true; });
        FrameLayout fl = new FrameLayout(c);
        fl.addView(list); fl.addView(grid);
        empty = Ui.tv(c, L.t("empty_folder"), 15, Theme.sub); empty.setGravity(Gravity.CENTER);
        fl.addView(empty, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        root.addView(fl, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        status = Ui.tv(c, "", 12, Theme.sub); status.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4)); status.setBackgroundColor(Theme.surface); status.setSingleLine(true);
        root.addView(status);
        pasteBar = new LinearLayout(c); pasteBar.setBackgroundColor(Theme.bar); pasteBar.setGravity(Gravity.CENTER_VERTICAL);
        pasteTv = Ui.tv(c, "", 14, Theme.barText); pasteTv.setPadding(Ui.dp(14), 0, 0, 0);
        pasteBar.addView(pasteTv, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        pasteBar.addView(Ui.btn(c, L.t("paste"), v -> paste()));
        pasteBar.addView(Ui.btn(c, L.t("cancel"), v -> { clip.clear(); upd(); }));
        root.addView(pasteBar);
        selScroll = new HorizontalScrollView(c); selScroll.setBackgroundColor(Theme.bar); selScroll.setHorizontalScrollBarEnabled(false);
        selBar = new LinearLayout(c); selScroll.addView(selBar);
        root.addView(selScroll);
        fbar = new FilterBar(c, new FilterBar.Listener() {
            public void change(int mode, String text) { qMode = mode; query = text; reload(); }
            public void recursive(int mode, String text) { FindDialog.show(c, dir, mode, text); }
            public void close() { closeFilter(); }
        });
        root.addView(fbar.view);
        buildToolbar();
        applyView();
        go(start);
    }

    // ------------------------------------------------------------ bottom toolbar + filter bar
    void buildToolbar() {
        if (tbar != null) root.removeView(tbar.view);
        HashMap<String, Toolbar.Tool> t = new HashMap<>();
        t.put("search", new Toolbar.Tool(Icons.SEARCH, v -> toggleSearch(), v -> FindDialog.show(c, dir, qMode, query)));
        t.put("view", new Toolbar.Tool(viewMode == 1 ? Icons.LIST : Icons.GRID, v -> { viewMode = 1 - viewMode; Prefs.put("view", viewMode); applyView(); }));
        t.put("add", new Toolbar.Tool(Icons.PLUS, v -> newMenu(v)));
        t.put("refresh", new Toolbar.Tool(Icons.REFRESH, v -> reload()));
        t.put("recent", new Toolbar.Tool(Icons.HISTORY, v -> recentMenu(v)));
        t.put("select_all", new Toolbar.Tool(Icons.SELECT, v -> selectAll()));
        t.put("sort", new Toolbar.Tool(Icons.SORT, v -> sortMenu(v)));
        t.put("hidden", new Toolbar.Tool(Icons.EYE, v -> { hidden = !hidden; Prefs.put("hidden", hidden); reload(); Ui.toast(L.t("hidden") + ": " + (hidden ? "ON" : "OFF")); }));
        t.put("rsearch", new Toolbar.Tool(Icons.TREE, v -> FindDialog.show(c, dir, qMode, query)));
        t.put("home", new Toolbar.Tool(Icons.HOME, v -> go(MainActivity.root() != null && MainActivity.root().canRead() ? MainActivity.root() : c.getFilesDir())));
        t.put("up", new Toolbar.Tool(Icons.UP, v -> { File p = dir.getParentFile(); if (p != null && p.canRead()) go(p); }));
        tbar = Toolbar.build(c, "explorer", t);
        seenRev = Toolbar.rev;
        root.addView(tbar.view);
        updBottom();
    }

    /** The toolbar is replaced by the filter bar while filtering, and by the selection bar while items are selected. */
    void updBottom() {
        if (tbar != null && fbar != null) tbar.show(sel.isEmpty() && !fbar.shown());
    }

    void toggleSearch() { if (fbar.shown()) closeFilter(); else { fbar.show(); updBottom(); } }

    void closeFilter() {
        fbar.hide();
        if (!query.isEmpty()) { query = ""; reload(); }
        updBottom();
    }

    void selectAll() {
        if (!items.isEmpty() && sel.size() == items.size()) sel.clear(); else sel.addAll(items);
        upd();
    }

    void sortMenu(View v) {
        String[] sorts = {L.t("sort_name"), L.t("sort_date"), L.t("sort_size"), L.t("sort_type")};
        PopupMenu pm = new PopupMenu(c, v);
        for (int i = 0; i < sorts.length; i++) pm.getMenu().add(1, i, i, sorts[i]).setCheckable(true);
        pm.getMenu().setGroupCheckable(1, true, true);
        pm.getMenu().getItem(sort).setChecked(true);
        pm.getMenu().add(2, 10, 10, L.t("sort_desc")).setCheckable(true).setChecked(desc);
        pm.setOnMenuItemClickListener(it -> {
            if (it.getItemId() == 10) { desc = !desc; Prefs.put("sort_desc", desc); } else { sort = it.getItemId(); Prefs.put("sort", sort); }
            reload();
            return true;
        });
        pm.show();
    }

    void recentMenu(View v) {
        ArrayList<String> names = new ArrayList<>();
        ArrayList<Runnable> acts = new ArrayList<>();
        String sr = MainActivity.root() == null ? "" : MainActivity.root().getPath();
        for (String x : Prefs.s("recent", "").split("\n")) {
            File d = new File(x);
            if (x.isEmpty() || !d.isDirectory()) continue;
            String shown = !sr.isEmpty() && x.startsWith(sr) ? x.substring(sr.length()) : x;
            names.add(shown.isEmpty() ? "/" : shown);
            acts.add(() -> go(d));
        }
        if (names.isEmpty()) { Ui.toast(L.t("no_recent")); return; }
        names.add("✕  " + L.t("clear_history"));
        acts.add(() -> Prefs.put("recent", ""));
        Ui.menu(c, v, names.toArray(new String[0]), acts.toArray(new Runnable[0]));
    }

    static String perms(File f) { return (f.canRead() ? "r" : "-") + (f.canWrite() ? "w" : "-") + (f.canExecute() ? "x" : "-"); }

    int countOf(File f) {
        Integer n = counts.get(f.getPath());
        if (n == null) { String[] l = f.list(); n = l == null ? -1 : l.length; counts.put(f.getPath(), n); }
        return n;
    }

    /** Icon with an async thumbnail for images / videos. */
    void icon(FileIcon ic, File f) {
        boolean d = f.isDirectory();
        ic.set(d, d ? "" : Fmt.ftag(f), d ? 0xFFFFB300 : Fmt.fcolor(f));
        ic.tag = f.getPath();
        if (!Thumbs.wanted(f)) return;
        int px = Ui.dp(ic.sizeDp);
        Bitmap b = Thumbs.peek(f, px);
        if (b != null) ic.setThumb(b);
        else Thumbs.load(f, px, bm -> { if (f.getPath().equals(ic.tag)) ic.setThumb(bm); });
    }

    class Row extends LinearLayout {
        final FileIcon ic; final TextView n, s, r;
        Row() {
            super(c);
            setOrientation(HORIZONTAL); setGravity(Gravity.CENTER_VERTICAL); setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(12), Ui.dp(7));
            ic = new FileIcon(c); addView(ic);
            LinearLayout col = new LinearLayout(c); col.setOrientation(VERTICAL); col.setPadding(Ui.dp(12), 0, Ui.dp(8), 0);
            n = Ui.tv(c, "", 16, Theme.text); n.setSingleLine(true); n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            s = Ui.tv(c, "", 12, Theme.sub); s.setSingleLine(true);
            col.addView(n); col.addView(s);
            addView(col, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            r = Ui.tv(c, "", 13, Theme.sub); r.setGravity(Gravity.END); r.setSingleLine(true);
            addView(r);
        }
        void bind(File f) {
            boolean d = f.isDirectory();
            icon(ic, f);
            n.setText(f.getName());
            s.setText(df.format(new Date(f.lastModified())) + "  ·  " + perms(f));
            if (d) { int k = countOf(f); r.setText(k < 0 ? "" : L.f("items", k)); } else r.setText(Fmt.size(f.length()));
            setBackgroundColor(sel.contains(f) ? Theme.sel : 0);
        }
    }

    class Cell extends LinearLayout {
        final FileIcon ic; final TextView n;
        Cell() {
            super(c);
            setOrientation(VERTICAL); setGravity(Gravity.CENTER_HORIZONTAL); setPadding(Ui.dp(4), Ui.dp(6), Ui.dp(4), Ui.dp(6));
            ic = new FileIcon(c); ic.sizeDp = 64; addView(ic);
            n = Ui.tv(c, "", 12, Theme.text); n.setGravity(Gravity.CENTER); n.setMaxLines(2); n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            addView(n, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        void bind(File f) { icon(ic, f); n.setText(f.getName()); setBackgroundColor(sel.contains(f) ? Theme.sel : 0); }
    }

    View view() { return root; }

    void onShow() { if (seenRev != Toolbar.rev) buildToolbar(); reload(); }

    void go(File d) {
        if (d == null || !d.isDirectory()) return;
        dir = d; sel.clear(); counts.clear();
        if (!query.isEmpty() || (fbar != null && fbar.shown())) { query = ""; fbar.et.setText(""); fbar.hide(); }
        title = d.getName().isEmpty() ? "/" : d.getName();
        MainActivity.addRecent(d);
        reload();
        MainActivity.I.refreshTabs();
    }

    void reload() {
        items.clear(); counts.clear();
        File[] l = dir.listFiles();
        Find.Name matcher = query.isEmpty() ? null : new Find.Name(qMode, query);
        if (l != null) for (File f : l) {
            String nm = f.getName();
            if ((hidden || !nm.startsWith(".")) && (matcher == null || matcher.ok(nm))) items.add(f);
        }
        Collections.sort(items, (x, y) -> {
            if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
            int r;
            switch (sort) {
                case 1: r = Long.compare(y.lastModified(), x.lastModified()); break;
                case 2: r = Long.compare(y.length(), x.length()); break;
                case 3: r = Fmt.fext(x).compareTo(Fmt.fext(y)); break;
                default: r = 0;
            }
            if (r == 0) r = x.getName().compareToIgnoreCase(y.getName());
            return desc ? -r : r;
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

    void applyView() {
        list.setVisibility(viewMode == 0 ? View.VISIBLE : View.GONE);
        grid.setVisibility(viewMode == 1 ? View.VISIBLE : View.GONE);
        if (tbar != null) tbar.setIcon("view", viewMode == 1 ? Icons.LIST : Icons.GRID);
    }

    void updStatus() {
        int nd = 0, nf = 0;
        for (File f : items) if (f.isDirectory()) nd++; else nf++;
        String t = L.f("folders_files", nd, nf);
        long total = dir.getTotalSpace();
        if (total > 0) t += "  ·  " + L.f("free_of", Fmt.size(dir.getUsableSpace()), Fmt.size(total));
        if (!sel.isEmpty()) t = L.f("selected_n", sel.size()) + "  ·  " + t;
        status.setText(t);
    }

    void upd() {
        ad.notifyDataSetChanged();
        ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged();
        updStatus();
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        pasteBar.setVisibility(clip.isEmpty() ? View.GONE : View.VISIBLE);
        pasteTv.setText((cut ? "✂ " : "⎘ ") + clip.size());
        selScroll.setVisibility(sel.isEmpty() ? View.GONE : View.VISIBLE);
        updBottom();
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
        if (one != null) add(L.t("properties"), () -> props(one));
        if (one != null && one.isFile()) add(L.t("open_hex"), () -> MainActivity.I.openHexFile(one));
        add("✕", () -> { sel.clear(); upd(); });
    }

    void props(File f) {
        StringBuilder sb = new StringBuilder();
        sb.append(L.t("location")).append(":\n").append(f.getPath()).append("\n\n");
        if (f.isDirectory()) { int k = countOf(f); sb.append(L.t("contents")).append(": ").append(k < 0 ? "?" : L.f("items", k)).append('\n'); }
        else sb.append(L.t("size")).append(": ").append(Fmt.size(f.length())).append(" (").append(f.length()).append(" B)\n");
        sb.append(L.t("modified")).append(": ").append(df.format(new Date(f.lastModified()))).append('\n');
        sb.append(L.t("permissions")).append(": ").append(perms(f));
        Ui.info(c, f.getName(), sb.toString());
    }

    void newMenu(View v) {
        Ui.menu(c, v, new String[]{L.t("new_folder"), L.t("new_file"), L.t("new_wad_here"), L.t("new_pk3_here")}, new Runnable[]{
                () -> Ui.prompt(c, L.t("new_folder"), "", s -> { if (!s.isEmpty()) new File(dir, s).mkdirs(); reload(); }),
                () -> Ui.prompt(c, L.t("new_file"), "new.txt", s -> { try { if (!s.isEmpty()) new File(dir, s).createNewFile(); } catch (IOException x) { Ui.toast(L.t("failed")); } reload(); }),
                () -> MainActivity.I.newArchive(Archive.WAD, dir),
                () -> MainActivity.I.newArchive(Archive.ZIP, dir)});
    }

    void add(String s, Runnable r) { selBar.addView(Ui.btn(c, s, v -> r.run())); ((TextView) selBar.getChildAt(selBar.getChildCount() - 1)).setTextColor(Theme.barText); }

    void toggle(File f) { if (!sel.remove(f)) sel.add(f); upd(); }

    void click(File f) {
        if (!sel.isEmpty()) { toggle(f); return; }
        if (f.isDirectory()) go(f); else MainActivity.I.openFile(f);
    }

    boolean back() {
        if (fbar.shown()) { closeFilter(); return true; }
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
        Ui.menu(c, v, new String[]{L.t("new_folder"), L.t("new_file"), L.t("new_wad_here"), L.t("sort") + ": " + sorts[sort], (desc ? "☑ " : "☐ ") + L.t("sort_desc"), (hidden ? "☑ " : "☐ ") + L.t("hidden"), L.t(viewMode == 1 ? "view_list" : "view_grid"), L.t("select_all"), L.t("refresh"), L.t("find_rec"), L.t("buttons")}, new Runnable[]{
                () -> Ui.prompt(c, L.t("new_folder"), "", s -> { if (!s.isEmpty()) new File(dir, s).mkdirs(); reload(); }),
                () -> Ui.prompt(c, L.t("new_file"), "new.txt", s -> { try { if (!s.isEmpty()) new File(dir, s).createNewFile(); } catch (IOException x) { Ui.toast(L.t("failed")); } reload(); }),
                () -> MainActivity.I.newArchive(Archive.WAD, dir),
                () -> { sort = (sort + 1) % 4; Prefs.put("sort", sort); reload(); },
                () -> { desc = !desc; Prefs.put("sort_desc", desc); reload(); },
                () -> { hidden = !hidden; Prefs.put("hidden", hidden); reload(); },
                () -> { viewMode = 1 - viewMode; Prefs.put("view", viewMode); applyView(); },
                () -> { sel.addAll(items); upd(); },
                this::reload,
                () -> FindDialog.show(c, dir, qMode, query),
                () -> ButtonsDialog.edit(c, "explorer", null)});
    }
}
