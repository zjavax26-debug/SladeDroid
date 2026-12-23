package com.sladedroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A single toolbar icon (see Icons). */
class IconView extends View {
    int id, color;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    IconView(Context c, int id, int color) { super(c); this.id = id; this.color = color; }

    void setIcon(int id) { if (this.id != id) { this.id = id; invalidate(); } }
    void setColor(int color) { this.color = color; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        p.setColor(color);
        p.setAlpha(isEnabled() ? 255 : 90);
        Icons.draw(c, id, getWidth() / 2f, getHeight() / 2f, Ui.dp(24), p);
    }
}
