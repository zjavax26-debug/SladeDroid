package com.sladedroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Folder / typed-file icon drawn in code (no image assets). */
class FileIcon extends View {
    boolean folder; String label = ""; int color = 0xFF607D8B;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    FileIcon(Context c) { super(c); }

    void set(boolean folder, String label, int color) { this.folder = folder; this.label = label; this.color = color; invalidate(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(Ui.dp(40), Ui.dp(40)); }

    @Override protected void onDraw(Canvas c) {
        float s = Ui.dp(40);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        if (folder) {
            r.set(s * .08f, s * .18f, s * .45f, s * .42f); c.drawRoundRect(r, s * .06f, s * .06f, p);
            r.set(s * .08f, s * .28f, s * .92f, s * .80f); c.drawRoundRect(r, s * .08f, s * .08f, p);
            p.setColor(0x33FFFFFF); r.set(s * .08f, s * .28f, s * .92f, s * .40f); c.drawRoundRect(r, s * .06f, s * .06f, p);
        } else {
            r.set(s * .14f, s * .06f, s * .86f, s * .94f); c.drawRoundRect(r, s * .10f, s * .10f, p);
            p.setColor(0xFFFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
            p.setTextSize(label.length() > 3 ? s * .20f : s * .26f);
            c.drawText(label, s / 2, s * .58f, p);
            p.setFakeBoldText(false);
        }
    }
}
