package com.sladedroid;

import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import java.util.Locale;

/** Colour picker: hex field (#RRGGBB / #AARRGGBB) + A/R/G/B sliders with a live preview chip. */
final class ColorDialog {
    private ColorDialog() {}

    /** Parses #RRGGBB, RRGGBB, #AARRGGBB; null when invalid. RGB-only values get alpha 255. */
    static Integer parse(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() != 6 && s.length() != 8) return null;
        try {
            long v = Long.parseLong(s, 16);
            return s.length() == 6 ? (int) (0xFF000000L | v) : (int) v;
        } catch (NumberFormatException e) { return null; }
    }

    static String hex(int argb, boolean alpha) {
        return alpha ? String.format(Locale.US, "#%08X", argb) : String.format(Locale.US, "#%06X", argb & 0xFFFFFF);
    }

    static void show(Context c, String title, int initial, boolean withAlpha, Ui.Cb<Integer> ok) {
        final int[] v = {withAlpha ? initial : (initial | 0xFF000000)};
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), Ui.dp(4));
        View chip = new View(c);
        box.addView(chip, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(40)));
        EditText hx = new EditText(c);
        hx.setSingleLine(true); hx.setTextColor(Theme.text); hx.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        box.addView(hx);
        String[] names = withAlpha ? new String[]{"A", "R", "G", "B"} : new String[]{"R", "G", "B"};
        int[] shifts = withAlpha ? new int[]{24, 16, 8, 0} : new int[]{16, 8, 0};
        SeekBar[] bars = new SeekBar[names.length];
        final boolean[] busy = {false};
        Runnable sync = () -> {
            busy[0] = true;
            chip.setBackgroundColor(v[0] | (withAlpha ? 0 : 0xFF000000));
            String t = hex(v[0], withAlpha);
            if (!hx.getText().toString().equalsIgnoreCase(t)) hx.setText(t);
            for (int i = 0; i < bars.length; i++) bars[i].setProgress((v[0] >>> shifts[i]) & 255);
            busy[0] = false;
        };
        for (int i = 0; i < bars.length; i++) {
            final int sh = shifts[i];
            LinearLayout row = new LinearLayout(c);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView l = Ui.tv(c, names[i], 13, Theme.sub);
            row.addView(l, new LinearLayout.LayoutParams(Ui.dp(20), Ui.WC));
            bars[i] = new SeekBar(c);
            bars[i].setMax(255);
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (!user || busy[0]) return;
                    v[0] = (v[0] & ~(255 << sh)) | (p << sh);
                    sync.run();
                }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            row.addView(bars[i], new LinearLayout.LayoutParams(0, Ui.dp(40), 1));
            box.addView(row);
        }
        hx.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable e) {
                if (busy[0]) return;
                Integer p = parse(e.toString());
                if (p == null) return;
                v[0] = withAlpha ? p : (p | 0xFF000000);
                busy[0] = true;
                chip.setBackgroundColor(v[0] | (withAlpha ? 0 : 0xFF000000));
                for (int i = 0; i < bars.length; i++) bars[i].setProgress((v[0] >>> shifts[i]) & 255);
                busy[0] = false;
            }
        });
        sync.run();
        ScrollView sv = new ScrollView(c);
        sv.addView(box);
        new AlertDialog.Builder(c).setTitle(title).setView(sv)
                .setPositiveButton(L.t("ok"), (d, w) -> {
                    Integer p = parse(hx.getText().toString());
                    if (p == null) { Ui.toast(L.t("bad_color")); return; }
                    ok.run(withAlpha ? p : (p | 0xFF000000));
                })
                .setNegativeButton(L.t("cancel"), null).show();
    }
}
