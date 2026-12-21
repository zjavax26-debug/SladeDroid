package com.sladedroid;

import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Sprite viewer: every frame and rotation of one Doom sprite (TROOA1, TROOA2A8 mirrored pairs...) in a compass layout,
 * aligned on their origin points, plus a frame animation. Tap a rotation, then "Edit" to open it in the offset editor.
 */
class SpritePanel extends Panel {
    static final Pattern NAME = Pattern.compile("^[A-Z0-9\\[\\]\\\\^_]{4}[A-Z\\[\\\\\\]][0-8]([A-Z\\[\\\\\\]][0-8])?$");

    static final int[][] POS = {{1, 1}, {1, 0}, {2, 0}, {2, 1}, {2, 2}, {1, 2}, {0, 2}, {0, 1}, {0, 0}};   // rotation -> (col,row) of the compass

    static boolean isSpriteName(String n) { return NAME.matcher(n.toUpperCase(Locale.ROOT)).matches(); }

    static final class Rot { Entry e; boolean mirror; Rot(Entry e, boolean m) { this.e = e; mirror = m; } }
    static final class Spr { Bitmap bmp; int ox, oy; }

    final MainActivity c = MainActivity.I;
    final Archive a; final String base; final int[] pal;
    final TreeMap<Character, Rot[]> frames = new TreeMap<>();
    final HashMap<Entry, Spr> cache = new HashMap<>();
    final Handler h = new Handler(Looper.getMainLooper());
    final LinearLayout root, frameBar;
    final RotView rv;
    final TextView animBtn, info;
    char frame; int selRot = 1; boolean anim; int animIdx;
    final Runnable tick = new Runnable() { public void run() { stepAnim(); h.postDelayed(this, 150); } };

    SpritePanel(Archive a, Entry en) {
        this.a = a; title = en.name.substring(0, 4).toUpperCase(Locale.ROOT); base = title;
        pal = Gfx.palette(Res.playpal(a), 0);
        for (Entry x : a.entries) {
            String n = x.name.toUpperCase(Locale.ROOT);
            if (!n.startsWith(base) || !NAME.matcher(n).matches() || x.type == Types.FLAT) continue;
            put(n.charAt(4), n.charAt(5) - '0', new Rot(x, false));
            if (n.length() == 8) put(n.charAt(6), n.charAt(7) - '0', new Rot(x, true));
        }
        char want = en.name.length() > 4 ? Character.toUpperCase(en.name.charAt(4)) : 'A';
        frame = frames.containsKey(want) ? want : (frames.isEmpty() ? 'A' : frames.firstKey());
        int r = en.name.length() > 5 ? en.name.charAt(5) - '0' : 1;
        selRot = r >= 0 && r <= 8 ? r : 1;

        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        root.addView(Ui.bar(c, title + " (" + frames.size() + ")"));
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false); hs.setBackgroundColor(Theme.surface);
        frameBar = new LinearLayout(c); frameBar.setGravity(Gravity.CENTER_VERTICAL); hs.addView(frameBar);
        root.addView(hs, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(44)));
        rv = new RotView();
        root.addView(rv, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        info = Ui.tv(c, "", 12, Theme.sub); info.setPadding(Ui.dp(12), Ui.dp(5), Ui.dp(12), Ui.dp(5)); info.setBackgroundColor(Theme.surface);
        root.addView(info);
        LinearLayout bot = new LinearLayout(c); bot.setBackgroundColor(Theme.bar); bot.setGravity(Gravity.CENTER_VERTICAL);
        animBtn = Ui.btn(c, "▶ " + L.t("animate"), v -> toggleAnim());
        animBtn.setTextColor(Theme.barText);
        TextView edit = Ui.btn(c, L.t("edit"), v -> editSel()); edit.setTextColor(Theme.barText);
        bot.addView(animBtn); bot.addView(edit);
        root.addView(bot, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(46)));
        buildFrames();
        refresh();
    }

    void put(char f, int rot, Rot r) {
        if (rot < 0 || rot > 8) return;
        Rot[] arr = frames.get(f);
        if (arr == null) { arr = new Rot[9]; frames.put(f, arr); }
        arr[rot] = r;
    }

    void buildFrames() {
        frameBar.removeAllViews();
        for (char f : frames.keySet()) {
            TextView t = Ui.btn(c, String.valueOf(f), v -> { frame = f; stopAnim(); buildFrames(); refresh(); });
            t.setTextColor(f == frame ? Theme.accent : Theme.text);
            if (f == frame) t.setTypeface(null, Typeface.BOLD);
            frameBar.addView(t);
        }
    }

    Spr load(Entry e) {
        if (cache.containsKey(e)) return cache.get(e);
        Spr s = null;
        try {
            byte[] d = e.data();
            if (Png.isPng(d)) {
                Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length);
                if (b != null) { s = new Spr(); s.bmp = b; int[] g = Png.readOffsets(d); s.ox = g != null ? g[0] : 0; s.oy = g != null ? g[1] : 0; }
            } else {
                Gfx.Img im = Gfx.decodePic(d, pal);
                if (im != null) { s = new Spr(); s.bmp = Bitmap.createBitmap(im.px, im.w, im.h, Bitmap.Config.ARGB_8888); s.ox = im.ox; s.oy = im.oy; }
            }
        } catch (RuntimeException ignored) { }
        cache.put(e, s);
        return s;
    }

    Rot cur() { Rot[] r = frames.get(frame); return r == null ? null : r[selRot]; }

    void refresh() {
        Rot[] r = frames.get(frame);
        rv.cells = new Spr[9]; rv.mirror = new boolean[9]; rv.names = new String[9];
        if (r != null) for (int i = 0; i < 9; i++) if (r[i] != null) {
            rv.cells[i] = load(r[i].e); rv.mirror[i] = r[i].mirror; rv.names[i] = r[i].e.name;
        }
        rv.single = null; rv.sel = selRot;
        rv.computeBounds();
        Rot s = cur();
        info.setText(s == null ? base + frame + selRot : s.e.name + (s.mirror ? " (⇄)" : "") + (rv.cells[selRot] != null ? " · " + rv.cells[selRot].bmp.getWidth() + "×" + rv.cells[selRot].bmp.getHeight() + " · x" + rv.cells[selRot].ox + "/y" + rv.cells[selRot].oy : ""));
        rv.invalidate();
    }

    void toggleAnim() { if (anim) stopAnim(); else startAnim(); }

    void startAnim() {
        anim = true; animIdx = 0; animBtn.setText("■ " + L.t("stop"));
        // bounds over every frame of the selected rotation so the sprite does not jump around
        rv.animBounds.clear();
        for (Rot[] r : frames.values()) { Rot x = r[selRot] != null ? r[selRot] : r[0]; if (x != null) { Spr s = load(x.e); if (s != null) rv.animBounds.add(s); } }
        h.removeCallbacks(tick); h.post(tick);
    }

    void stopAnim() { anim = false; h.removeCallbacks(tick); animBtn.setText("▶ " + L.t("animate")); rv.single = null; rv.invalidate(); }

    void stepAnim() {
        ArrayList<Rot> seq = new ArrayList<>();
        for (Rot[] r : frames.values()) { Rot x = r[selRot] != null ? r[selRot] : r[0]; if (x != null) seq.add(x); }
        if (seq.isEmpty()) { stopAnim(); return; }
        Rot x = seq.get(animIdx++ % seq.size());
        rv.single = load(x.e); rv.singleMirror = x.mirror;
        info.setText(x.e.name);
        rv.invalidate();
    }

    void editSel() {
        Rot r = cur();
        if (r == null) { Ui.toast(L.t("no_rotation")); return; }
        c.openEntry(a, r.e);
    }

    View view() { return root; }
    void onHide() { h.removeCallbacks(tick); }
    void onShow() { if (anim) { h.removeCallbacks(tick); h.post(tick); } }
    void close() { h.removeCallbacks(tick); }

    /** Compass of the 8 rotations (1 front, clockwise from the top) around rotation 0; or one big frame while animating. */
    class RotView extends View {
        Spr[] cells = new Spr[9]; boolean[] mirror = new boolean[9]; String[] names = new String[9];
        Spr single; boolean singleMirror; int sel = 1;
        float minX, maxX, minY, maxY;                         // extent relative to the origin, in image pixels
        final ArrayList<Spr> animBounds = new ArrayList<>();
        final Paint bp = new Paint(), p = new Paint(Paint.ANTI_ALIAS_FLAG);

        RotView() { super(MainActivity.I); bp.setFilterBitmap(false); setBackgroundColor(Theme.bg); }

        void computeBounds() {
            minX = minY = 0; maxX = maxY = 1;
            for (Spr s : cells) if (s != null) grow(s);
            if (maxX - minX < 2) { maxX = 32; minX = -32; }
        }

        void grow(Spr s) {
            minX = Math.min(minX, -s.ox); maxX = Math.max(maxX, s.bmp.getWidth() - s.ox);
            minY = Math.min(minY, -s.oy); maxY = Math.max(maxY, s.bmp.getHeight() - s.oy);
        }

        /** Draws a sprite with its origin at (ox0, oy0), mirrored horizontally when asked. */
        void drawSpr(Canvas cv, Spr s, boolean mir, float ox0, float oy0, float k) {
            float w = s.bmp.getWidth() * k, h = s.bmp.getHeight() * k;
            float left = mir ? ox0 - (s.bmp.getWidth() - s.ox) * k : ox0 - s.ox * k, top = oy0 - s.oy * k;
            RectF r = new RectF(left, top, left + w, top + h);
            if (mir) { cv.save(); cv.scale(-1, 1, r.centerX(), r.centerY()); cv.drawBitmap(s.bmp, null, r, bp); cv.restore(); }
            else cv.drawBitmap(s.bmp, null, r, bp);
        }

        @Override protected void onDraw(Canvas cv) {
            cv.drawColor(Theme.bg);
            if (single != null || anim) {
                if (single == null) return;
                float minx = 0, maxx = 1, miny = 0, maxy = 1;
                for (Spr s : animBounds) { minx = Math.min(minx, -s.ox); maxx = Math.max(maxx, s.bmp.getWidth() - s.ox); miny = Math.min(miny, -s.oy); maxy = Math.max(maxy, s.bmp.getHeight() - s.oy); }
                float k = Math.max(0.25f, Math.min(getWidth() * 0.8f / Math.max(1, maxx - minx), getHeight() * 0.8f / Math.max(1, maxy - miny)));
                if (k > 1) k = (float) Math.floor(k);
                float ox0 = getWidth() / 2f - (minx + maxx) / 2f * k, oy0 = getHeight() / 2f - (miny + maxy) / 2f * k;
                drawSpr(cv, single, singleMirror, ox0, oy0, k);
                return;
            }
            float cw = getWidth() / 3f, ch = getHeight() / 3f;
            float k = Math.max(0.25f, Math.min(cw * 0.86f / Math.max(1, maxX - minX), ch * 0.86f / Math.max(1, maxY - minY)));
            if (k > 1) k = (float) Math.floor(k);
            p.setTextSize(Ui.dp(12)); p.setTextAlign(Paint.Align.LEFT);
            for (int rot = 0; rot < 9; rot++) {
                float l = POS[rot][0] * cw, t = POS[rot][1] * ch;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(rot == sel ? Ui.dp(2.5f) : 1f);
                p.setColor(rot == sel ? Theme.accent : Theme.line);
                cv.drawRect(l + 2, t + 2, l + cw - 2, t + ch - 2, p);
                p.setStyle(Paint.Style.FILL); p.setColor(Theme.sub);
                cv.drawText(String.valueOf(rot), l + Ui.dp(6), t + Ui.dp(16), p);
                Spr s = cells[rot];
                if (s == null) continue;
                float ox0 = l + cw / 2f - (minX + maxX) / 2f * k, oy0 = t + ch / 2f - (minY + maxY) / 2f * k;
                cv.save(); cv.clipRect(l + 3, t + 3, l + cw - 3, t + ch - 3);
                drawSpr(cv, s, mirror[rot], ox0, oy0, k);
                cv.restore();
                p.setColor(0xFFFFBE46);
                cv.drawCircle(ox0, oy0, Ui.dp(2.5f), p);                    // origin marker
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() != MotionEvent.ACTION_UP || anim) return true;
            int col = Math.min(2, (int) (e.getX() / (getWidth() / 3f))), row = Math.min(2, (int) (e.getY() / (getHeight() / 3f)));
            for (int rot = 0; rot < 9; rot++) if (POS[rot][0] == col && POS[rot][1] == row) { selRot = rot; refresh(); break; }
            return true;
        }
    }
}
