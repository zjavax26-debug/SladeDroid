package com.sladedroid;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

final class Ui {
    static final int MP = -1, WC = -2;
    static float dens = 2f;
    interface Cb<T> { void run(T v); }
    interface FormCb { void done(String[] v, int flags); }

    static void init(Context c) { dens = c.getResources().getDisplayMetrics().density; }
    static int dp(float v) { return (int) (v * dens + 0.5f); }

    static TextView tv(Context c, String s, float sp, int col) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(col);
        return t;
    }
    static Drawable ripple(int fill) {
        return new RippleDrawable(ColorStateList.valueOf(0x44888888), new ColorDrawable(fill), new ColorDrawable(Color.WHITE));
    }
    static TextView ibtn(Context c, String g, View.OnClickListener l) {
        TextView t = tv(c, g, 20, Theme.barText);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        t.setBackground(ripple(0));
        t.setOnClickListener(l);
        return t;
    }
    static TextView btn(Context c, String s, View.OnClickListener l) {
        TextView t = tv(c, s, 14, Theme.accent);
        t.setGravity(Gravity.CENTER); t.setPadding(dp(14), 0, dp(14), 0); t.setMinHeight(dp(44));
        t.setBackground(ripple(0)); t.setOnClickListener(l); t.setSingleLine(true);
        return t;
    }
    /** Top bar with a title and action buttons on the right. */
    static LinearLayout bar(Context c, String title, View... acts) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.HORIZONTAL); b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackgroundColor(Theme.bar); b.setPadding(dp(14), 0, dp(4), 0);
        TextView t = tv(c, title, 16, Theme.barText);
        t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        b.addView(t, new LinearLayout.LayoutParams(0, dp(48), 1));
        for (View v : acts) b.addView(v);
        return b;
    }
    static View pad(View v) {
        FrameLayout f = new FrameLayout(v.getContext());
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(v);
        return f;
    }

    static void toast(String s) { Toast.makeText(MainActivity.I, s, Toast.LENGTH_SHORT).show(); }

    static void menu(Context c, View anchor, String[] names, Runnable[] acts) {
        PopupMenu pm = new PopupMenu(c, anchor);
        for (int i = 0; i < names.length; i++) pm.getMenu().add(0, i, i, names[i]);
        pm.setOnMenuItemClickListener(it -> { acts[it.getItemId()].run(); return true; });
        pm.show();
    }
    static void confirm(Context c, String msg, Runnable ok) {
        new AlertDialog.Builder(c).setMessage(msg).setPositiveButton(L.t("ok"), (d, w) -> ok.run()).setNegativeButton(L.t("cancel"), null).show();
    }
    static void info(Context c, String title, String msg) {
        new AlertDialog.Builder(c).setTitle(title).setMessage(msg).setPositiveButton(L.t("ok"), null).show();
    }
    static void prompt(Context c, String title, String init, Cb<String> ok) {
        EditText et = new EditText(c);
        et.setText(init); et.setSingleLine(true); et.setSelectAllOnFocus(true);
        new AlertDialog.Builder(c).setTitle(title).setView(pad(et))
                .setPositiveButton(L.t("ok"), (d, w) -> ok.run(et.getText().toString()))
                .setNegativeButton(L.t("cancel"), null).show();
    }
    static void choose(Context c, String title, String[] items, Cb<Integer> cb) {
        new AlertDialog.Builder(c).setTitle(title).setItems(items, (d, w) -> cb.run(w)).show();
    }
    static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    /** Numeric fields + flag checkboxes (flag i = bit i; null name = hidden). */
    static void form(Context c, String title, String[] labels, String[] vals, String[] flagNames, int flags, FormCb cb) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(4), dp(20), dp(4));
        EditText[] ed = new EditText[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView l = tv(c, labels[i], 12, Theme.sub);
            ed[i] = new EditText(c);
            ed[i].setSingleLine(true); ed[i].setText(vals[i]); ed[i].setTextColor(Theme.text);
            ed[i].setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
            box.addView(l); box.addView(ed[i]);
        }
        CheckBox[] cbs = new CheckBox[flagNames == null ? 0 : flagNames.length];
        for (int i = 0; i < cbs.length; i++) {
            if (flagNames[i] == null) continue;
            cbs[i] = new CheckBox(c);
            cbs[i].setText(flagNames[i]); cbs[i].setTextColor(Theme.text); cbs[i].setChecked((flags & (1 << i)) != 0);
            box.addView(cbs[i]);
        }
        ScrollView sv = new ScrollView(c);
        sv.addView(box);
        new AlertDialog.Builder(c).setTitle(title).setView(sv)
                .setPositiveButton(L.t("ok"), (d, w) -> {
                    String[] r = new String[ed.length];
                    for (int i = 0; i < r.length; i++) r[i] = ed[i].getText().toString();
                    int f = flags;
                    for (int i = 0; i < cbs.length; i++) if (cbs[i] != null) f = cbs[i].isChecked() ? (f | (1 << i)) : (f & ~(1 << i));
                    cb.done(r, f);
                }).setNegativeButton(L.t("cancel"), null).show();
    }

    // ------------------------------------------------------------ icon buttons, radio menus, keyboard (toolbar support)
    static IconView icon(Context c, int id, int color, String desc, View.OnClickListener l) {
        IconView v = new IconView(c, id, color);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        v.setBackground(ripple(0)); v.setOnClickListener(l); v.setContentDescription(desc);
        return v;
    }

    /** Popup menu with radio marks (like MiXplorer's filter-mode menu). */
    static void radioMenu(Context c, View anchor, String[] names, int checked, Cb<Integer> cb) {
        PopupMenu pm = new PopupMenu(c, anchor);
        for (int i = 0; i < names.length; i++) pm.getMenu().add(0, i, i, names[i]).setCheckable(true);
        pm.getMenu().setGroupCheckable(0, true, true);
        if (checked >= 0 && checked < names.length) pm.getMenu().getItem(checked).setChecked(true);
        pm.setOnMenuItemClickListener(it -> { cb.run(it.getItemId()); return true; });
        pm.show();
    }

    /** Dialog title with a close (X) button on the right. */
    static LinearLayout titleBar(Context c, String title, View.OnClickListener close) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(dp(24), dp(10), dp(8), dp(4));
        TextView t = tv(c, title, 20, Theme.text);
        t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        b.addView(t, new LinearLayout.LayoutParams(0, WC, 1));
        b.addView(icon(c, Icons.CLOSE, Theme.sub, L.t("close"), close));
        return b;
    }

    static void showKeyboard(View v) {
        v.requestFocus();
        ((android.view.inputmethod.InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(v, 0);
    }
    static void hideKeyboard(View v) {
        ((android.view.inputmethod.InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    /** Text of an open / save failure: core errors carry a code that is translated; anything else shows its own message. */
    static String err(Exception x) {
        if (x instanceof com.sladedroid.core.ArchiveError) {
            com.sladedroid.core.ArchiveError e = (com.sladedroid.core.ArchiveError) x;
            return L.t("err_" + e.code) + (e.detail.isEmpty() ? "" : "\n" + e.detail);
        }
        return String.valueOf(x.getMessage());
    }

    /** The one "unsaved changes" dialog of the whole app: Save / Don't save / Cancel. */
    static void unsaved(Context c, String message, Runnable save, Runnable discard) {
        new AlertDialog.Builder(c).setMessage(message)
                .setPositiveButton(L.t("save"), (d, w) -> save.run())
                .setNegativeButton(L.t("dont_save"), (d, w) -> discard.run())
                .setNeutralButton(L.t("cancel"), null).show();
    }
}
