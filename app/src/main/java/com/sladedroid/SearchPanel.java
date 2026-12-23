package com.sladedroid;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.sladedroid.core.Archive;
import com.sladedroid.core.Entry;
import com.sladedroid.core.Find;
import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Results of a recursive search: files, folders, text matches and entries found inside WAD / PK3 archives. */
class SearchPanel extends Panel {
    final MainActivity c = MainActivity.I;
    final File base; final Find.Query q;
    final ArrayList<Find.Hit> hits = new ArrayList<>(), pending = new ArrayList<>();
    final LinearLayout ui; final ListView list; final TextView status; final BaseAdapter ad;
    final Handler h = new Handler(Looper.getMainLooper());
    IconView actBtn;
    AtomicBoolean cancel = new AtomicBoolean();
    volatile boolean running; volatile int dirs, files; boolean queued;

    SearchPanel(File base, Find.Query q) {
        this.base = base; this.q = q;
        title = L.t("search") + ": " + (q.text.isEmpty() ? "*" : q.text);
        ui = new LinearLayout(c); ui.setOrientation(LinearLayout.VERTICAL); ui.setBackgroundColor(Theme.bg);
        actBtn = Ui.icon(c, Icons.STOP, Theme.barText, L.t("stop"), v -> { if (running) cancel.set(true); else start(); });
        ui.addView(Ui.bar(c, title + "  ·  " + (base.getName().isEmpty() ? "/" : base.getName()), actBtn));
        status = Ui.tv(c, "", 12, Theme.sub); status.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4)); status.setBackgroundColor(Theme.surface);
        ui.addView(status);
        list = new ListView(c);
        list.setDivider(new android.graphics.drawable.ColorDrawable(Theme.line)); list.setDividerHeight(1);
        ad = new BaseAdapter() {
            public int getCount() { return hits.size(); }
            public Object getItem(int i) { return hits.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) { Row r = v == null ? new Row() : (Row) v; r.bind(hits.get(i)); return r; }
        };
        list.setAdapter(ad);
        list.setOnItemClickListener((p, v, i, id) -> open(hits.get(i)));
        list.setOnItemLongClickListener((p, v, i, id) -> { hitMenu(v, hits.get(i)); return true; });
        ui.addView(list, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        start();
    }

    class Row extends LinearLayout {
        final FileIcon ic; final TextView n, s, r;
        Row() {
            super(c);
            setOrientation(HORIZONTAL); setGravity(Gravity.CENTER_VERTICAL); setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(12), Ui.dp(7));
            ic = new FileIcon(c); addView(ic);
            LinearLayout col = new LinearLayout(c); col.setOrientation(VERTICAL); col.setPadding(Ui.dp(12), 0, Ui.dp(8), 0);
            n = Ui.tv(c, "", 16, Theme.text); n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            s = Ui.tv(c, "", 12, Theme.sub); s.setMaxLines(2); s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            col.addView(n); col.addView(s);
            addView(col, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            r = Ui.tv(c, "", 13, Theme.sub); r.setSingleLine(true);
            addView(r);
        }
        void bind(Find.Hit x) {
            boolean in = x.inner != null;
            ic.set(x.dir, x.dir ? "" : Fmt.ftag(x.file), x.dir ? 0xFFFFB300 : Fmt.fcolor(x.file));
            n.setText(in ? x.inner : x.file.getName());
            String loc = x.file.getParent() == null ? "/" : x.file.getParent();
            s.setText(in ? "▸ " + x.file.getName() + "  ·  " + loc : loc + (x.note != null ? "\n" + x.note : ""));
            r.setText(x.dir ? "" : Fmt.size(x.size));
        }
    }

    // ------------------------------------------------------------ search thread
    void start() {
        hits.clear();
        synchronized (pending) { pending.clear(); queued = false; }
        ad.notifyDataSetChanged();
        cancel = new AtomicBoolean();
        final AtomicBoolean cn = cancel;
        running = true; dirs = 0; files = 0;
        actBtn.setIcon(Icons.STOP);
        upd();
        new Thread(() -> {
            Find.run(base, q, new Find.Sink() {
                public void hit(Find.Hit x) { synchronized (pending) { pending.add(x); } queue(); }
                public void progress(int d, int f) { dirs = d; files = f; queue(); }
            }, cn);
            running = false;
            queue();
        }).start();
    }

    void queue() {
        synchronized (pending) { if (queued) return; queued = true; }
        h.postDelayed(this::flush, 200);
    }

    void flush() {
        synchronized (pending) { hits.addAll(pending); pending.clear(); queued = false; }
        ad.notifyDataSetChanged();
        actBtn.setIcon(running ? Icons.STOP : Icons.REFRESH);
        actBtn.setContentDescription(L.t(running ? "stop" : "refresh"));
        upd();
    }

    void upd() {
        status.setText(running ? L.f("searching", hits.size(), dirs, files)
                : L.f("search_done", hits.size()) + (hits.size() >= Find.MAX_HITS ? "  (" + L.t("limited") + ")" : ""));
    }

    // ------------------------------------------------------------ actions
    void open(Find.Hit x) {
        if (x.inner != null) { c.openArchive(x.file, av -> openInner(av, x)); return; }
        if (x.dir) c.addTab(new ExplorerView(x.file)); else c.openFile(x.file);
    }

    static String entryName(Archive a, Entry e) { return a.kind == Archive.ZIP ? e.path() : e.name; }

    void openInner(ArchiveView av, Find.Hit x) {
        Archive a = av.a;
        Entry e = null;
        if (x.index >= 0 && x.index < a.entries.size() && entryName(a, a.entries.get(x.index)).equals(x.inner)) e = a.entries.get(x.index);
        if (e == null) for (Entry k : a.entries) if (entryName(a, k).equals(x.inner)) { e = k; break; }
        if (e == null) { Ui.toast(L.t("not_found")); return; }
        if (a.kind == Archive.WAD) {
            int i = a.entries.indexOf(e);
            for (int m : a.maps()) if (m == i) { c.openMap(a, i); return; }
        }
        c.openEntry(a, e);
    }

    void hitMenu(View v, Find.Hit x) {
        Ui.menu(c, v, new String[]{L.t("open"), L.t("go_folder"), L.t("copy_path")}, new Runnable[]{
                () -> open(x),
                () -> c.addTab(new ExplorerView(x.dir ? x.file : x.file.getParentFile() == null ? x.file : x.file.getParentFile())),
                () -> {
                    ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("path", x.file.getPath() + (x.inner != null ? "!" + x.inner : "")));
                    Ui.toast(L.t("copied_path"));
                }});
    }

    View view() { return ui; }
    void close() { cancel.set(true); }
    void confirmClose(Runnable ok) { ok.run(); }
}
