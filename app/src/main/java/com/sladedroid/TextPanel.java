package com.sladedroid;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.nio.charset.Charset;
import java.util.HashMap;

class TextPanel extends EntryPanel {
    final LinearLayout root; final NumberedEditText et; final TextView pos; Toolbar.Bar tbar; int seenRev; boolean dirty, wrap = true, syntax = true;
    final int hlMode; int hlVer;
    final android.os.Handler hh = new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable hlRun = this::highlight;
    final Charset cs;

    TextPanel(Archive a, Entry en) {
        super(a, en);
        hlMode = Hl.mode(en.name);
        cs = Charset.forName(a != null && a.kind == Archive.WAD ? "ISO-8859-1" : "UTF-8");
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        TextView save = Ui.ibtn(c, "✓", v -> save()), more = Ui.ibtn(c, "⋮", v -> menu(v));
        root.addView(Ui.bar(c, en.name, save, more));
        et = new NumberedEditText(c);
        et.setTypeface(Typeface.MONOSPACE); et.setTextSize(13); et.setTextColor(Theme.text); et.setBackgroundColor(Theme.surface);
        et.setGravity(Gravity.TOP | Gravity.START); et.setBasePadding(Ui.dp(6), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setText(new String(en.data(), cs));
        et.setNumbers(Prefs.b("linenums", true));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            public void onTextChanged(CharSequence s, int x, int y, int z) {}
            public void afterTextChanged(Editable s) { dirty = true; schedule(); }
        });
        root.addView(et, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        pos = Ui.tv(c, "", 12, Theme.sub); pos.setPadding(Ui.dp(12), Ui.dp(3), Ui.dp(12), Ui.dp(3)); pos.setBackgroundColor(Theme.surface); pos.setSingleLine(true);
        root.addView(pos);
        et.onCursor = this::cursorInfo;
        buildToolbar();
        cursorInfo();
        dirty = false;
        schedule();
    }

    void schedule() {
        if (hlMode == Hl.NONE || !syntax) return;
        hh.removeCallbacks(hlRun);
        hh.postDelayed(hlRun, 450);
    }

    /** Colour runs are computed off the UI thread on a snapshot, then applied only if the text did not change meanwhile. */
    void highlight() {
        final String snap = et.getText().toString();
        if (snap.length() > 300_000) return;
        final int ver = ++hlVer;
        new Thread(() -> {
            final int[] runs = Hl.scan(snap, hlMode);
            hh.post(() -> { if (ver == hlVer && syntax && et.getText().length() == snap.length()) Hl.apply(et.getText(), runs); });
        }).start();
    }

    View view() { return root; }
    boolean dirty() { return dirty; }
    String label() { return dirty ? title + " •" : title; }

    void save() { if (commit(et.getText().toString().getBytes(cs))) dirty = false; MainActivity.I.refreshTabs(); }
    void saveThen(Runnable ok) { if (dirty) save(); if (!dirty) ok.run(); }

    void find() {
        Ui.prompt(MainActivity.I, L.t("find"), "", s -> {
            String t = et.getText().toString();
            int from = Math.max(et.getSelectionEnd(), 0), i = t.toLowerCase().indexOf(s.toLowerCase(), from);
            if (i < 0) i = t.toLowerCase().indexOf(s.toLowerCase());
            if (i < 0) { Ui.toast(L.t("not_found")); return; }
            et.requestFocus(); et.setSelection(i, i + s.length());
        });
    }

    void cursorInfo() { pos.setText(L.f("cursor_info", et.curLine, et.column(), et.lines)); }

    void onShow() {
        if (seenRev != Toolbar.rev) buildToolbar();
        et.setNumbers(Prefs.b("linenums", true));
    }

    // ------------------------------------------------------------ bottom toolbar
    void buildToolbar() {
        if (tbar != null) root.removeView(tbar.view);
        HashMap<String, Toolbar.Tool> t = new HashMap<>();
        t.put("find", new Toolbar.Tool(Icons.SEARCH, v -> find()));
        t.put("goto", new Toolbar.Tool(Icons.HASH, v -> gotoLine()));
        t.put("numbers", new Toolbar.Tool(Icons.LIST, v -> toggleNumbers()));
        t.put("wrap", new Toolbar.Tool(Icons.ENTER, v -> toggleWrap()));
        t.put("syntax", new Toolbar.Tool(Icons.CODE, v -> toggleSyntax()));
        t.put("save", new Toolbar.Tool(Icons.SAVE, v -> save()));
        t.put("hex", new Toolbar.Tool(Icons.GRID, v -> MainActivity.I.openHex(a, e)));
        tbar = Toolbar.build(MainActivity.I, "text", t);
        seenRev = Toolbar.rev;
        root.addView(tbar.view);
    }

    void toggleNumbers() { boolean on = !Prefs.b("linenums", true); Prefs.put("linenums", on); et.setNumbers(on); }
    void toggleWrap() { wrap = !wrap; et.setHorizontallyScrolling(!wrap); }
    void toggleSyntax() { syntax = !syntax; if (syntax) highlight(); else { hlVer++; Hl.clear(et.getText()); } }

    void gotoLine() {
        Ui.prompt(MainActivity.I, L.t("goto_line") + " (1-" + et.lines + ")", "" + et.curLine, s -> {
            int n = Math.max(1, Math.min(Ui.num(s), et.lines));
            int off = et.offsetOfLine(n);
            et.requestFocus(); et.setSelection(off); et.bringPointIntoView(off);
        });
    }

    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("find"), L.t("goto_line"), (Prefs.b("linenums", true) ? "☑ " : "☐ ") + L.t("line_numbers"), L.t("wrap"),
                (syntax ? "☑ " : "☐ ") + L.t("syntax"), L.t("export"), L.t("view_hex"), L.t("save_archive"), L.t("buttons")}, new Runnable[]{
                this::find,
                this::gotoLine,
                this::toggleNumbers,
                this::toggleWrap,
                this::toggleSyntax,
                () -> export(e.name + ".txt", et.getText().toString().getBytes(cs)),
                () -> MainActivity.I.openHex(a, e),
                this::saveArchive,
                () -> ButtonsDialog.edit(MainActivity.I, "text", null)});
    }
}
