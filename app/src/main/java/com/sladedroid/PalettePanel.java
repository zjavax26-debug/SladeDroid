package com.sladedroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.util.Locale;

/** PLAYPAL viewer: 16x16 swatches, 14 palettes. */
class PalettePanel extends EntryPanel {
    final byte[] d; int pi; int[] pal; int sel = -1;
    final LinearLayout root; final Grid grid; final TextView info;

    class Grid extends View {
        final Paint p = new Paint();
        Grid(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()) / 16f;
            for (int i = 0; i < 256; i++) {
                p.setColor(pal[i]);
                float x = (i % 16) * s, y = (i / 16) * s;
                c.drawRect(x, y, x + s - 1, y + s - 1, p);
                if (i == sel) { p.setColor(0xFFFFFFFF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); c.drawRect(x + 2, y + 2, x + s - 3, y + s - 3, p); p.setStyle(Paint.Style.FILL); }
            }
        }
        @Override public boolean onTouchEvent(MotionEvent ev) {
            float s = Math.min(getWidth(), getHeight()) / 16f;
            int x = (int) (ev.getX() / s), y = (int) (ev.getY() / s);
            if (x >= 0 && x < 16 && y >= 0 && y < 16) { sel = y * 16 + x; upd(); }
            return true;
        }
    }

    PalettePanel(Archive a, Entry en) {
        super(a, en);
        d = en.data(); pal = Gfx.palette(d, 0);
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        root.addView(Ui.bar(c, en.name, Ui.ibtn(c, "◀", v -> go(-1)), Ui.ibtn(c, "▶", v -> go(1))));
        grid = new Grid(c);
        root.addView(grid, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        info = Ui.tv(c, "", 13, Theme.sub); info.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8)); info.setBackgroundColor(Theme.surface);
        root.addView(info);
        upd();
    }

    void go(int dd) { int n = Gfx.count(d); pi = ((pi + dd) % n + n) % n; pal = Gfx.palette(d, pi); upd(); }

    void upd() {
        String s = L.t("palette") + " " + (pi + 1) + "/" + Gfx.count(d);
        if (sel >= 0) s += String.format(Locale.US, "   #%d  RGB(%d,%d,%d)  #%06X", sel, (pal[sel] >> 16) & 255, (pal[sel] >> 8) & 255, pal[sel] & 255, pal[sel] & 0xFFFFFF);
        info.setText(s);
        grid.invalidate();
    }

    View view() { return root; }
}
