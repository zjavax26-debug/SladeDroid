package com.sladedroid;

import android.app.AlertDialog;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.sladedroid.core.*;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Archive tab: SLADE-style entry list with filter/search, multi-select operations, import/export, save. */
class ArchiveView extends Panel {
    final Archive a;
    final MainActivity c = MainActivity.I;
    final ArrayList<Entry> shown = new ArrayList<>();
    final ArrayList<Integer> idx = new ArrayList<>();
    final LinkedHashSet<Entry> sel = new LinkedHashSet<>();
    static final ArrayList<Entry> clip = new ArrayList<>();
    static final String[] FILTERS = {"f_all", "f_maps", "f_gfx", "f_flats", "f_snd", "f_mus", "f_txt", "f_spr"};
    String cur = ""; int filter = 0;
    final LinearLayout root, selBar; final HorizontalScrollView selScroll;
    final ListView list; final EditText search; final TextView status;
    final BaseAdapter ad;
    Toolbar.Bar tbar; int seenRev;
    final IdentityHashMap<Entry, Boolean> dups = new IdentityHashMap<>();
    final AtomicBoolean cancel = new AtomicBoolean();

    ArchiveView(Archive a) {
        this.a = a;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        LinearLayout hdr = new LinearLayout(c); hdr.setGravity(Gravity.CENTER_VERTICAL); hdr.setBackgroundColor(Theme.surface); hdr.setPadding(Ui.dp(8), 0, 0, 0);
        search = new EditText(c);
        search.setHint(L.t("search")); search.setSingleLine(true); search.setTextSize(15); search.setTextColor(Theme.text); search.setHintTextColor(Theme.sub);
        search.setBackground(null);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            public void onTextChanged(CharSequence s, int x, int y, int z) {}
            public void afterTextChanged(Editable s) { refresh(); }
        });
        hdr.addView(search, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        TextView more = Ui.ibtn(c, "⋮", v -> menu(v)); more.setTextColor(Theme.text);
        hdr.addView(more);
        root.addView(hdr);
        status = Ui.tv(c, "", 12, Theme.sub); status.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        root.addView(status);
        list = new ListView(c);
        list.setDivider(new android.graphics.drawable.ColorDrawable(Theme.line)); list.setDividerHeight(1);
        ad = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) { Row r = v == null ? new Row() : (Row) v; r.bind(shown.get(i), idx.get(i)); return r; }
        };
        list.setAdapter(ad);
        list.setOnItemClickListener((p, v, i, id) -> click(i));
        list.setOnItemLongClickListener((p, v, i, id) -> { toggle(shown.get(i)); return true; });
        root.addView(list, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        selScroll = new HorizontalScrollView(c); selScroll.setBackgroundColor(Theme.bar); selScroll.setHorizontalScrollBarEnabled(false);
        selBar = new LinearLayout(c); selScroll.addView(selBar);
        root.addView(selScroll);
        buildToolbar();
        refresh();
        new Thread(() -> {
            a.sniffAll(cancel);
            c.runOnUiThread(() -> { if (!cancel.get()) ad.notifyDataSetChanged(); });
        }).start();
    }

    class Row extends LinearLayout {
        final FileIcon ic; final TextView n, s, ix;
        Row() {
            super(c);
            setOrientation(HORIZONTAL); setGravity(Gravity.CENTER_VERTICAL); setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
            ic = new FileIcon(c); addView(ic);
            LinearLayout col = new LinearLayout(c); col.setOrientation(VERTICAL); col.setPadding(Ui.dp(12), 0, 0, 0);
            n = Ui.tv(c, "", 16, Theme.text); n.setSingleLine(true);
            s = Ui.tv(c, "", 12, Theme.sub); s.setSingleLine(true);
            col.addView(n); col.addView(s);
            addView(col, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            ix = Ui.tv(c, "", 11, Theme.sub); addView(ix);
        }
        void bind(Entry e, int i) {
            boolean dir = e.type == Types.FOLDER;
            ic.set(dir, dir ? "" : Fmt.tag(e.type), Fmt.color(e.type));
            n.setText(e.name);
            s.setText(dir ? "" : L.t("type_" + e.type) + " · " + Fmt.size(e.size()) + (dups.containsKey(e) ? "  ·  ⚠ " + L.t("dup_badge") : ""));
            ix.setText(a.kind == Archive.WAD && i >= 0 ? String.valueOf(i) : "");
            setBackgroundColor(sel.contains(e) ? Theme.sel : 0);
        }
    }

    View view() { return root; }
    String label() {
        String n = a.file != null ? a.file.getName() : L.t(a.kind == Archive.WAD ? "new_wad" : "new_pk3");
        return a.modified ? n + " •" : n;
    }
    void onShow() { if (seenRev != Toolbar.rev) buildToolbar(); refresh(); }
    boolean dirty() { return a.modified; }
    void close() { cancel.set(true); }

    void confirmClose(Runnable ok) {
        if (!a.modified) { ok.run(); return; }
        new AlertDialog.Builder(c).setMessage(L.t("unsaved_q"))
                .setPositiveButton(L.t("save"), (d, w) -> { if (a.file == null) { saveAs(); } else doSave(a.file, ok); })
                .setNegativeButton(L.t("discard"), (d, w) -> ok.run())
                .setNeutralButton(L.t("cancel"), null).show();
    }

    boolean back() {
        if (!sel.isEmpty()) { sel.clear(); refresh(); return true; }
        if (a.kind == Archive.ZIP && !cur.isEmpty()) { cur = parent(cur); refresh(); return true; }
        return false;
    }
    static String parent(String d) { int i = d.lastIndexOf('/', d.length() - 2); return i < 0 ? "" : d.substring(0, i + 1); }

    // ------------------------------------------------------------ list
    boolean match(Entry e, String ns) {
        switch (filter) {
            case 1: return e.type == Types.MAPHEAD;
            case 2: return e.type == Types.GFX || e.type == Types.IMAGE || e.type == Types.PALETTE;
            case 3: return e.type == Types.FLAT;
            case 4: return e.type == Types.SOUND || e.type == Types.WAV;
            case 5: return e.type == Types.MUS || e.type == Types.MIDI || e.type == Types.AUDIO;
            case 6: return e.type == Types.TEXT;
            case 7: return ns.equals("sprites");
            default: return true;
        }
    }

    void refresh() {
        shown.clear(); idx.clear();
        dups.clear();
        for (Archive.DupGroup g : a.duplicateGroups()) for (Entry d : g.entries) dups.put(d, Boolean.TRUE);
        String q = search.getText().toString().trim().toUpperCase(Locale.ROOT);
        boolean wad = a.kind == Archive.WAD;
        HashSet<Integer> ms = new HashSet<>();
        if (wad) for (int m : a.maps()) ms.add(m);
        String[] ns = wad ? a.namespaces() : null;
        boolean tree = !wad && q.isEmpty() && filter == 0;
        TreeSet<String> dirs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < a.entries.size(); i++) {
            Entry e = a.entries.get(i);
            String n = wad ? ns[i] : e.dir;
            if (e.type < 0) e.type = Types.quick(e.name, n, !wad);
            if (ms.contains(i)) e.type = Types.MAPHEAD;
            if (tree) {
                if (!e.dir.startsWith(cur)) continue;
                String rest = e.dir.substring(cur.length());
                if (!rest.isEmpty()) { dirs.add(rest.substring(0, rest.indexOf('/'))); continue; }
            } else {
                if (!match(e, wad ? n : "")) continue;
                if (!q.isEmpty() && !e.path().toUpperCase(Locale.ROOT).contains(q)) continue;
            }
            shown.add(e); idx.add(i);
        }
        if (tree) {
            int k = 0;
            if (!cur.isEmpty()) { Entry up = new Entry(".."); up.type = Types.FOLDER; shown.add(k, up); idx.add(k++, -1); }
            for (String d : dirs) { Entry de = new Entry(d); de.type = Types.FOLDER; shown.add(k, de); idx.add(k++, -1); }
        }
        ad.notifyDataSetChanged();
        status.setText((a.kind == Archive.WAD ? (a.iwad ? "IWAD" : "PWAD") : "PK3/ZIP") + " · " + a.entries.size() + " " + L.t("entries")
                + (tree && !cur.isEmpty() ? " · /" + cur : "") + (filter != 0 ? " · " + L.t(FILTERS[filter]) : ""));
        updTools();
        buildSelBar();
        c.refreshTabs();
    }

    // ------------------------------------------------------------ bottom toolbar
    void buildToolbar() {
        if (tbar != null) root.removeView(tbar.view);
        HashMap<String, Toolbar.Tool> t = new HashMap<>();
        t.put("filter", new Toolbar.Tool(Icons.FILTER, v -> chooseFilter(), v -> { filter = 0; refresh(); }));
        t.put("add", new Toolbar.Tool(Icons.PLUS, v -> newEntry()));
        t.put("import", new Toolbar.Tool(Icons.IMPORT, v -> importFiles()));
        t.put("save", new Toolbar.Tool(Icons.SAVE, v -> save()));
        t.put("undo", new Toolbar.Tool(Icons.UNDO, v -> undo()));
        t.put("redo", new Toolbar.Tool(Icons.REDO, v -> redo()));
        t.put("select_all", new Toolbar.Tool(Icons.SELECT, v -> selectAll()));
        t.put("info", new Toolbar.Tool(Icons.INFO, v -> archiveInfo()));
        tbar = Toolbar.build(c, "archive", t);
        seenRev = Toolbar.rev;
        root.addView(tbar.view);
        tbar.show(sel.isEmpty());
        updTools();
    }

    /** Dim undo / redo when there is nothing to do; tint the filter button while a filter is active. */
    void updTools() {
        if (tbar == null) return;
        IconView u = tbar.icons.get("undo"), r = tbar.icons.get("redo"), f = tbar.icons.get("filter");
        if (u != null) u.setEnabled(a.canUndo());
        if (r != null) r.setEnabled(a.canRedo());
        if (f != null) f.setColor(filter != 0 ? Theme.accent : Theme.barText);
    }

    void selectAll() {
        int n = 0;
        for (Entry e : shown) if (e.type != Types.FOLDER && sel.contains(e)) n++;
        if (n > 0 && n == countFiles()) sel.clear(); else for (Entry e : shown) if (e.type != Types.FOLDER) sel.add(e);
        ad.notifyDataSetChanged(); buildSelBar();
    }

    int countFiles() { int n = 0; for (Entry e : shown) if (e.type != Types.FOLDER) n++; return n; }

    void chooseFilter() {
        String[] n = new String[FILTERS.length];
        for (int i = 0; i < n.length; i++) n[i] = L.t(FILTERS[i]);
        Ui.choose(c, L.t("filter"), n, i -> { filter = i; refresh(); });
    }

    void click(int i) {
        Entry e = shown.get(i);
        if (e.type == Types.FOLDER) { cur = e.name.equals("..") ? parent(cur) : cur + e.name + "/"; sel.clear(); refresh(); return; }
        if (!sel.isEmpty()) { toggle(e); return; }
        if (e.type == Types.MAPHEAD) c.openMap(a, a.entries.indexOf(e)); else c.openEntry(a, e);
    }

    void toggle(Entry e) {
        if (e.type == Types.FOLDER) return;
        if (!sel.remove(e)) sel.add(e);
        ad.notifyDataSetChanged(); buildSelBar();
    }

    ArrayList<Entry> selected() {
        ArrayList<Entry> r = new ArrayList<>();
        for (Entry e : a.entries) if (sel.contains(e)) r.add(e);
        return r;
    }

    void buildSelBar() {
        selBar.removeAllViews();
        selScroll.setVisibility(sel.isEmpty() ? View.GONE : View.VISIBLE);
        if (tbar != null) tbar.show(sel.isEmpty());
        if (sel.isEmpty()) return;
        TextView n = Ui.tv(c, sel.size() + "", 15, Theme.barText); n.setPadding(Ui.dp(14), 0, Ui.dp(6), 0); n.setGravity(Gravity.CENTER_VERTICAL);
        selBar.addView(n, new LinearLayout.LayoutParams(-2, Ui.dp(46)));
        add(L.t("export"), () -> export(selected()));
        if (sel.size() == 1) add(L.t("rename"), this::rename);
        add(L.t("delete"), this::delete);
        add(L.t("copy"), () -> copy(false)); add(L.t("cut"), () -> copy(true));
        if (a.kind == Archive.WAD) { add("▲", () -> move(true)); add("▼", () -> move(false)); }
        add(L.t("duplicate"), this::duplicate);
        if (sel.size() == 1 && SpritePanel.isSpriteName(sel.iterator().next().name) && ArchiveInfo.isImage(sel.iterator().next().type)) add(L.t("sprite_rot"), () -> c.addTab(new SpritePanel(a, sel.iterator().next())));
        if (sel.size() == 1) { add(L.t("properties"), this::props); add(L.t("plugins"), () -> Plugins.runCustom(a, sel.iterator().next())); add(L.t("view_hex"), () -> c.openHex(a, sel.iterator().next())); }
        add(L.t("select_all"), () -> { for (Entry e : shown) if (e.type != Types.FOLDER) sel.add(e); ad.notifyDataSetChanged(); buildSelBar(); });
        add("✕", () -> { sel.clear(); ad.notifyDataSetChanged(); buildSelBar(); });
    }
    void add(String s, Runnable r) { TextView t = Ui.btn(c, s, v -> r.run()); t.setTextColor(Theme.barText); selBar.addView(t); }

    // ------------------------------------------------------------ operations
    int insertPos() {
        int last = -1;
        for (Entry e : sel) last = Math.max(last, a.entries.indexOf(e));
        return last >= 0 ? last + 1 : a.entries.size();
    }
    String wadName(String s) { s = s.toUpperCase(Locale.ROOT); return s.length() > 8 ? s.substring(0, 8) : s; }
    void touch() { a.modified = true; refresh(); }

    void newEntry() {
        Ui.prompt(c, L.t("new_entry"), a.kind == Archive.WAD ? "NEWLUMP" : "new.txt", s -> {
            if (s.trim().isEmpty()) return;
            a.pushUndo();
            Entry e;
            if (a.kind == Archive.WAD) e = new Entry(wadName(s.trim()), new byte[0]);
            else { int k = s.lastIndexOf('/'); e = new Entry(s.substring(k + 1), new byte[0]); e.dir = cur + (k >= 0 ? s.substring(0, k + 1) : ""); }
            a.entries.add(Math.min(insertPos(), a.entries.size()), e);
            touch();
        });
    }

    void importFiles() {
        c.pick(true, uris -> {
            a.pushUndo();
            int at = insertPos(), n = 0;
            for (Uri u : uris) {
                try {
                    String nm = MainActivity.nameOf(u);
                    Entry e = new Entry(a.kind == Archive.ZIP ? nm : wadName(nm.contains(".") ? nm.substring(0, nm.lastIndexOf('.')) : nm), MainActivity.readUri(u));
                    if (a.kind == Archive.ZIP) e.dir = cur;
                    a.entries.add(Math.min(at++, a.entries.size()), e); n++;
                } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
            }
            touch();
            Ui.toast(L.f("imported", n));
        });
    }

    void export(List<Entry> l) {
        String sub = a.file != null ? a.file.getName().replaceAll("\\.[^.]*$", "") : "new";
        int n = 0;
        for (Entry e : l) { MainActivity.writeExportQuiet(sub, Fmt.fileName(e, a), e.data()); n++; }
        Ui.toast(L.f("exported", n, MainActivity.exportDir(sub).getPath()));
    }

    void rename() {
        Entry e = sel.iterator().next();
        Ui.prompt(c, L.t("rename"), e.name, s -> {
            if (s.trim().isEmpty()) return;
            a.pushUndo();
            e.name = a.kind == Archive.WAD ? wadName(s.trim()) : s.trim();
            e.type = -1; e.sniffed = false; sel.clear(); touch();
        });
    }

    void delete() {
        Ui.confirm(c, L.f("delete_n", sel.size()), () -> { a.pushUndo(); a.entries.removeAll(sel); sel.clear(); touch(); });
    }

    void copy(boolean cut) {
        clip.clear();
        for (Entry e : selected()) { Entry k = e.copy(); k.data = e.data(); k.src = null; k.zipName = null; clip.add(k); }
        if (cut) { a.pushUndo(); a.entries.removeAll(sel); a.modified = true; }
        sel.clear(); refresh();
        Ui.toast(L.f("copied", clip.size()));
    }

    void paste() {
        if (clip.isEmpty()) { Ui.toast(L.t("clip_empty")); return; }
        a.pushUndo();
        int at = insertPos();
        for (Entry e : clip) { Entry k = e.copy(); if (a.kind == Archive.ZIP) k.dir = cur; k.type = -1; a.entries.add(Math.min(at++, a.entries.size()), k); }
        touch();
    }

    void duplicate() {
        a.pushUndo();
        ArrayList<Entry> l = selected();
        for (int i = l.size() - 1; i >= 0; i--) { Entry e = l.get(i); a.entries.add(a.entries.indexOf(e) + 1, e.copy()); }
        sel.clear(); touch();
    }

    void move(boolean up) {
        if (filter != 0 || search.getText().length() > 0) { Ui.toast(L.t("move_hint")); return; }
        a.pushUndo();
        ArrayList<Integer> ix = new ArrayList<>();
        for (Entry e : sel) ix.add(a.entries.indexOf(e));
        Collections.sort(ix);
        if (!up) Collections.reverse(ix);
        for (int i : ix) {
            int j = up ? i - 1 : i + 1;
            if (j < 0 || j >= a.entries.size() || sel.contains(a.entries.get(j))) continue;
            Collections.swap(a.entries, i, j);
        }
        touch();
    }

    void props() {
        Entry e = sel.iterator().next();
        int i = a.entries.indexOf(e);
        String ns = a.kind == Archive.WAD ? a.namespaces()[i] : e.dir;
        Ui.info(c, e.name, L.t("type") + ": " + L.t("type_" + e.type) + "\n" + L.t("size") + ": " + Fmt.size(e.size()) + " (" + e.size() + " B)\n"
                + "Index: " + i + (ns.isEmpty() ? "" : "\nNamespace: " + ns) + (e.data == null && a.kind == Archive.WAD ? "\nOffset: " + e.off : ""));
    }

    // ------------------------------------------------------------ save
    void save() { if (a.file == null) saveAs(); else doSave(a.file, null); }

    void saveAs() {
        File def = a.file != null ? a.file : new File(MainActivity.root(), "SladeDroid/" + L.t(a.kind == Archive.WAD ? "new_wad" : "new_pk3").replace(' ', '_') + (a.kind == Archive.WAD ? ".wad" : ".pk3"));
        Ui.prompt(c, L.t("save_as"), def.getPath(), s -> {
            File f = new File(s.trim());
            if (!f.isAbsolute()) f = new File(def.getParentFile(), s.trim());
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            doSave(f, null);
        });
    }

    /** Every save path goes through the duplicate policy: keep all copies, or keep one per path / lump name. */
    void doSave(File f, Runnable then) {
        List<Archive.DupGroup> g = a.duplicateGroups();
        if (g.isEmpty()) { write(f, then); return; }
        int pref = Prefs.i("dup_choice", 0);   // 0 ask, 1 keep, 2 remove
        if (pref == 1) { write(f, then); return; }
        if (pref == 2) { removeDups(false); write(f, then); return; }
        CheckBox cb = new CheckBox(c);
        cb.setText(L.t("remember_choice")); cb.setTextColor(Theme.text); cb.setChecked(false);
        new AlertDialog.Builder(c).setTitle(L.t("dup_title")).setMessage(L.f("dup_msg", g.size())).setView(Ui.pad(cb))
                .setPositiveButton(L.t("keep"), (d, w) -> { if (cb.isChecked()) Prefs.put("dup_choice", 1); write(f, then); })
                .setNegativeButton(L.t("remove"), (d, w) -> { if (cb.isChecked()) Prefs.put("dup_choice", 2); removeDups(false); write(f, then); })
                .setNeutralButton(L.t("cancel"), null).show();
    }

    void removeDups(boolean keepLast) {
        a.pushUndo();
        int n = a.removeDuplicates(keepLast, null);
        sel.clear();
        if (n > 0) Ui.toast(L.f("dup_removed", n));
        refresh();
    }

    void write(File f, Runnable then) {
        boolean bk = Prefs.b("backup_bk", true);
        c.busy(L.t("saving"), () -> a.save(f, bk), err -> {
            if (err != null) Ui.toast(L.t("save_fail") + ": " + err.getMessage());
            else { Ui.toast(a.lastBackup != null ? L.t("saved") + " · " + L.f("backup_saved", a.lastBackup.getName()) : L.t("saved")); if (then != null) then.run(); }
            refresh();
        });
    }

    void undo() { if (a.undo()) { sel.clear(); refresh(); } else Ui.toast(L.t("nothing_undo")); }
    void redo() { if (a.redo()) { sel.clear(); refresh(); } else Ui.toast(L.t("nothing_redo")); }

    void dupMenu() {
        List<Archive.DupGroup> g = a.duplicateGroups();
        if (g.isEmpty()) { Ui.toast(L.t("dup_none")); return; }
        Ui.choose(c, L.t("dup_title") + " (" + g.size() + ")", new String[]{L.t("show"), L.t("dup_remove_first"), L.t("dup_remove_last")}, i -> {
            if (i == 0) ArchiveInfo.list(c, L.t("lumps_dup"), a, g);
            else removeDups(i == 2);
        });
    }

    void archiveInfo() { ArchiveInfo.show(c, label(), a, null); }

    void mapList() {
        int[] m = a.maps();
        if (m.length == 0) { Ui.toast(L.t("no_maps")); return; }
        String[] n = new String[m.length];
        for (int i = 0; i < n.length; i++) n[i] = a.entries.get(m[i]).name;
        Ui.choose(c, L.t("m_maps"), n, i -> c.openMap(a, m[i]));
    }

    void openNamed(String n) {
        Entry e = a.find(n);
        if (e == null) { Ui.toast(L.t("not_found")); return; }
        c.openEntry(a, e);
    }

    void menu(View v) {
        ArrayList<String> n = new ArrayList<>(); ArrayList<Runnable> r = new ArrayList<>();
        n.add(L.t("save")); r.add(this::save);
        n.add(L.t("save_as")); r.add(this::saveAs);
        n.add(L.t("undo")); r.add(this::undo);
        n.add(L.t("redo")); r.add(this::redo);
        n.add(L.t("import")); r.add(this::importFiles);
        n.add(L.t("new_entry")); r.add(this::newEntry);
        n.add(L.t("paste") + " (" + clip.size() + ")"); r.add(this::paste);
        if (a.kind == Archive.WAD) { n.add(L.t("m_maps")); r.add(this::mapList); n.add(L.t("textures")); r.add(() -> openNamed("TEXTURE1")); n.add(L.t("palette")); r.add(() -> openNamed("PLAYPAL")); }
        if (a.kind == Archive.WAD) { n.add(L.t("toggle_iwad")); r.add(() -> { a.pushUndo(); a.iwad = !a.iwad; touch(); }); }
        n.add(L.t("test_wad")); r.add(() -> Plugins.testWad(a));
        n.add(L.t("dup_menu")); r.add(this::dupMenu);
        n.add(L.t("info")); r.add(this::archiveInfo);
        n.add(L.t("close")); r.add(() -> c.closeTab(this));
        Ui.menu(c, v, n.toArray(new String[0]), r.toArray(new Runnable[0]));
    }
}
