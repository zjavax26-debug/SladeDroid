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

class TextPanel extends EntryPanel {
    final LinearLayout root; final EditText et; boolean dirty, wrap = true, syntax = true;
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
        et = new EditText(c);
        et.setTypeface(Typeface.MONOSPACE); et.setTextSize(13); et.setTextColor(Theme.text); et.setBackgroundColor(Theme.surface);
        et.setGravity(Gravity.TOP | Gravity.START); et.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setText(new String(en.data(), cs));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            public void onTextChanged(CharSequence s, int x, int y, int z) {}
            public void afterTextChanged(Editable s) { dirty = true; schedule(); }
        });
        root.addView(et, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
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

    void save() { commit(et.getText().toString().getBytes(cs)); dirty = false; MainActivity.I.refreshTabs(); }

    void find() {
        Ui.prompt(MainActivity.I, L.t("find"), "", s -> {
            String t = et.getText().toString();
            int from = Math.max(et.getSelectionEnd(), 0), i = t.toLowerCase().indexOf(s.toLowerCase(), from);
            if (i < 0) i = t.toLowerCase().indexOf(s.toLowerCase());
            if (i < 0) { Ui.toast(L.t("not_found")); return; }
            et.requestFocus(); et.setSelection(i, i + s.length());
        });
    }

    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("find"), L.t("wrap"), (syntax ? "☑ " : "☐ ") + L.t("syntax"), L.t("export"), L.t("view_hex")}, new Runnable[]{
                this::find,
                () -> { wrap = !wrap; et.setHorizontallyScrolling(!wrap); },
                () -> { syntax = !syntax; if (syntax) highlight(); else { hlVer++; Hl.clear(et.getText()); } },
                () -> export(e.name + ".txt", et.getText().toString().getBytes(cs)),
                () -> MainActivity.I.openHex(a, e)});
    }
}
