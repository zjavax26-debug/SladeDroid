package com.sladedroid;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.BtnPrefs;
import java.util.ArrayList;
import java.util.HashMap;

/** Settings ▸ Buttons: choose a bar, then drag the handles to reorder and tick the buttons to show. */
final class ButtonsDialog {
    private ButtonsDialog() {}

    static void menu(MainActivity c) {
        String[] names = new String[Toolbar.KEYS.length];
        for (int i = 0; i < names.length; i++) names[i] = L.t("tbk_" + Toolbar.KEYS[i]);
        final AlertDialog[] dd = new AlertDialog[1];
        dd[0] = new AlertDialog.Builder(c)
                .setCustomTitle(Ui.titleBar(c, L.t("buttons"), v -> dd[0].dismiss()))
                .setItems(names, (d, w) -> edit(c, Toolbar.KEYS[w], () -> menu(c)))
                .setNeutralButton(L.t("reset"), (d, w) -> Ui.confirm(c, L.t("reset_q"), () -> {
                    for (String k : Toolbar.KEYS) Prefs.put("tb_" + k, "");
                    changed(c);
                    menu(c);
                }))
                .setPositiveButton(L.t("ok"), null)
                .create();
        dd[0].show();
    }

    static void changed(MainActivity c) { Toolbar.rev++; c.toolbarsChanged(); }

    static void edit(MainActivity c, String key, Runnable done) {
        ArrayList<BtnPrefs.Item> items = BtnPrefs.load(Prefs.s("tb_" + key, ""), Toolbar.all(key), Toolbar.defOn(key));
        ScrollView sv = new ScrollView(c);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        sv.addView(box);
        HashMap<String, CheckBox> cbs = new HashMap<>();
        for (BtnPrefs.Item it : items) box.addView(row(c, sv, box, it, cbs), new LinearLayout.LayoutParams(Ui.MP, Ui.dp(52)));
        final AlertDialog[] dd = new AlertDialog[1];
        dd[0] = new AlertDialog.Builder(c)
                .setCustomTitle(Ui.titleBar(c, L.t("tbk_" + key), v -> { dd[0].dismiss(); if (done != null) done.run(); }))
                .setView(sv)
                .setPositiveButton(L.t("save"), (d, w) -> {
                    ArrayList<BtnPrefs.Item> r = new ArrayList<>();
                    for (int i = 0; i < box.getChildCount(); i++) {
                        String id = (String) box.getChildAt(i).getTag();
                        r.add(new BtnPrefs.Item(id, cbs.get(id).isChecked()));
                    }
                    Prefs.put("tb_" + key, BtnPrefs.save(r));
                    changed(c);
                    if (done != null) done.run();
                })
                .setNegativeButton(L.t("cancel"), (d, w) -> { if (done != null) done.run(); })
                .create();
        dd[0].show();
    }

    /** One row: drag handle, icon, name, checkbox. Dragging the handle moves the row; it is dropped at the nearest slot. */
    static View row(MainActivity c, ScrollView sv, LinearLayout box, BtnPrefs.Item it, HashMap<String, CheckBox> cbs) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setTag(it.id); r.setPadding(Ui.dp(8), 0, Ui.dp(12), 0);
        IconView h = new IconView(c, Icons.HANDLE, Theme.sub);
        IconView ic = new IconView(c, Toolbar.iconFor(it.id), Theme.text);
        TextView t = Ui.tv(c, Toolbar.label(it.id), 17, Theme.text);
        t.setPadding(Ui.dp(10), 0, 0, 0);
        CheckBox cb = new CheckBox(c);
        cb.setChecked(it.on);
        cb.setButtonTintList(ColorStateList.valueOf(Theme.accent));
        cbs.put(it.id, cb);
        r.addView(h, new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(48)));
        r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(28), Ui.dp(28)));
        r.addView(t, new LinearLayout.LayoutParams(0, Ui.WC, 1));
        r.addView(cb);
        final float[] start = new float[1];
        h.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = ev.getRawY();
                    r.setBackgroundColor(Theme.sel); r.setTranslationZ(Ui.dp(6));
                    sv.requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    r.setTranslationY(ev.getRawY() - start[0]);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float center = r.getTop() + r.getTranslationY() + r.getHeight() / 2f;
                    int pos = 0;
                    for (int i = 0; i < box.getChildCount(); i++) {
                        View o = box.getChildAt(i);
                        if (o != r && o.getTop() + o.getHeight() / 2f < center) pos++;
                    }
                    r.setTranslationY(0); r.setTranslationZ(0); r.setBackgroundColor(0);
                    box.removeView(r);
                    box.addView(r, pos, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(52)));
                    return true;
                }
                default: return true;
            }
        });
        return r;
    }
}
