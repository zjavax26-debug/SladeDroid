package com.sladedroid;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.sladedroid.core.*;
import java.util.ArrayList;
import java.util.Locale;

/** TEXTURE1/2 and PNAMES viewer: lists textures, renders them from their patches, exports ZDoom TEXTURES. */
class TexturePanel extends EntryPanel {
    final boolean isP; String[] pn = new String[0]; ArrayList<TextureX.Tex> texs = new ArrayList<>();
    final LinearLayout root; final ListView list; final int[] pal;

    TexturePanel(Archive a, Entry en, int type) {
        super(a, en);
        isP = type == Types.PNAMES;
        pal = Gfx.palette(Res.playpal(a), 0);
        byte[] d = en.data();
        if (isP) pn = TextureX.pnames(d);
        else { pn = TextureX.pnames(Res.patch(a, "PNAMES")); texs = TextureX.parse(d, pn); }
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        root.addView(Ui.bar(c, en.name + "  (" + (isP ? pn.length : texs.size()) + ")", Ui.ibtn(c, "⋮", v -> menu(v))));
        list = new ListView(c);
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return isP ? pn.length : texs.size(); }
            public Object getItem(int i) { return null; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) {
                TextView t = v != null ? (TextView) v : new TextView(MainActivity.I);
                t.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12)); t.setTextSize(15); t.setTextColor(Theme.text);
                if (isP) t.setText(pn[i] + "   " + (Res.patch(a, pn[i]) != null ? "✓" : "✗ " + L.t("missing")));
                else { TextureX.Tex x = texs.get(i); t.setText(String.format(Locale.US, "%s   %dx%d   (%d %s)", x.name, x.w, x.h, x.patches.size(), L.t("patches"))); }
                return t;
            }
        });
        list.setOnItemClickListener((p, v, i, id) -> { if (!isP) show(texs.get(i)); });
        root.addView(list, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
    }

    void show(TextureX.Tex t) {
        MainActivity c = MainActivity.I;
        int[] px = TextureX.render(t, n -> Res.patch(a, n), pal);
        LinearLayout box = new LinearLayout(c); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), 0);
        if (px.length > 0) {
            ImageView iv = new ImageView(c);
            iv.setImageBitmap(Bitmap.createBitmap(px, t.w, t.h, Bitmap.Config.ARGB_8888));
            iv.setAdjustViewBounds(true); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            box.addView(iv, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(220)));
        }
        StringBuilder sb = new StringBuilder();
        for (TextureX.Patch p : t.patches) sb.append(p.name).append("  (").append(p.x).append(", ").append(p.y).append(")\n");
        TextView tv = Ui.tv(c, sb.toString(), 13, Theme.text); box.addView(tv);
        ScrollView sv = new ScrollView(c); sv.addView(box);
        new AlertDialog.Builder(c).setTitle(String.format(Locale.US, "%s  %dx%d", t.name, t.w, t.h)).setView(sv).setPositiveButton(L.t("ok"), null).show();
    }

    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("export_textures"), L.t("view_hex")}, new Runnable[]{
                () -> { if (!isP) export("TEXTURES.txt", TextureX.toZdoom(texs).getBytes()); },
                () -> MainActivity.I.openHex(a, e)});
    }

    View view() { return root; }
}
