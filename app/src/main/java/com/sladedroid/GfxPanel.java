package com.sladedroid;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.io.ByteArrayOutputStream;
import java.util.Locale;

/** Doom picture / flat / PNG viewer with PLAYPAL selection, PNG import/export and offset editing. */
class GfxPanel extends EntryPanel {
    final int type; byte[] data; byte[] pp; int pi; Gfx.Img img; Bitmap bmp;
    final LinearLayout root; final ZoomView zv; final TextView info;

    GfxPanel(Archive a, Entry en, int type) {
        super(a, en);
        this.type = type; data = en.data(); pp = Res.playpal(a);
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        TextView prev = Ui.ibtn(c, "◀", v -> pal(-1)), next = Ui.ibtn(c, "▶", v -> pal(1)), more = Ui.ibtn(c, "⋮", v -> menu(v));
        if (type == Types.IMAGE) root.addView(Ui.bar(c, en.name, more));
        else root.addView(Ui.bar(c, en.name, prev, next, more));
        zv = new ZoomView(c);
        root.addView(zv, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        info = Ui.tv(c, "", 12, Theme.sub); info.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6)); info.setBackgroundColor(Theme.surface);
        root.addView(info);
        render();
    }

    void pal(int d) {
        int n = Gfx.count(pp);
        pi = ((pi + d) % n + n) % n;
        render();
    }

    void render() {
        try {
            if (type == Types.IMAGE) {
                bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bmp == null) throw new IllegalStateException("decode");
                info.setText(String.format(Locale.US, "%dx%d  %s", bmp.getWidth(), bmp.getHeight(), Fmt.size(data.length)));
            } else {
                int[] pal = Gfx.palette(pp, pi);
                img = type == Types.GFX ? Gfx.decodePic(data, pal) : Gfx.decodeFlat(data, pal);
                if (img == null) throw new IllegalStateException("decode");
                bmp = Bitmap.createBitmap(img.px, img.w, img.h, Bitmap.Config.ARGB_8888);
                info.setText(String.format(Locale.US, "%dx%d  %s%s  %s %d/%d", img.w, img.h,
                        type == Types.GFX ? String.format(Locale.US, "offset (%d,%d)  ", img.ox, img.oy) : "", Fmt.size(data.length),
                        L.t("palette"), pi + 1, Gfx.count(pp)) + (pp == null ? "  (" + L.t("no_palette") + ")" : ""));
            }
            zv.setBitmap(bmp);
        } catch (RuntimeException x) {
            info.setText(L.t("bad_image"));
            zv.setBitmap(null);
        }
    }

    byte[] png() {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bo);
        return bo.toByteArray();
    }

    void importPng() {
        MainActivity.I.pick(false, uris -> {
            try {
                byte[] raw = MainActivity.readUri(uris.get(0));
                if (type == Types.IMAGE) { data = raw; commit(raw); render(); return; }
                Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (b == null) { Ui.toast(L.t("bad_image")); return; }
                int[] pal = Gfx.palette(pp, 0);
                byte[] out;
                if (type == Types.FLAT) {
                    int w = img != null ? img.w : 64, h = img != null ? img.h : 64;
                    if (b.getWidth() != w || b.getHeight() != h) b = Bitmap.createScaledBitmap(b, w, h, true);
                    int[] px = new int[w * h]; b.getPixels(px, 0, w, 0, 0, w, h);
                    out = Gfx.encodeFlat(px, w, h, pal);
                } else {
                    int w = b.getWidth(), h = b.getHeight();
                    int[] px = new int[w * h]; b.getPixels(px, 0, w, 0, 0, w, h);
                    out = Gfx.encodePic(px, w, h, img != null ? img.ox : w / 2, img != null ? img.oy : h, pal);
                }
                data = out; commit(out); render();
            } catch (Exception x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    void offsets() {
        if (type != Types.GFX || img == null) return;
        Ui.form(MainActivity.I, L.t("offsets"), new String[]{"X", "Y"}, new String[]{"" + img.ox, "" + img.oy}, null, 0, (v, f) -> {
            byte[] d = data.clone();
            Bin.p16(d, 4, Ui.num(v[0])); Bin.p16(d, 6, Ui.num(v[1]));
            data = d; commit(d); render();
        });
    }

    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("export_png"), L.t("import_png"), L.t("offsets"), L.t("zoom_fit"), L.t("zoom_100"), L.t("export_raw"), L.t("view_hex")}, new Runnable[]{
                () -> { if (bmp != null) export(e.name + ".png", type == Types.IMAGE ? data : png()); },
                this::importPng, this::offsets, zv::fit, zv::actual,
                () -> export(Fmt.fileName(e, a), data),
                () -> MainActivity.I.openHex(a, e)});
    }

    View view() { return root; }
}
