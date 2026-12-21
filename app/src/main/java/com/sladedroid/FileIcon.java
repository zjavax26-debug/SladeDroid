package com.sladedroid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Folder / typed-file icon drawn in code (no image assets). */
class FileIcon extends View {
    boolean folder; String label = ""; int color = 0xFF607D8B; int sizeDp = 40; Bitmap thumb; String tag;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    FileIcon(Context c) { super(c); }

    void set(boolean folder, String label, int color) { this.folder = folder; this.label = label; this.color = color; thumb = null; invalidate(); }
    void setThumb(Bitmap b) { thumb = b; invalidate(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(Ui.dp(sizeDp), Ui.dp(sizeDp)); }

    @Override protected void onDraw(Canvas c) {
        float s = Ui.dp(sizeDp);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        if (thumb != null && !folder) {
            p.setColor(0x33808080); r.set(s * .04f, s * .04f, s * .96f, s * .96f); c.drawRoundRect(r, s * .10f, s * .10f, p);
            float k = Math.min(s * .90f / thumb.getWidth(), s * .90f / thumb.getHeight()), w = thumb.getWidth() * k, h = thumb.getHeight() * k;
            r.set((s - w) / 2, (s - h) / 2, (s + w) / 2, (s + h) / 2);
            Paint bp = new Paint(); bp.setFilterBitmap(k < 1f);
            c.drawBitmap(thumb, null, r, bp);
            return;
        }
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
