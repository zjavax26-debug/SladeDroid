package com.sladedroid;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.Find;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** "Search recursively" window: name matching, type, where to look (contents / inside WAD+PK3), size and date limits. */
final class FindDialog {
    private FindDialog() {}

    static final String[] TYPES = {"ft_all", "ft_dirs", "ft_files", "ft_images", "ft_audio", "ft_video", "ft_archives", "ft_text"};
    static final String[] UNAME = {"B", "KB", "MB", "GB"};
    static final long[] UNIT = {1L, 1024L, 1024L * 1024L, 1024L * 1024L * 1024L};
    static final int F_CUR = 1, F_CONTENT = 2, F_INNER = 4, F_NOSEARCH = 8;

    static String[] modeNames() { String[] n = new String[5]; for (int i = 0; i < 5; i++) n[i] = L.t("fm_" + i); return n; }
    static String[] typeNames() { String[] n = new String[TYPES.length]; for (int i = 0; i < n.length; i++) n[i] = L.t(TYPES[i]); return n; }

    static CheckBox check(MainActivity c, String label, boolean on) {
        CheckBox b = new CheckBox(c);
        b.setText(label); b.setTextColor(Theme.text); b.setTextSize(16); b.setChecked(on);
        b.setButtonTintList(android.content.res.ColorStateList.valueOf(Theme.accent));
        return b;
    }

    static LinearLayout sizeRow(MainActivity c, String label, EditText et, int[] unit, int w) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        et.setSingleLine(true); et.setInputType(InputType.TYPE_CLASS_NUMBER); et.setText("0"); et.setTextColor(Theme.text);
        et.setMinWidth(Ui.dp(72)); et.setSelectAllOnFocus(true);
        TextView u = Ui.tv(c, UNAME[unit[w]] + " ▾", 16, Theme.text);
        u.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        u.setOnClickListener(v -> Ui.radioMenu(c, v, UNAME, unit[w], i -> { unit[w] = i; u.setText(UNAME[i] + " ▾"); }));
        r.addView(Ui.tv(c, label + ": ", 16, Theme.text));
        r.addView(et);
        r.addView(u);
        return r;
    }

    static long sizeOf(EditText et, int unit) {
        try {
            long v = Long.parseLong(et.getText().toString().trim());
            return v <= 0 ? -1 : v * UNIT[unit];
        } catch (NumberFormatException e) { return -1; }
    }

    static void dateRow(MainActivity c, LinearLayout parent, String label, long[] date, int w) {
        TextView t = Ui.tv(c, "", 16, Theme.text);
        t.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
        Runnable upd = () -> t.setText(label + ": " + (date[w] < 0 ? L.t("not_set") : new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(date[w]))));
        upd.run();
        t.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            if (date[w] >= 0) cal.setTimeInMillis(date[w]);
            new DatePickerDialog(c, (pk, y, m, d) -> {
                Calendar k = Calendar.getInstance();
                k.clear(); k.set(y, m, d, 0, 0, 0);
                date[w] = k.getTimeInMillis();
                upd.run();
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        t.setOnLongClickListener(v -> { date[w] = -1; upd.run(); return true; });
        parent.addView(t);
    }

    static void show(MainActivity c, File base, int mode0, String text0) {
        final int[] mode = {mode0}, type = {Prefs.i("fd_type", 0)}, unit = {2, 2};
        final long[] date = {-1, -1};           // [0] before, [1] after
        int flags = Prefs.i("fd_flags", F_INNER);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(24), Ui.dp(4), Ui.dp(24), Ui.dp(8));

        LinearLayout r1 = new LinearLayout(c);
        r1.setGravity(Gravity.CENTER_VERTICAL);
        TextView modeTv = Ui.tv(c, L.t("fm_" + mode[0]) + " ▾", 16, Theme.text);
        modeTv.setPadding(0, Ui.dp(8), Ui.dp(12), Ui.dp(8));
        EditText et = new EditText(c);
        et.setSingleLine(true); et.setHint(L.t("fd_word")); et.setText(text0 == null ? "" : text0);
        et.setTextColor(Theme.text); et.setHintTextColor(Theme.sub); et.setSelection(et.getText().length());
        modeTv.setOnClickListener(v -> Ui.radioMenu(c, v, modeNames(), mode[0], i -> { mode[0] = i; modeTv.setText(L.t("fm_" + i) + " ▾"); }));
        r1.addView(modeTv);
        r1.addView(et, new LinearLayout.LayoutParams(0, Ui.WC, 1));
        box.addView(r1);

        TextView oh = Ui.tv(c, "▾  " + L.t("options"), 16, Theme.text);
        oh.setTypeface(null, Typeface.BOLD); oh.setPadding(0, Ui.dp(14), 0, Ui.dp(6));
        LinearLayout opts = new LinearLayout(c);
        opts.setOrientation(LinearLayout.VERTICAL);
        oh.setOnClickListener(v -> {
            boolean open = opts.getVisibility() != View.VISIBLE;
            opts.setVisibility(open ? View.VISIBLE : View.GONE);
            oh.setText((open ? "▾  " : "▸  ") + L.t("options"));
        });
        box.addView(oh);

        TextView typeTv = Ui.tv(c, L.t("fd_type") + ": " + L.t(TYPES[type[0]]) + " ▾", 16, Theme.text);
        typeTv.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        typeTv.setOnClickListener(v -> Ui.radioMenu(c, v, typeNames(), type[0], i -> { type[0] = i; typeTv.setText(L.t("fd_type") + ": " + L.t(TYPES[i]) + " ▾"); }));
        opts.addView(typeTv);
        CheckBox cur = check(c, L.t("fd_cur"), (flags & F_CUR) != 0), content = check(c, L.t("fd_content"), (flags & F_CONTENT) != 0),
                inner = check(c, L.t("fd_inner"), (flags & F_INNER) != 0), nos = check(c, L.t("fd_nosearch"), (flags & F_NOSEARCH) != 0);
        opts.addView(cur); opts.addView(content); opts.addView(inner); opts.addView(nos);
        EditText minEt = new EditText(c), maxEt = new EditText(c);
        opts.addView(sizeRow(c, L.t("fd_larger"), minEt, unit, 0));
        opts.addView(sizeRow(c, L.t("fd_smaller"), maxEt, unit, 1));
        dateRow(c, opts, L.t("fd_before"), date, 0);
        dateRow(c, opts, L.t("fd_after"), date, 1);
        box.addView(opts);

        ScrollView sv = new ScrollView(c);
        sv.addView(box);
        final AlertDialog[] dd = new AlertDialog[1];
        dd[0] = new AlertDialog.Builder(c)
                .setCustomTitle(Ui.titleBar(c, L.t("find_rec"), v -> dd[0].dismiss()))
                .setView(sv)
                .setPositiveButton(L.t("execute"), null)
                .create();
        dd[0].show();
        // custom click so that validation errors keep the dialog open
        dd[0].getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Find.Query q = new Find.Query();
            q.mode = mode[0]; q.text = et.getText().toString().trim(); q.type = type[0];
            q.currentOnly = cur.isChecked(); q.contents = content.isChecked(); q.inner = inner.isChecked(); q.ignoreNoSearch = nos.isChecked();
            q.hidden = Prefs.b("hidden", false);
            q.minSize = sizeOf(minEt, unit[0]); q.maxSize = sizeOf(maxEt, unit[1]);
            q.before = date[0]; q.after = date[1];
            if (q.mode == Find.REGEX && !new Find.Name(q.mode, q.text).valid) { et.setError(L.t("bad_regex")); return; }
            if (q.text.isEmpty() && q.type == Find.T_ALL && q.minSize < 0 && q.maxSize < 0 && q.before < 0 && q.after < 0) { Ui.toast(L.t("fd_empty")); return; }
            Prefs.put("fd_type", q.type);
            Prefs.put("fd_flags", (q.currentOnly ? F_CUR : 0) | (q.contents ? F_CONTENT : 0) | (q.inner ? F_INNER : 0) | (q.ignoreNoSearch ? F_NOSEARCH : 0));
            dd[0].dismiss();
            c.openSearch(base, q);
        });
    }
}
