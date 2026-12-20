package com.sladedroid;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Pan / pinch-zoom bitmap viewer with checkerboard background. */
class ZoomView extends View {
    Bitmap bmp;
    final Matrix m = new Matrix();
    final Paint p = new Paint(), cp = new Paint();
    final RectF rect = new RectF();
    final ScaleGestureDetector sg;
    float lx, ly; boolean skip;

    ZoomView(Context c) {
        super(c);
        p.setFilterBitmap(false);
        Bitmap ck = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        Canvas cc = new Canvas(ck);
        cc.drawColor(0xFF4A4A4A);
        Paint q = new Paint(); q.setColor(0xFF606060);
        cc.drawRect(0, 0, 8, 8, q); cc.drawRect(8, 8, 16, 16, q);
        cp.setShader(new BitmapShader(ck, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                m.postScale(d.getScaleFactor(), d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                invalidate();
                return true;
            }
        });
    }

    void setBitmap(Bitmap b) { bmp = b; fit(); }

    void fit() {
        if (bmp == null || getWidth() == 0) { invalidate(); return; }
        float s = Math.min((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
        if (s > 1) s = (float) Math.floor(s);
        m.reset(); m.postScale(s, s);
        m.postTranslate((getWidth() - bmp.getWidth() * s) / 2f, (getHeight() - bmp.getHeight() * s) / 2f);
        invalidate();
    }

    void actual() {
        if (bmp == null) return;
        m.reset();
        m.postTranslate((getWidth() - bmp.getWidth()) / 2f, (getHeight() - bmp.getHeight()) / 2f);
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { fit(); }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(0xFF2B2B2B);
        if (bmp == null) return;
        rect.set(0, 0, bmp.getWidth(), bmp.getHeight());
        m.mapRect(rect);
        c.drawRect(rect, cp);
        c.drawBitmap(bmp, m, p);
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        sg.onTouchEvent(ev);
        if (ev.getPointerCount() > 1 || sg.isInProgress()) { skip = true; return true; }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: lx = ev.getX(); ly = ev.getY(); skip = false; break;
            case MotionEvent.ACTION_MOVE:
                if (skip) { lx = ev.getX(); ly = ev.getY(); skip = false; break; }
                m.postTranslate(ev.getX() - lx, ev.getY() - ly);
                lx = ev.getX(); ly = ev.getY();
                invalidate();
                break;
            default: break;
        }
        return true;
    }
}
