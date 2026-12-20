package com.sladedroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import com.sladedroid.core.MapData;

/** 2D map view/editor surface: pan, pinch-zoom, select (vertex / line / thing) and drag-move. */
class MapCanvas extends View {
    interface Listener { void onSelect(); void before(); void after(); }

    MapData m; Listener ls;
    float scale = 1, cx, cy;
    int mode = 1, grid = 8, selV = -1, selL = -1, selT = -1;
    boolean move;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final ScaleGestureDetector sg;
    final int slop;
    float downX, downY, lastX, lastY;
    boolean moved, dragging, skip;
    final int[] org = new int[4];
    static final int[] CAT = {0xFF42A5F5, 0xFFE53935, 0xFF66BB6A, 0xFFFFEE58, 0xFF9E9E9E};

    MapCanvas(Context c, MapData m) {
        super(c);
        this.m = m;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float fx = d.getFocusX(), fy = d.getFocusY(), wxp = wx(fx), wyp = wy(fy);
                scale = Math.max(0.01f, Math.min(80f, scale * d.getScaleFactor()));
                cx = wxp - (fx - getWidth() / 2f) / scale;
                cy = wyp - (getHeight() / 2f - fy) / scale;
                invalidate();
                return true;
            }
        });
    }

    float sx(float x) { return (x - cx) * scale + getWidth() / 2f; }
    float sy(float y) { return getHeight() / 2f - (y - cy) * scale; }
    float wx(float x) { return (x - getWidth() / 2f) / scale + cx; }
    float wy(float y) { return cy + (getHeight() / 2f - y) / scale; }

    void fit() {
        int[] b = m.bounds();
        int w = Math.max(getWidth(), 1), h = Math.max(getHeight(), 1);
        float bw = Math.max(b[2] - b[0], 64), bh = Math.max(b[3] - b[1], 64);
        scale = Math.min(w / (bw * 1.1f), h / (bh * 1.1f));
        cx = (b[0] + b[2]) / 2f; cy = (b[1] + b[3]) / 2f;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (ow == 0 && oh == 0) fit(); }

    boolean hasSel() { return selV >= 0 || selL >= 0 || selT >= 0; }
    void clearSel() { selV = selL = selT = -1; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        boolean dk = Theme.dark;
        c.drawColor(dk ? 0xFF11151A : 0xFFF4F4F4);
        float d = Ui.dens;
        int w = getWidth(), h = getHeight();
        p.setStyle(Paint.Style.STROKE);
        if (grid * scale >= 10) {
            p.setStrokeWidth(1); p.setColor(dk ? 0xFF1E252D : 0xFFE0E0E0);
            for (float x = (float) Math.floor(wx(0) / grid) * grid; x <= wx(w); x += grid) c.drawLine(sx(x), 0, sx(x), h, p);
            for (float y = (float) Math.floor(wy(h) / grid) * grid; y <= wy(0); y += grid) c.drawLine(0, sy(y), w, sy(y), p);
        }
        int nv = m.verts.size();
        for (int i = 0; i < m.lines.size(); i++) {
            MapData.L l = m.lines.get(i);
            if (l.v1 < 0 || l.v2 < 0 || l.v1 >= nv || l.v2 >= nv) continue;
            MapData.V a = m.verts.get(l.v1), b = m.verts.get(l.v2);
            boolean two = (l.flags & 4) != 0 || l.back >= 0;
            int col = i == selL ? 0xFFFFC107 : l.special != 0 ? 0xFF42A5F5 : !two ? (dk ? 0xFFE8E8E8 : 0xFF202020) : 0xFF8A8A8A;
            p.setColor(col); p.setStrokeWidth(i == selL ? 4 * d : 1.6f * d);
            c.drawLine(sx(a.x), sy(a.y), sx(b.x), sy(b.y), p);
        }
        p.setStyle(Paint.Style.FILL);
        if (mode == 0 || scale > 0.4f) {
            float r = (mode == 0 ? 3.5f : 2f) * d;
            for (int i = 0; i < nv; i++) {
                MapData.V v = m.verts.get(i);
                p.setColor(i == selV ? 0xFFFFC107 : 0xFF26C6DA);
                c.drawCircle(sx(v.x), sy(v.y), i == selV ? r * 1.8f : r, p);
            }
        }
        if (mode == 2 || scale > 0.12f) {
            for (int i = 0; i < m.things.size(); i++) {
                MapData.T t = m.things.get(i);
                float r = Math.max(3 * d, Math.min(14 * d, 16 * scale)), x = sx(t.x), y = sy(t.y);
                p.setStyle(Paint.Style.FILL); p.setColor(CAT[MapData.thingCat(t.type)]);
                c.drawCircle(x, y, r, p);
                double a = Math.toRadians(t.angle);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * d); p.setColor(dk ? 0xFFFFFFFF : 0xFF000000);
                c.drawLine(x, y, x + (float) Math.cos(a) * r * 1.8f, y - (float) Math.sin(a) * r * 1.8f, p);
                if (i == selT) { p.setColor(0xFFFFC107); p.setStrokeWidth(3 * d); c.drawCircle(x, y, r * 1.5f, p); }
            }
        }
        if (selV >= 0 && selV < nv) {
            p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFC107); p.setStrokeWidth(2 * d);
            c.drawCircle(sx(m.verts.get(selV).x), sy(m.verts.get(selV).y), 9 * d, p);
        }
    }

    static float segDist(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
        float t = l2 == 0 ? 0 : ((px - ax) * dx + (py - ay) * dy) / l2;
        t = Math.max(0, Math.min(1, t));
        return (float) Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }

    void pick(float x, float y) {
        float best = Ui.dp(24);
        selV = selL = selT = -1;
        if (mode == 2) {
            for (int i = 0; i < m.things.size(); i++) {
                MapData.T t = m.things.get(i);
                float dd = (float) Math.hypot(sx(t.x) - x, sy(t.y) - y);
                if (dd < best) { best = dd; selT = i; }
            }
        } else if (mode == 0) {
            for (int i = 0; i < m.verts.size(); i++) {
                MapData.V v = m.verts.get(i);
                float dd = (float) Math.hypot(sx(v.x) - x, sy(v.y) - y);
                if (dd < best) { best = dd; selV = i; }
            }
        } else {
            int nv = m.verts.size();
            for (int i = 0; i < m.lines.size(); i++) {
                MapData.L l = m.lines.get(i);
                if (l.v1 < 0 || l.v2 < 0 || l.v1 >= nv || l.v2 >= nv) continue;
                MapData.V a = m.verts.get(l.v1), b = m.verts.get(l.v2);
                float dd = segDist(x, y, sx(a.x), sy(a.y), sx(b.x), sy(b.y));
                if (dd < best) { best = dd; selL = i; }
            }
        }
        invalidate();
        if (ls != null) ls.onSelect();
    }

    int snap(float v) { return grid > 1 ? Math.round(v / grid) * grid : Math.round(v); }
    static int clamp(int v) { return Math.max(-32768, Math.min(32767, v)); }

    void saveOrg() {
        if (selT >= 0) { org[0] = m.things.get(selT).x; org[1] = m.things.get(selT).y; }
        else if (selV >= 0) { org[0] = m.verts.get(selV).x; org[1] = m.verts.get(selV).y; }
        else if (selL >= 0) {
            MapData.L l = m.lines.get(selL);
            if (l.v1 < m.verts.size() && l.v2 < m.verts.size()) { org[0] = m.verts.get(l.v1).x; org[1] = m.verts.get(l.v1).y; org[2] = m.verts.get(l.v2).x; org[3] = m.verts.get(l.v2).y; }
        }
    }

    void applyDrag(float tx, float ty) {
        float ddx = tx / scale, ddy = -ty / scale;
        if (selT >= 0) { MapData.T t = m.things.get(selT); t.x = clamp(snap(org[0] + ddx)); t.y = clamp(snap(org[1] + ddy)); }
        else if (selV >= 0) { MapData.V v = m.verts.get(selV); v.x = clamp(snap(org[0] + ddx)); v.y = clamp(snap(org[1] + ddy)); }
        else if (selL >= 0) {
            MapData.L l = m.lines.get(selL);
            if (l.v1 >= m.verts.size() || l.v2 >= m.verts.size()) return;
            int sdx = snap(org[0] + ddx) - org[0], sdy = snap(org[1] + ddy) - org[1];
            m.verts.get(l.v1).x = clamp(org[0] + sdx); m.verts.get(l.v1).y = clamp(org[1] + sdy);
            m.verts.get(l.v2).x = clamp(org[2] + sdx); m.verts.get(l.v2).y = clamp(org[3] + sdy);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        sg.onTouchEvent(ev);
        if (sg.isInProgress() || ev.getPointerCount() > 1) { moved = true; skip = true; return true; }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX(); downY = lastY = ev.getY(); moved = false; dragging = false; skip = false;
                break;
            case MotionEvent.ACTION_MOVE: {
                if (skip) { lastX = ev.getX(); lastY = ev.getY(); skip = false; break; }
                float dx = ev.getX() - lastX, dy = ev.getY() - lastY;
                if (!moved && Math.hypot(ev.getX() - downX, ev.getY() - downY) < slop) break;
                if (!moved) {
                    moved = true;
                    if (move && hasSel() && m.editable()) { dragging = true; if (ls != null) ls.before(); saveOrg(); }
                }
                if (dragging) applyDrag(ev.getX() - downX, ev.getY() - downY);
                else { cx -= dx / scale; cy += dy / scale; }
                lastX = ev.getX(); lastY = ev.getY();
                invalidate();
                break;
            }
            case MotionEvent.ACTION_UP:
                if (!moved) pick(ev.getX(), ev.getY());
                if (dragging) { dragging = false; if (ls != null) ls.after(); }
                break;
            default: break;
        }
        return true;
    }
}
