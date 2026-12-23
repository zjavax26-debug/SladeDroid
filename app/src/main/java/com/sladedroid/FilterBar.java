package com.sladedroid;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.sladedroid.core.Find;

/** Bottom filter bar (MiXplorer style): close, match-mode menu, text field, enter. Long-press enter = recursive search. */
final class FilterBar {
    interface Listener { void change(int mode, String text); void recursive(int mode, String text); void close(); }

    final LinearLayout view; final EditText et; final Listener ls; int mode;

    FilterBar(Context c, Listener ls) {
        this.ls = ls;
        mode = Prefs.i("fmode", 0);
        view = new LinearLayout(c);
        view.setGravity(Gravity.CENTER_VERTICAL); view.setBackgroundColor(Theme.bar); view.setVisibility(View.GONE);
        et = new EditText(c);
        view.addView(Ui.icon(c, Icons.CLOSE, Theme.barText, L.t("close"), v -> { et.setText(""); ls.close(); }));
        view.addView(Ui.icon(c, Icons.MENU, Theme.barText, L.t("filter_mode"), v -> modeMenu(c, v)));
        et.setSingleLine(true); et.setBackground(null); et.setTextSize(15);
        et.setTextColor(Theme.barText); et.setHintTextColor(Theme.sub); et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        updHint();
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable e) { check(); ls.change(mode, text()); }
        });
        et.setOnEditorActionListener((tv, action, ev) -> { enter(); return true; });
        view.addView(et, new LinearLayout.LayoutParams(0, Ui.dp(48), 1));
        IconView enter = Ui.icon(c, Icons.ENTER, Theme.barText, L.t("filter_enter"), v -> enter());
        enter.setOnLongClickListener(v -> { ls.recursive(mode, text()); return true; });
        view.addView(enter);
    }

    String text() { return et.getText().toString().trim(); }

    void updHint() { et.setHint(L.t("filter_hint") + " (" + L.t("fm_" + mode) + ")"); }

    /** Invalid regular expressions turn the text red instead of silently matching nothing. */
    void check() {
        boolean bad = mode == Find.REGEX && !new Find.Name(mode, text()).valid;
        et.setTextColor(bad ? 0xFFE53935 : Theme.barText);
    }

    void enter() { Ui.hideKeyboard(et); ls.change(mode, text()); }

    void modeMenu(Context c, View anchor) {
        String[] n = new String[5];
        for (int i = 0; i < 5; i++) n[i] = L.t("fm_" + i);
        Ui.radioMenu(c, anchor, n, mode, i -> { mode = i; Prefs.put("fmode", i); updHint(); check(); ls.change(mode, text()); });
    }

    void show() { view.setVisibility(View.VISIBLE); et.post(() -> Ui.showKeyboard(et)); }
    void hide() { Ui.hideKeyboard(et); view.setVisibility(View.GONE); }
    boolean shown() { return view.getVisibility() == View.VISIBLE; }
}
