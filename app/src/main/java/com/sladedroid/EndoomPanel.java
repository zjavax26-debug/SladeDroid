package com.sladedroid;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.io.ByteArrayOutputStream;

/** ENDOOM viewer: the 80x25 VGA text screen shown when Doom quits (CP437 glyphs, 16 colours, blinking). */
class EndoomPanel extends EntryPanel {
    final LinearLayout root; final EndoomView v;

    EndoomPanel(Archive a, Entry en) {
        super(a, en);
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        TextView more = Ui.ibtn(c, "⋮", x -> menu(x));
        root.addView(Ui.bar(c, en.name, more));
        v = new EndoomView(c, en.data());
        root.addView(v, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        if (!Endoom.valid(en.data())) Ui.toast(L.t("bad_image"));
    }

    View view() { return root; }
    void onShow() { v.invalidate(); }

    void menu(View x) {
        MainActivity c = MainActivity.I;
        Ui.menu(c, x, new String[]{L.t("copy_text"), L.t("export_png"), L.t("export_raw"), L.t("view_hex")}, new Runnable[]{
                () -> {
                    ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null && Endoom.valid(e.data())) { cm.setPrimaryClip(ClipData.newPlainText("ENDOOM", Endoom.text(e.data()))); Ui.toast(L.t("copied_text")); }
                },
                () -> {
                    Bitmap b = Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888);
                    v.draw(new Canvas(b), 0, 0, 8f, true);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    b.compress(Bitmap.CompressFormat.PNG, 100, bo);
                    export(e.name + ".png", bo.toByteArray());
                },
                () -> export(Fmt.fileName(e, a), e.data()),
                () -> c.openHex(a, e)});
    }

    static class EndoomView extends View {
        final byte[] d; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), f = new Paint();
        boolean blinkOn = true, hasBlink;
        final Runnable tick = new Runnable() { public void run() { blinkOn = !blinkOn; invalidate(); postDelayed(this, 530); } };

        EndoomView(Context c, byte[] d) {
            super(c);
            this.d = d;
            p.setTypeface(Typeface.MONOSPACE); p.setTextAlign(Paint.Align.CENTER);
            if (Endoom.valid(d)) for (int i = 0; i < Endoom.COLS * Endoom.ROWS; i++) if (Endoom.blink(d, i)) { hasBlink = true; break; }
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if (hasBlink) postDelayed(tick, 530); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(0xFF000000);
            if (!Endoom.valid(d)) return;
            float cw = Math.min(getWidth() / (float) Endoom.COLS, getHeight() / (Endoom.ROWS * 2f));
            draw(c, (getWidth() - cw * Endoom.COLS) / 2f, (getHeight() - cw * 2 * Endoom.ROWS) / 2f, cw, blinkOn);
        }

        /** Draws the screen with 8:16 cells; cw = cell width in pixels. Block / shade glyphs are drawn as rectangles. */
        void draw(Canvas c, float x0, float y0, float cw, boolean blinkVisible) {
            if (!Endoom.valid(d)) return;
            float ch = cw * 2;
            p.setTextSize(ch * 0.82f);
            for (int r = 0; r < Endoom.ROWS; r++) for (int col = 0; col < Endoom.COLS; col++) {
                int i = r * Endoom.COLS + col;
                float l = x0 + col * cw, t = y0 + r * ch;
                int bg = Endoom.VGA[Endoom.bg(d, i)], fg = Endoom.VGA[Endoom.fg(d, i)], code = d[i * 2] & 0xff;
                f.setColor(bg);
                c.drawRect(l, t, l + cw + 0.5f, t + ch + 0.5f, f);
                if (Endoom.blink(d, i) && !blinkVisible) continue;
                if (code == 0 || code == 0x20 || code == 0xFF) continue;
                f.setColor(fg);
                switch (code) {
                    case 0xDB: c.drawRect(l, t, l + cw + 0.5f, t + ch + 0.5f, f); break;
                    case 0xDC: c.drawRect(l, t + ch / 2, l + cw + 0.5f, t + ch + 0.5f, f); break;
                    case 0xDF: c.drawRect(l, t, l + cw + 0.5f, t + ch / 2 + 0.5f, f); break;
                    case 0xDD: c.drawRect(l, t, l + cw / 2 + 0.5f, t + ch + 0.5f, f); break;
                    case 0xDE: c.drawRect(l + cw / 2, t, l + cw + 0.5f, t + ch + 0.5f, f); break;
                    case 0xB0: case 0xB1: case 0xB2: {
                        int a = code == 0xB0 ? 64 : code == 0xB1 ? 128 : 192;
                        f.setColor(blend(bg, fg, a));
                        c.drawRect(l, t, l + cw + 0.5f, t + ch + 0.5f, f);
                        break;
                    }
                    default:
                        p.setColor(fg);
                        c.drawText(String.valueOf(Endoom.CP437.charAt(code)), l + cw / 2, t + ch * 0.78f, p);
                }
            }
        }

        static int blend(int a, int b, int k) {
            int r = (((a >> 16) & 255) * (255 - k) + ((b >> 16) & 255) * k) / 255, g = (((a >> 8) & 255) * (255 - k) + ((b >> 8) & 255) * k) / 255, bl = ((a & 255) * (255 - k) + (b & 255) * k) / 255;
            return 0xFF000000 | (r << 16) | (g << 8) | bl;
        }
    }
}
