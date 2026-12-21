package com.sladedroid;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import com.sladedroid.core.SpriteTools;

/**
 * Doom graphic canvas (ported from the Sprite Offset app).
 * SPRITE: the image hangs from an origin cross at its (offsetX, offsetY).  HUD: the image is placed on a 320x200
 * screen (left = -offsetX, top = -offsetY) with the status-bar line at y=168.  GRAPHIC: plain centred view, no offsets.
 * One finger edits the offsets (or pans in GRAPHIC), two fingers pinch-zoom and pan the view only.
 */
class OffsetView extends View {
    static final int SPRITE = 0, HUD = 1, GRAPHIC = 2;
    interface OnPair { void on(int x, int y); }
    interface OnTap { void on(float x, float y); }

    Bitmap bmp;
    int mode = SPRITE, ox, oy, zoom = 100, bg = 1;   // bg: 0 black, 1 checker, 2 gray, 3 white
    float panX, panY;
    OnPair onOffsets; Runnable onZoom; OnTap onTap;

    final Paint bmpPaint = new Paint(), fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), border = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    private boolean dragging, multi, hadMulti, suppress, moved;
    private float lx, ly, dragScale = 1, fx, fy, pDist = 1, pMidX, pMidY, pPanX, pPanY;
    private int pZoom = 100;

    OffsetView(Context c) {
        super(c);
        bmpPaint.setFilterBitmap(false); bmpPaint.setAntiAlias(false); bmpPaint.setDither(false);   // nearest neighbour for pixel art
        line.setStrokeWidth(Ui.dp(1.2f));
        border.setStyle(Paint.Style.STROKE); border.setStrokeWidth(Ui.dp(1.2f)); border.setColor(0xDCDCE2EC);
        setClickable(true);
    }

    void setBitmap(Bitmap b) { bmp = b; invalidate(); }
    void setMode(int m) { mode = m; invalidate(); }
    void resetView() { panX = 0; panY = 0; zoom = 100; invalidate(); if (onZoom != null) onZoom.run(); }
    void setZoom(int z) { zoom = Math.max(25, Math.min(4000, z)); invalidate(); if (onZoom != null) onZoom.run(); }

    // ------------------------------------------------------------ geometry
    float baseScale() {
        if (bmp == null) return 1;
        if (mode == HUD) return Math.min(getWidth() * 0.88f / SpriteTools.SCREEN_W, getHeight() * 0.82f / SpriteTools.SCREEN_H);
        float f = mode == GRAPHIC ? 0.82f : 0.76f;
        return Math.min(getWidth() * f / Math.max(1, bmp.getWidth()), getHeight() * f / Math.max(1, bmp.getHeight()));
    }
    float scale() { return baseScale() * zoom / 100f; }

    float frameLeft(float s) { return (getWidth() - SpriteTools.SCREEN_W * s) / 2f + panX; }
    float frameTop(float s) { return (getHeight() - SpriteTools.SCREEN_H * s) / 2f + panY; }

    /** Screen rectangle of the image for the current mode, offsets, zoom and pan. */
    void imageRect(RectF out) {
        float s = scale(), w = bmp.getWidth() * s, h = bmp.getHeight() * s, left, top;
        if (mode == HUD) { left = frameLeft(s) - ox * s; top = frameTop(s) - oy * s; }
        else if (mode == GRAPHIC) { left = getWidth() / 2f + panX - w / 2f; top = getHeight() / 2f + panY - h / 2f; }
        else { left = getWidth() / 2f + panX - ox * s; top = getHeight() / 2f + panY - oy * s; }
        out.set(left, top, left + w, top + h);
    }

    /** ARGB of the image pixel under a view point, or null when the point is outside the image. */
    Integer sample(float x, float y) {
        if (bmp == null) return null;
        imageRect(r);
        if (!r.contains(x, y) || r.width() <= 0 || r.height() <= 0) return null;
        int px = Math.max(0, Math.min(bmp.getWidth() - 1, (int) ((x - r.left) / r.width() * bmp.getWidth())));
        int py = Math.max(0, Math.min(bmp.getHeight() - 1, (int) ((y - r.top) / r.height() * bmp.getHeight())));
        return bmp.getPixel(px, py);
    }

    // ------------------------------------------------------------ drawing
    void drawBackground(Canvas c) {
        switch (bg) {
            case 0: c.drawColor(Color.BLACK); break;
            case 2: c.drawColor(Color.GRAY); break;
            case 3: c.drawColor(Color.WHITE); break;
            default: {
                c.drawColor(0xFF414856);
                fill.setStyle(Paint.Style.FILL); fill.setColor(0xFF58606F);
                float cell = Ui.dp(18);
                int row = 0;
                for (float y = 0; y < getHeight(); y += cell, row++) {
                    int col = 0;
                    for (float x = 0; x < getWidth(); x += cell, col++) if ((row + col) % 2 == 0) c.drawRect(x, y, x + cell, y + cell, fill);
                }
            }
        }
    }

    @Override protected void onDraw(Canvas c) {
        drawBackground(c);
        if (bmp == null) return;
        line.setColor(bg >= 2 ? 0xAA1E2631 : 0xB4DCE2EC);
        float s = scale();
        if (mode == HUD) {
            float fl = frameLeft(s), ft = frameTop(s);
            c.drawRect(fl, ft, fl + SpriteTools.SCREEN_W * s, ft + SpriteTools.SCREEN_H * s, border);   // guide only: sprite is not clipped
            imageRect(r);
            c.drawBitmap(bmp, null, r, bmpPaint);
            float cx = fl + SpriteTools.CENTER_X * s, sy = ft + SpriteTools.STATUS_BAR_Y * s;
            c.drawLine(0, sy, getWidth(), sy, line);
            c.drawLine(cx, 0, cx, getHeight(), line);
            fill.setStyle(Paint.Style.FILL); fill.setColor(0xFFFFBE46);
            c.drawCircle(cx, sy, Ui.dp(3.5f), fill);
        } else {
            imageRect(r);
            c.drawBitmap(bmp, null, r, bmpPaint);
            float ax = getWidth() / 2f + panX, ay = getHeight() / 2f + panY;
            c.drawLine(0, ay, getWidth(), ay, line);
            c.drawLine(ax, 0, ax, getHeight(), line);
            if (mode == SPRITE) { fill.setStyle(Paint.Style.FILL); fill.setColor(0xFFFFBE46); c.drawCircle(ax, ay, Ui.dp(3.5f), fill); }
        }
    }

    // ------------------------------------------------------------ touch
    private static float dist(MotionEvent e) { float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1); return Math.max(1f, (float) Math.sqrt(dx * dx + dy * dy)); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (bmp == null) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true; multi = false; hadMulti = false; suppress = false; moved = false;
                lx = e.getX(); ly = e.getY(); dragScale = Math.max(scale(), 0.0001f); fx = 0; fy = 0;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() >= 2) {
                    multi = true; hadMulti = true; dragging = false;
                    pDist = dist(e); pZoom = zoom;
                    pMidX = (e.getX(0) + e.getX(1)) / 2f; pMidY = (e.getY(0) + e.getY(1)) / 2f; pPanX = panX; pPanY = panY;
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (multi && e.getPointerCount() >= 2) {
                    int nz = Math.max(25, Math.min(4000, Math.round(pZoom * dist(e) / pDist)));
                    zoom = nz;
                    float k = (float) nz / pZoom, cx = getWidth() / 2f, cy = getHeight() / 2f;
                    float mx = (e.getX(0) + e.getX(1)) / 2f, my = (e.getY(0) + e.getY(1)) / 2f;
                    panX = mx - cx - (pMidX - cx - pPanX) * k;      // keep the content under the fingers anchored
                    panY = my - cy - (pMidY - cy - pPanY) * k;
                    moved = true;
                    if (onZoom != null) onZoom.run();
                    invalidate();
                    return true;
                }
                if (suppress || !dragging) return true;
                float dx = lx - e.getX(), dy = ly - e.getY();
                if (Math.abs(dx) > 0.5f || Math.abs(dy) > 0.5f) moved = true;
                if (mode == GRAPHIC) { panX -= dx; panY -= dy; }
                else {
                    fx += dx / dragScale; fy += dy / dragScale;
                    int wx = Math.round(fx), wy = Math.round(fy);
                    if (wx != 0) { ox += wx; fx -= wx; }
                    if (wy != 0) { oy += wy; fy -= wy; }
                    if (onOffsets != null) onOffsets.on(ox, oy);
                }
                lx = e.getX(); ly = e.getY();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (multi) { multi = false; suppress = true; dragging = false; }
                return true;
            case MotionEvent.ACTION_UP: {
                boolean tap = !moved && !hadMulti;
                dragging = false; multi = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (tap && onTap != null) onTap.on(e.getX(), e.getY());
                performClick();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                dragging = false; multi = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default: return true;
        }
    }

    @Override public boolean performClick() { return super.performClick(); }
}
