package com.sladedroid;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Toolbar icons drawn with a few lines of Canvas code (no image assets, no icon font). */
final class Icons {
    private Icons() {}
    static final int SEARCH = 0, LIST = 1, GRID = 2, PLUS = 3, REFRESH = 4, HISTORY = 5, SELECT = 6, SORT = 7, EYE = 8, UP = 9, CLOSE = 10,
            FILTER = 11, HANDLE = 12, SAVE = 13, UNDO = 14, REDO = 15, IMPORT = 16, ENTER = 17, TREE = 18, HOME = 19, INFO = 20, MENU = 21,
            CHECK = 22, STOP = 23, CODE = 24, HASH = 25;

    static final RectF R = new RectF();
    static final Path P = new Path();

    /** Draws icon id centred at (cx, cy) inside a size x size box using the colour already set on p. */
    static void draw(Canvas c, int id, float cx, float cy, float size, Paint p) {
        float u = size / 24f;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.1f * u); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        p.setPathEffect(null);
        switch (id) {
            case SEARCH:
                c.drawCircle(cx - 2 * u, cy - 2 * u, 6.5f * u, p);
                line(c, p, cx, cy, u, 2.7f, 2.7f, 9, 9);
                break;
            case LIST:
                for (int k = -1; k <= 1; k++) {
                    float y = k * 6.5f;
                    rect(c, p, cx, cy, u, -9, y - 1.9f, -4.5f, y + 1.9f);
                    line(c, p, cx, cy, u, -1.5f, y, 9, y);
                }
                break;
            case GRID:
                rect(c, p, cx, cy, u, -9, -9, -1.5f, -1.5f); rect(c, p, cx, cy, u, 1.5f, -9, 9, -1.5f);
                rect(c, p, cx, cy, u, -9, 1.5f, -1.5f, 9); rect(c, p, cx, cy, u, 1.5f, 1.5f, 9, 9);
                break;
            case PLUS:
                line(c, p, cx, cy, u, -8, 0, 8, 0); line(c, p, cx, cy, u, 0, -8, 0, 8);
                break;
            case REFRESH:
                R.set(cx - 7 * u, cy - 7 * u, cx + 7 * u, cy + 7 * u);
                c.drawArc(R, 50, 280, false, p);
                head(c, p, cx, cy, 7 * u, 330, 1, u);
                break;
            case HISTORY:
                c.drawCircle(cx, cy, 8.5f * u, p);
                line(c, p, cx, cy, u, 0, 0, 0, -4.5f); line(c, p, cx, cy, u, 0, 0, 3.5f, 2.2f);
                break;
            case SELECT:
                p.setPathEffect(new DashPathEffect(new float[]{3.2f * u, 2.8f * u}, 0));
                c.drawRect(cx - 8.5f * u, cy - 8.5f * u, cx + 8.5f * u, cy + 8.5f * u, p);
                p.setPathEffect(null);
                rect(c, p, cx, cy, u, -4, -4, 4, 4);
                break;
            case SORT:
                line(c, p, cx, cy, u, -9, -6, 9, -6); line(c, p, cx, cy, u, -9, 0, 4, 0); line(c, p, cx, cy, u, -9, 6, -1, 6);
                break;
            case EYE:
                R.set(cx - 10 * u, cy - 5.5f * u, cx + 10 * u, cy + 5.5f * u);
                c.drawOval(R, p);
                p.setStyle(Paint.Style.FILL); c.drawCircle(cx, cy, 3 * u, p);
                break;
            case UP:
                line(c, p, cx, cy, u, 0, 8, 0, -8); line(c, p, cx, cy, u, -6, -2, 0, -8); line(c, p, cx, cy, u, 6, -2, 0, -8);
                break;
            case CLOSE:
                line(c, p, cx, cy, u, -6, -6, 6, 6); line(c, p, cx, cy, u, -6, 6, 6, -6);
                break;
            case FILTER:
                P.reset();
                P.moveTo(cx - 9 * u, cy - 7 * u); P.lineTo(cx + 9 * u, cy - 7 * u); P.lineTo(cx + 2.5f * u, cy + 1 * u);
                P.lineTo(cx + 2.5f * u, cy + 8 * u); P.lineTo(cx - 2.5f * u, cy + 5.5f * u); P.lineTo(cx - 2.5f * u, cy + 1 * u); P.close();
                c.drawPath(P, p);
                break;
            case HANDLE:
                line(c, p, cx, cy, u, -8, -2.5f, 8, -2.5f); line(c, p, cx, cy, u, -8, 2.5f, 8, 2.5f);
                break;
            case SAVE:
                P.reset();
                P.moveTo(cx - 8 * u, cy - 8 * u); P.lineTo(cx + 5 * u, cy - 8 * u); P.lineTo(cx + 8 * u, cy - 5 * u);
                P.lineTo(cx + 8 * u, cy + 8 * u); P.lineTo(cx - 8 * u, cy + 8 * u); P.close();
                c.drawPath(P, p);
                c.drawRect(cx - 4.5f * u, cy - 8 * u, cx + 3 * u, cy - 3 * u, p);
                c.drawRect(cx - 5 * u, cy + 1.5f * u, cx + 5 * u, cy + 8 * u, p);
                break;
            case UNDO: arrowCurve(c, p, cx, cy, u); break;
            case REDO:
                c.save(); c.scale(-1, 1, cx, cy); arrowCurve(c, p, cx, cy, u); c.restore();
                break;
            case IMPORT:
                line(c, p, cx, cy, u, 0, -8, 0, 3); line(c, p, cx, cy, u, -5, -2, 0, 3); line(c, p, cx, cy, u, 5, -2, 0, 3);
                P.reset();
                P.moveTo(cx - 8 * u, cy + 3 * u); P.lineTo(cx - 8 * u, cy + 8 * u); P.lineTo(cx + 8 * u, cy + 8 * u); P.lineTo(cx + 8 * u, cy + 3 * u);
                c.drawPath(P, p);
                break;
            case ENTER:
                P.reset();
                P.moveTo(cx + 8 * u, cy - 7 * u); P.lineTo(cx + 8 * u, cy + 1 * u); P.lineTo(cx - 6 * u, cy + 1 * u);
                c.drawPath(P, p);
                line(c, p, cx, cy, u, -6, 1, -1, -4); line(c, p, cx, cy, u, -6, 1, -1, 6);
                break;
            case TREE:
                line(c, p, cx, cy, u, -8, -8, -8, 6); line(c, p, cx, cy, u, -8, -3, -2, -3); line(c, p, cx, cy, u, -8, 6, -2, 6);
                rect(c, p, cx, cy, u, 0, -5.5f, 8.5f, -0.5f); rect(c, p, cx, cy, u, 0, 3.5f, 8.5f, 8.5f);
                break;
            case HOME:
                line(c, p, cx, cy, u, -9.5f, 0, 0, -8.5f); line(c, p, cx, cy, u, 9.5f, 0, 0, -8.5f);
                P.reset();
                P.moveTo(cx - 6 * u, cy - 2.5f * u); P.lineTo(cx - 6 * u, cy + 8 * u); P.lineTo(cx + 6 * u, cy + 8 * u); P.lineTo(cx + 6 * u, cy - 2.5f * u);
                c.drawPath(P, p);
                break;
            case INFO:
                c.drawCircle(cx, cy, 9 * u, p);
                line(c, p, cx, cy, u, 0, -1, 0, 5.5f);
                p.setStyle(Paint.Style.FILL); c.drawCircle(cx, cy - 4.8f * u, 1.3f * u, p);
                break;
            case MENU:
                line(c, p, cx, cy, u, -8, -6, 8, -6); line(c, p, cx, cy, u, -8, 0, 8, 0); line(c, p, cx, cy, u, -8, 6, 8, 6);
                break;
            case CHECK:
                line(c, p, cx, cy, u, -7, 0, -2, 5); line(c, p, cx, cy, u, -2, 5, 7, -5);
                break;
            case STOP:
                p.setStyle(Paint.Style.FILL);
                R.set(cx - 6.5f * u, cy - 6.5f * u, cx + 6.5f * u, cy + 6.5f * u);
                c.drawRoundRect(R, 2 * u, 2 * u, p);
                break;
            case CODE:
                line(c, p, cx, cy, u, -4, -6, -10, 0); line(c, p, cx, cy, u, -10, 0, -4, 6);
                line(c, p, cx, cy, u, 4, -6, 10, 0); line(c, p, cx, cy, u, 10, 0, 4, 6);
                break;
            case HASH:
                line(c, p, cx, cy, u, -2.5f, -8, -4.5f, 8); line(c, p, cx, cy, u, 4.5f, -8, 2.5f, 8);
                line(c, p, cx, cy, u, -8, -3, 8, -3); line(c, p, cx, cy, u, -8, 3, 8, 3);
                break;
            default: break;
        }
        p.setStyle(Paint.Style.FILL);
    }

    static void line(Canvas c, Paint p, float cx, float cy, float u, float x1, float y1, float x2, float y2) {
        c.drawLine(cx + x1 * u, cy + y1 * u, cx + x2 * u, cy + y2 * u, p);
    }

    static void rect(Canvas c, Paint p, float cx, float cy, float u, float x1, float y1, float x2, float y2) {
        Paint.Style old = p.getStyle();
        p.setStyle(Paint.Style.FILL);
        c.drawRect(cx + x1 * u, cy + y1 * u, cx + x2 * u, cy + y2 * u, p);
        p.setStyle(old);
    }

    /** Undo-style arc with an arrow head at its start (clockwise arc end is hidden under the stroke). */
    static void arrowCurve(Canvas c, Paint p, float cx, float cy, float u) {
        float ax = cx + 1 * u, ay = cy + 1.5f * u;
        R.set(ax - 6.5f * u, ay - 6.5f * u, ax + 6.5f * u, ay + 6.5f * u);
        c.drawArc(R, 200, 250, false, p);
        head(c, p, ax, ay, 6.5f * u, 200, -1, u);
    }

    /** Filled arrow head on a circle of radius r at angle deg; dir = +1 clockwise travel, -1 counter-clockwise. */
    static void head(Canvas c, Paint p, float ax, float ay, float r, float deg, int dir, float u) {
        double a = Math.toRadians(deg);
        float px = ax + (float) Math.cos(a) * r, py = ay + (float) Math.sin(a) * r;
        float tx = dir * -(float) Math.sin(a), ty = dir * (float) Math.cos(a), nx = -ty, ny = tx;
        P.reset();
        P.moveTo(px + tx * 4.5f * u, py + ty * 4.5f * u);
        P.lineTo(px + nx * 3.6f * u, py + ny * 3.6f * u);
        P.lineTo(px - nx * 3.6f * u, py - ny * 3.6f * u);
        P.close();
        Paint.Style old = p.getStyle();
        p.setStyle(Paint.Style.FILL);
        c.drawPath(P, p);
        p.setStyle(old);
    }
}
