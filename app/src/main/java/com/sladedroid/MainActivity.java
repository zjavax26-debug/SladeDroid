package com.sladedroid;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.sladedroid.core.*;
import java.io.*;
import java.util.*;

/** Shell: top bar, scrollable tab strip, content area and a side drawer. All UI built in code (no XML layouts). */
public class MainActivity extends Activity {
    static MainActivity I;
    interface Job { void run() throws Exception; }
    interface ResultCb { void on(int res, Intent data); }

    final ArrayList<Panel> tabs = new ArrayList<>();
    int cur = -1, reqSeq = 100;
    final HashMap<Integer, ResultCb> results = new HashMap<>();
    FrameLayout root, content; LinearLayout tabStrip, drawer; View topBar; View scrim; HorizontalScrollView tabScroll; TextView titleTv;
    boolean drawerOpen;

    @Override protected void onCreate(Bundle b) {
        Prefs.init(this); Ui.init(this);
        String lg = Prefs.s("lang", "auto");
        L.set(lg.equals("auto") ? (Locale.getDefault().getLanguage().equals("es") ? "es" : "en") : lg);
        Theme.apply(Prefs.i("theme", 0));
        setTheme(Theme.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(b);
        I = this;
        bars();
        build();
        ensureStorage();
        Plugins.installSamples(this);
        restoreTabs();
        if (!handleIntent(getIntent()) && tabs.isEmpty()) addTab(new ExplorerView(startDir()));
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handleIntent(i); }
    @Override protected void onResume() { super.onResume(); if (cur >= 0 && cur < tabs.size()) tabs.get(cur).onShow(); }

    void bars() {
        getWindow().setStatusBarColor(Theme.bar);
        getWindow().setNavigationBarColor(Theme.surface);
        if (Build.VERSION.SDK_INT >= 23) {
            View d = getWindow().getDecorView();
            int f = d.getSystemUiVisibility();
            d.setSystemUiVisibility(Theme.dark ? f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    // ------------------------------------------------------------ layout
    void build() {
        root = new FrameLayout(this); root.setBackgroundColor(Theme.bg);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setBackgroundColor(Theme.bar); topBar = top;
        top.addView(Ui.ibtn(this, "☰", v -> toggleDrawer()));
        titleTv = Ui.tv(this, "SladeDroid", 18, Theme.barText);
        titleTv.setTypeface(null, Typeface.BOLD); titleTv.setSingleLine(true); titleTv.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(titleTv, new LinearLayout.LayoutParams(0, Ui.WC, 1));
        top.addView(Ui.ibtn(this, "+", v -> Ui.menu(this, v, new String[]{L.t("new_tab"), L.t("new_wad"), L.t("new_pk3")},
                new Runnable[]{() -> addTab(new ExplorerView(startDir())), () -> newArchive(Archive.WAD, null), () -> newArchive(Archive.ZIP, null)})));
        top.addView(Ui.ibtn(this, "⋮", v -> Ui.menu(this, v, new String[]{L.t("settings"), L.t("plugins"), L.t("about")},
                new Runnable[]{this::settings, Plugins::manager, this::about})));
        col.addView(top, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(52)));
        tabScroll = new HorizontalScrollView(this); tabScroll.setHorizontalScrollBarEnabled(false); tabScroll.setBackgroundColor(Theme.surface);
        tabStrip = new LinearLayout(this); tabScroll.addView(tabStrip);
        col.addView(tabScroll, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(42)));
        content = new FrameLayout(this);
        col.addView(content, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        root.addView(col, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        scrim = new View(this); scrim.setBackgroundColor(0x88000000); scrim.setVisibility(View.GONE); scrim.setOnClickListener(v -> closeDrawer());
        root.addView(scrim, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        drawer = buildDrawer();
        root.addView(drawer, new FrameLayout.LayoutParams(Ui.dp(290), Ui.MP));
        drawer.setTranslationX(-Ui.dp(300));
        setContentView(root);
    }

    LinearLayout buildDrawer() {
        LinearLayout d = new LinearLayout(this); d.setOrientation(LinearLayout.VERTICAL); d.setBackgroundColor(Theme.surface); d.setClickable(true);
        TextView h = Ui.tv(this, "SladeDroid", 22, Theme.barText);
        h.setTypeface(null, Typeface.BOLD); h.setBackgroundColor(Theme.bar); h.setPadding(Ui.dp(20), Ui.dp(40), Ui.dp(20), Ui.dp(4));
        d.addView(h);
        TextView s = Ui.tv(this, L.t("tagline"), 12, Theme.barText); s.setBackgroundColor(Theme.bar); s.setPadding(Ui.dp(20), 0, Ui.dp(20), Ui.dp(16));
        d.addView(s);
        LinearLayout it = new LinearLayout(this); it.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this); sv.addView(it);
        d.addView(sv, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        ArrayList<File> roots = new ArrayList<>();
        File in = Environment.getExternalStorageDirectory();
        roots.add(in);
        storageItem(it, "▣  " + L.t("internal"), in, () -> openDir(in));
        File[] ext = getExternalFilesDirs(null);
        if (ext != null) for (File f : ext) {
            if (f == null) continue;
            String p = f.getAbsolutePath(); int k = p.indexOf("/Android");
            if (k > 0 && !roots.contains(new File(p.substring(0, k)))) { File r = new File(p.substring(0, k)); roots.add(r); storageItem(it, "▣  " + L.t("sdcard") + " (" + r.getName() + ")", r, () -> openDir(r)); }
        }
        recentBox = new LinearLayout(this); recentBox.setOrientation(LinearLayout.VERTICAL); it.addView(recentBox);
        item(it, "⇩  " + L.t("downloads"), () -> openDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)));
        item(it, "▤  SladeDroid", () -> { File f = new File(in, "SladeDroid"); f.mkdirs(); openDir(f); });
        item(it, "▢  " + L.t("app_data"), () -> openDir(getFilesDir()));
        View line = new View(this); line.setBackgroundColor(Theme.line); it.addView(line, new LinearLayout.LayoutParams(Ui.MP, 1));
        item(it, "＋  " + L.t("new_wad"), () -> newArchive(Archive.WAD, null));
        item(it, "＋  " + L.t("new_pk3"), () -> newArchive(Archive.ZIP, null));
        item(it, "⚙  " + L.t("plugins"), Plugins::manager);
        item(it, "☼  " + L.t("settings"), this::settings);
        item(it, "ⓘ  " + L.t("about"), this::about);
        return d;
    }

    final ArrayList<Runnable> storageUpd = new ArrayList<>();
    LinearLayout recentBox;

    /** Most recently visited folders (newest first, max 6), kept in preferences. */
    static void addRecent(File d) {
        if (d == null) return;
        String p = d.getAbsolutePath();
        ArrayList<String> l = new ArrayList<>();
        l.add(p);
        for (String x : Prefs.s("recent", "").split("\n")) if (!x.isEmpty() && !x.equals(p) && l.size() < 6) l.add(x);
        StringBuilder sb = new StringBuilder();
        for (String x : l) sb.append(x).append('\n');
        Prefs.put("recent", sb.toString());
    }

    void fillRecent() {
        recentBox.removeAllViews();
        boolean first = true;
        for (String x : Prefs.s("recent", "").split("\n")) {
            File d = new File(x);
            if (x.isEmpty() || !d.isDirectory()) continue;
            if (first) { TextView h = Ui.tv(this, L.t("recent").toUpperCase(), 11, Theme.sub); h.setPadding(Ui.dp(20), Ui.dp(10), 0, Ui.dp(2)); recentBox.addView(h); first = false; }
            item(recentBox, "◷  " + (d.getName().isEmpty() ? "/" : d.getName()), () -> openDir(d));
        }
    }

    /** Drawer entry with a usage bar and "X free of Y" (like MiXplorer's storage list). */
    void storageItem(LinearLayout l, String t, File root, Runnable open) {
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(16), Ui.dp(10)); b.setBackground(Ui.ripple(0));
        TextView n = Ui.tv(this, t, 15, Theme.text);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(1000);
        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.accent));
        TextView f = Ui.tv(this, "", 12, Theme.sub);
        b.addView(n); b.addView(pb, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(10))); b.addView(f);
        Runnable upd = () -> {
            long tot = root.getTotalSpace(), free = root.getUsableSpace();
            if (tot <= 0) { pb.setVisibility(View.GONE); f.setVisibility(View.GONE); return; }
            pb.setVisibility(View.VISIBLE); f.setVisibility(View.VISIBLE);
            pb.setProgress((int) ((tot - free) * 1000L / tot));
            f.setText(L.f("free_of", Fmt.size(free), Fmt.size(tot)));
        };
        upd.run(); storageUpd.add(upd);
        b.setOnClickListener(x -> { closeDrawer(); open.run(); });
        l.addView(b, new LinearLayout.LayoutParams(Ui.MP, Ui.WC));
    }

    void item(LinearLayout l, String t, Runnable r) {
        TextView v = Ui.tv(this, t, 15, Theme.text);
        v.setPadding(Ui.dp(20), 0, Ui.dp(12), 0); v.setGravity(Gravity.CENTER_VERTICAL); v.setBackground(Ui.ripple(0));
        v.setOnClickListener(x -> { closeDrawer(); r.run(); });
        l.addView(v, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(50)));
    }

    /** Immersive mode for full-screen editors: hides the top bar, tab strip and system bars. */
    void setFull(boolean f) {
        topBar.setVisibility(f ? View.GONE : View.VISIBLE);
        tabScroll.setVisibility(f ? View.GONE : View.VISIBLE);
        View d = getWindow().getDecorView();
        if (f) d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        else { d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE); bars(); }
    }

    void toggleDrawer() { if (drawerOpen) closeDrawer(); else { for (Runnable u : storageUpd) u.run(); fillRecent(); drawerOpen = true; scrim.setVisibility(View.VISIBLE); drawer.animate().translationX(0).setDuration(180).start(); } }
    void closeDrawer() { drawerOpen = false; scrim.setVisibility(View.GONE); drawer.animate().translationX(-Ui.dp(300)).setDuration(180).start(); }

    void openDir(File d) {
        if (cur >= 0 && tabs.get(cur) instanceof ExplorerView) ((ExplorerView) tabs.get(cur)).go(d);
        else addTab(new ExplorerView(d));
    }

    File startDir() {
        File d = Environment.getExternalStorageDirectory();
        return d != null && d.canRead() ? d : getFilesDir();
    }

    // ------------------------------------------------------------ tabs
    void addTab(Panel p) { tabs.add(p); select(tabs.size() - 1); }

    void select(int i) {
        if (i < 0 || i >= tabs.size()) return;
        if (cur >= 0 && cur < tabs.size() && cur != i) tabs.get(cur).onHide();
        cur = i;
        content.removeAllViews();
        Panel p = tabs.get(i);
        View v = p.view();
        if (v.getParent() instanceof ViewGroup) ((android.view.ViewGroup) v.getParent()).removeView(v);
        content.addView(v, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        p.onShow();
        refreshTabs();
    }

    void refreshTabs() {
        tabStrip.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int k = i;
            Panel p = tabs.get(i);
            boolean act = i == cur;
            LinearLayout chip = new LinearLayout(this); chip.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(Ui.dp(12), 0, Ui.dp(2), 0);
            TextView t = Ui.tv(this, p.label(), 13, act ? Theme.accent : Theme.sub);
            t.setSingleLine(true); t.setMaxWidth(Ui.dp(150)); t.setEllipsize(TextUtils.TruncateAt.END);
            if (act) t.setTypeface(null, Typeface.BOLD);
            row.addView(t);
            TextView x = Ui.tv(this, "✕", 12, Theme.sub); x.setGravity(Gravity.CENTER); x.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
            x.setOnClickListener(v -> closeTab(p));
            row.addView(x, new LinearLayout.LayoutParams(Ui.WC, Ui.MP));
            chip.addView(row, new LinearLayout.LayoutParams(Ui.WC, Ui.dp(38)));
            View ind = new View(this); ind.setBackgroundColor(act ? Theme.accent : 0);
            chip.addView(ind, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(3)));
            chip.setOnClickListener(v -> select(k));
            tabStrip.addView(chip);
        }
        if (cur >= 0 && cur < tabs.size()) titleTv.setText(tabs.get(cur).label());
    }

    void closeTab(Panel p) {
        p.confirmClose(() -> {
            int i = tabs.indexOf(p);
            if (i < 0) return;
            p.onHide(); p.close(); tabs.remove(i); content.removeAllViews();
            if (tabs.isEmpty()) addTab(new ExplorerView(startDir())); else select(Math.min(i, tabs.size() - 1));
        });
    }

    @Override public void onBackPressed() {
        if (drawerOpen) { closeDrawer(); return; }
        if (cur >= 0 && tabs.get(cur).back()) return;
        if (tabs.size() > 1) { closeTab(tabs.get(cur)); return; }
        exitApp();
    }

    /** Leaving with unsaved work: one question for all tabs (Save all / Don't save / Cancel). */
    void exitApp() {
        ArrayList<Panel> dirty = new ArrayList<>();
        for (Panel p : tabs) if (p.dirty()) dirty.add(p);
        if (dirty.isEmpty()) { finish(); return; }
        String msg = dirty.size() == 1 ? L.f("unsaved_name", Panel.plain(dirty.get(0).label())) : L.f("unsaved_n", dirty.size());
        Ui.unsaved(this, msg, () -> saveAll(dirty, 0, this::finish), this::finish);
    }

    /** Saves the dirty tabs one after another (saving is asynchronous); stops if one fails or is cancelled. */
    void saveAll(ArrayList<Panel> l, int i, Runnable done) {
        while (i < l.size() && !l.get(i).dirty()) i++;
        if (i >= l.size()) { done.run(); return; }
        final int next = i + 1;
        l.get(i).saveThen(() -> saveAll(l, next, done));
    }

    // ------------------------------------------------------------ opening things
    void openFile(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        if (Archive.looksLikeArchive(n) || isWad(f)) { openArchive(f); return; }
        if (VideoPanel.isVideo(n)) { addTab(new VideoPanel(f)); return; }
        if (f.length() > 48L * 1024 * 1024) { Ui.toast(L.t("too_big")); return; }
        Entry e = Entry.ofFile(f);
        e.type = Types.quick(f.getName(), "", true);
        openEntry(null, e);
    }

    /** Recognises a WAD by its header, so ".lmp", ".bak" or extension-less copies still open as archives. */
    static boolean isWad(File f) {
        if (f.length() < 12) return false;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] h = new byte[4];
            return in.read(h) == 4 && (h[0] == 'I' || h[0] == 'P') && h[1] == 'W' && h[2] == 'A' && h[3] == 'D';
        } catch (IOException x) { return false; }
    }

    void openHexFile(File f) { if (f.length() > 48L * 1024 * 1024) { Ui.toast(L.t("too_big")); return; } openHex(null, Entry.ofFile(f)); }

    void openArchive(File f) { openArchive(f, null); }

    /** Opens an archive (or reuses its tab) and then runs `then` with the archive tab, e.g. to jump to a search hit. */
    void openArchive(File f, Ui.Cb<ArchiveView> then) {
        for (int i = 0; i < tabs.size(); i++) {
            Panel p = tabs.get(i);
            if (p instanceof ArchiveView && f.equals(((ArchiveView) p).a.file)) { select(i); if (then != null) then.run((ArchiveView) p); return; }
        }
        final Archive[] r = new Archive[1];
        busy(L.t("opening"), () -> r[0] = Archive.open(f), err -> {
            if (err != null) { Ui.info(this, L.t("open_fail"), Ui.err(err)); return; }
            ArchiveView av = new ArchiveView(r[0]);
            addTab(av);
            if (r[0].recovered > 0) Ui.toast(L.f("recovered_msg", r[0].recovered));
            if (then != null) then.run(av);
        });
    }

    void openSearch(File base, Find.Query q) { addTab(new SearchPanel(base, q)); }

    /** The user saved a new button layout: the visible tab rebuilds its bar now, the others when they are shown. */
    void toolbarsChanged() { if (cur >= 0 && cur < tabs.size()) tabs.get(cur).onShow(); }

    void newArchive(int kind, File dir) {
        Archive a = new Archive(kind);
        addTab(new ArchiveView(a));      // empty: nothing to lose yet, it becomes modified with the first edit
    }

    void openMap(Archive a, int head) {
        for (int i = 0; i < tabs.size(); i++) if (tabs.get(i) instanceof MapPanel && ((MapPanel) tabs.get(i)).a == a && ((MapPanel) tabs.get(i)).head == head) { select(i); return; }
        MapData m = MapData.load(a, head);
        if (m == null) { Ui.toast(L.t("bad_map")); return; }
        addTab(new MapPanel(a, head, m));
    }

    Panel existing(Entry e, Class<?> k) {
        for (Panel p : tabs) if (k.isInstance(p) && ((EntryPanel) p).e == e) return p;
        return null;
    }

    void showOrAdd(Panel ex, Panel nu) { if (ex != null) select(tabs.indexOf(ex)); else addTab(nu); }

    void openHex(Archive a, Entry e) {
        Panel ex = existing(e, HexPanel.class);
        if (ex != null) select(tabs.indexOf(ex)); else addTab(new HexPanel(a, e));
    }

    void openEntry(Archive a, Entry e) {
        byte[] d = e.data();
        int t = Types.sniff(d, d.length, e.type < 0 ? Types.UNKNOWN : e.type);
        Panel p;
        switch (t) {
            case Types.TEXT: if ((p = existing(e, TextPanel.class)) == null) p = new TextPanel(a, e); break;
            case Types.GFX: case Types.FLAT: case Types.IMAGE: if ((p = existing(e, GfxPanel.class)) == null) p = new GfxPanel(a, e, t); break;
            case Types.PALETTE: if ((p = existing(e, PalettePanel.class)) == null) p = new PalettePanel(a, e); break;
            case Types.SOUND: case Types.WAV: case Types.AUDIO: case Types.MUS: case Types.MIDI:
                if ((p = existing(e, SoundPanel.class)) == null) p = new SoundPanel(a, e, t); break;
            case Types.TEXTURES: case Types.PNAMES: if ((p = existing(e, TexturePanel.class)) == null) p = new TexturePanel(a, e, t); break;
            case Types.ARCHIVE: openEmbedded(a, e); return;
            case Types.VIDEO: openEmbeddedVideo(e); return;
            case Types.ENDOOM: if ((p = existing(e, EndoomPanel.class)) == null) p = new EndoomPanel(a, e); break;
            default: if ((p = existing(e, HexPanel.class)) == null) p = new HexPanel(a, e);
        }
        showOrAdd(tabs.contains(p) ? p : null, p);
    }

    /** Replace a viewer by a fresh one for the same entry (after the entry changed type). */
    void reopen(Panel old, Archive a, Entry e) {
        int i = tabs.indexOf(old);
        if (i >= 0) { old.close(); tabs.remove(i); content.removeAllViews(); }
        e.type = -1;
        openEntry(a, e);
    }

    /**
     * WAD / PK3 stored inside another archive (maps/MAP01.wad...). It is opened from a private copy and linked to its entry:
     * saving the inner archive writes it back into the entry of the container, which then needs its own Save.
     */
    void openEmbedded(Archive host, Entry e) {
        try {
            String key = Integer.toHexString(((host != null && host.file != null ? host.file.getPath() : "") + "!" + e.path()).hashCode());
            File d = new File(getCacheDir(), "emb/" + key); d.mkdirs();
            File f = new File(d, Fmt.safe(e.name, false));
            for (int i = 0; i < tabs.size(); i++) {           // already open: never overwrite a copy that a tab reads from
                Panel p = tabs.get(i);
                if (p instanceof ArchiveView && f.equals(((ArchiveView) p).a.file)) { select(i); return; }
            }
            try (FileOutputStream o = new FileOutputStream(f)) { e.writeTo(o); }
            openArchive(f, av -> { av.a.host = host; av.a.hostEntry = e; });
            if (host != null) Ui.toast(L.t("embedded_hint"));
        } catch (IOException x) { Ui.toast(Ui.err(x)); }
    }

    /** Same as Save in the archive's own tab. */
    void saveArchiveOf(Archive a) {
        for (Panel p : tabs) if (p instanceof ArchiveView && ((ArchiveView) p).a == a) { ((ArchiveView) p).save(); return; }
        Ui.toast(L.t("not_found"));
    }

    boolean hasArchive(Archive a) {
        for (Panel p : tabs) if (p instanceof ArchiveView && ((ArchiveView) p).a == a) return true;
        return false;
    }

    /** Is this file the source of another open archive tab? (replacing it would break that tab's lazy entries) */
    boolean openElsewhere(File f, Archive self) {
        for (Panel p : tabs) if (p instanceof ArchiveView && ((ArchiveView) p).a != self && f.equals(((ArchiveView) p).a.file)) return true;
        return false;
    }

    void openEmbeddedVideo(Entry e) {
        try {
            File d = new File(getCacheDir(), "vid"); d.mkdirs();
            File f = new File(d, Fmt.safe(e.name.contains(".") ? e.name : e.name + ".mp4", false));
            try (FileOutputStream o = new FileOutputStream(f)) { e.writeTo(o); }
            addTab(new VideoPanel(f));
        } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
    }

    boolean handleIntent(Intent in) {
        if (in == null || !Intent.ACTION_VIEW.equals(in.getAction()) || in.getData() == null) return false;
        Uri u = in.getData();
        File f;
        String mime = in.getType() != null ? in.getType() : getContentResolver().getType(u);
        if (!"file".equals(u.getScheme()) && mime != null && mime.startsWith("video/")) {      // play in place, never copy a video
            String n = nameOf(u);
            if (tabs.isEmpty()) addTab(new ExplorerView(startDir()));
            addTab(new VideoPanel(u, n == null ? "video" : n));
            return true;
        }
        if ("file".equals(u.getScheme())) f = new File(u.getPath());
        else {
            try {
                String n = nameOf(u);
                if (n == null) n = mime != null && mime.startsWith("image/") ? "opened.png" : "opened.wad";
                File d = new File(getCacheDir(), "in"); d.mkdirs();
                f = new File(d, Fmt.safe(n, false));
                try (InputStream is = getContentResolver().openInputStream(u); OutputStream os = new FileOutputStream(f)) {
                    byte[] b = new byte[65536]; int k;
                    while ((k = is.read(b)) > 0) os.write(b, 0, k);
                }
                Ui.toast(L.t("copy_opened"));
            } catch (Exception x) { Ui.toast(String.valueOf(x.getMessage())); return false; }
        }
        if (tabs.isEmpty()) addTab(new ExplorerView(startDir()));
        openFile(f);
        return true;
    }

    // ------------------------------------------------------------ storage, files, results
    boolean hasStorage() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT >= 23) return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        return true;
    }

    void ensureStorage() {
        if (hasStorage()) return;
        new AlertDialog.Builder(this).setTitle(L.t("perm_title")).setMessage(L.t("perm_msg"))
                .setPositiveButton(L.t("grant"), (d, w) -> {
                    if (Build.VERSION.SDK_INT >= 30) {
                        try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                        catch (Exception x) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                    } else if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
                }).setNegativeButton(L.t("later"), null).show();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) { if (cur >= 0) tabs.get(cur).onShow(); }

    void startForResult(Intent i, ResultCb cb) {
        int rc = ++reqSeq;
        results.put(rc, cb);
        try { startActivityForResult(i, rc); } catch (Exception e) { results.remove(rc); Ui.toast(L.t("no_app")); }
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        ResultCb cb = results.remove(rq);
        if (cb != null) cb.on(rs, d);
    }

    void pick(boolean multi, Ui.Cb<ArrayList<Uri>> cb) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multi);
        startForResult(Intent.createChooser(i, L.t("import")), (res, d) -> {
            if (res != RESULT_OK || d == null) return;
            ArrayList<Uri> l = new ArrayList<>();
            if (d.getClipData() != null) for (int k = 0; k < d.getClipData().getItemCount(); k++) l.add(d.getClipData().getItemAt(k).getUri());
            else if (d.getData() != null) l.add(d.getData());
            if (!l.isEmpty()) cb.run(l);
        });
    }

    static String nameOf(Uri u) {
        try (Cursor c = I.getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst()) { int k = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (k >= 0) return c.getString(k); }
        } catch (Exception ignored) {}
        String p = u.getLastPathSegment();
        return p == null ? "file" : p.substring(p.lastIndexOf('/') + 1);
    }

    static byte[] readUri(Uri u) throws IOException {
        try (InputStream in = I.getContentResolver().openInputStream(u)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toByteArray();
        }
    }

    static File root() { return Environment.getExternalStorageDirectory(); }

    static File exportDir(String sub) {
        File d = new File(root(), "SladeDroid/export/" + Fmt.safe(sub, false));
        if (!d.exists() && !d.mkdirs()) { d = new File(I.getExternalFilesDir(null), "export/" + Fmt.safe(sub, false)); d.mkdirs(); }
        return d;
    }

    static void writeExportQuiet(String sub, String name, byte[] data) {
        File f = new File(exportDir(sub), name);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
    }

    static void writeExport(Archive a, String name, byte[] data) {
        String sub = a != null && a.file != null ? a.file.getName().replaceAll("\\.[^.]*$", "") : "export";
        writeExportQuiet(sub, Fmt.safe(name, false), data);
        Ui.toast(L.f("exported", 1, exportDir(sub).getPath()));
    }

    void busy(String msg, Job job, Ui.Cb<Exception> done) {
        LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); l.setPadding(Ui.dp(24), Ui.dp(20), Ui.dp(24), Ui.dp(20));
        l.addView(new ProgressBar(this));
        TextView t = Ui.tv(this, msg, 16, Theme.text); t.setPadding(Ui.dp(16), 0, 0, 0); l.addView(t);
        AlertDialog d = new AlertDialog.Builder(this).setView(l).setCancelable(false).create();
        d.show();
        new Thread(() -> {
            Exception err = null;
            try { job.run(); } catch (Exception e) { err = e; }
            final Exception fe = err;
            runOnUiThread(() -> { try { d.dismiss(); } catch (Exception ignored) {} done.run(fe); });
        }).start();
    }

    // ------------------------------------------------------------ settings / about
    void settings() {
        String[] langs = {"Auto", "English", "Español"};
        String lg = Prefs.s("lang", "auto");
        String[] it = {L.t("theme") + ": " + Theme.NAMES[Prefs.i("theme", 0)], L.t("language") + ": " + langs[lg.equals("en") ? 1 : lg.equals("es") ? 2 : 0],
                L.t("base_res") + ": " + (Prefs.s("base", "").isEmpty() ? "-" : new File(Prefs.s("base", "")).getName()), L.t("hidden") + ": " + (Prefs.b("hidden", false) ? "ON" : "OFF"),
                L.t("buttons") + " / " + L.t("toolbar"),
                L.t("line_numbers") + ": " + (Prefs.b("linenums", true) ? "ON" : "OFF")};
        Ui.choose(this, L.t("settings"), it, i -> {
            switch (i) {
                case 0: Ui.choose(this, L.t("theme"), Theme.NAMES, k -> { Prefs.put("theme", k); restart(); }); break;
                case 1: Ui.choose(this, L.t("language"), langs, k -> { Prefs.put("lang", k == 1 ? "en" : k == 2 ? "es" : "auto"); restart(); }); break;
                case 2: Ui.prompt(this, L.t("base_res"), Prefs.s("base", ""), s -> { Prefs.put("base", s.trim()); Ui.toast(L.t("base_hint")); }); break;
                case 3: Prefs.put("hidden", !Prefs.b("hidden", false)); break;
                case 4: ButtonsDialog.menu(this); break;
                default: Prefs.put("linenums", !Prefs.b("linenums", true)); break;
            }
        });
    }

    void about() {
        Ui.info(this, "SladeDroid 1.3", L.t("about_text"));
    }

    void restart() {
        boolean dirty = false;
        for (Panel p : tabs) dirty |= p.dirty();
        if (dirty) { Ui.toast(L.t("restart_later")); return; }
        StringBuilder sb = new StringBuilder();
        for (Panel p : tabs) {
            if (p instanceof ExplorerView) sb.append("E|").append(((ExplorerView) p).dir.getPath()).append('\n');
            else if (p instanceof ArchiveView && ((ArchiveView) p).a.file != null) sb.append("A|").append(((ArchiveView) p).a.file.getPath()).append('\n');
        }
        Prefs.put("restore", sb.toString());
        recreate();
    }

    void restoreTabs() {
        String s = Prefs.s("restore", "");
        if (s.isEmpty()) return;
        Prefs.put("restore", "");
        for (String line : s.split("\n")) {
            if (line.length() < 3) continue;
            File f = new File(line.substring(2));
            if (line.startsWith("E|") && f.isDirectory()) addTab(new ExplorerView(f));
            else if (line.startsWith("A|") && f.isFile()) openArchive(f);
        }
    }
}
