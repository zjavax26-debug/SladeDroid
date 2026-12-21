package com.sladedroid;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;

/**
 * Graphic editor for Doom pictures, flats and PNG/JPG images (everything Sprite Offset does):
 * Auto / Sprite / HUD preview, editable X/Y offsets (drag, arrows, fields), PLAYPAL palettes, zoom, backgrounds,
 * colour replacement with tolerance, information, full screen, PNG export with grAb, safe unsaved-change handling.
 */
class GfxPanel extends EntryPanel {
    final int type;                       // Types.GFX (Doom patch), FLAT or IMAGE
    final MainActivity c = MainActivity.I;
    final Handler h = new Handler(Looper.getMainLooper());
    byte[] data;                          // bytes as stored in the entry (baseline for "unsaved")
    byte[] pp; int pi;                    // PLAYPAL + current palette
    int[] px; int w, ht;                  // working ARGB pixels
    Bitmap bmp;
    int ox, oy, origOx, origOy;           // current / baseline offsets
    boolean pngFmt, hasGrab, canOffsets, pixDirty, offDirty, failed;
    int viewMode;                         // 0 auto, 1 sprite, 2 hud
    int[] lastPx; boolean lastPixDirty;   // one-level undo for colour replacement

    final LinearLayout root, offsetStrip, colorPanel, toolStrip;
    final FrameLayout stage;
    final View topBar, toolHost;
    final OffsetView ov;
    final TextView info, fullLabel, exitFull, modeBtn, bgBtn, zoomBtn, srcChip, newChip, tolLabel;
    final EditText xf, yf;
    final SeekBar tolBar;
    boolean updating, full, sampling;
    int srcColor = 0xFFFFFFFF, newColor = 0xFFFF0000, tol;
    static final int[] BG = {1, 0, 2, 3};

    GfxPanel(Archive a, Entry en, int type) {
        super(a, en);
        this.type = type; data = en.data(); pp = Res.playpal(a);
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        TextView prev = Ui.ibtn(c, "◀", v -> pal(-1)), next = Ui.ibtn(c, "▶", v -> pal(1));
        TextView save = Ui.ibtn(c, "✓", v -> save()), more = Ui.ibtn(c, "⋮", v -> menu(v));
        topBar = type == Types.IMAGE ? Ui.bar(c, en.name, save, more) : Ui.bar(c, en.name, prev, next, save, more);
        root.addView(topBar);

        stage = new FrameLayout(c);
        ov = new OffsetView(c);
        ov.bg = Prefs.i("sp_bg", 1);
        stage.addView(ov, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        fullLabel = Ui.tv(c, "", 14, 0xFFFFFFFF);
        fullLabel.setBackgroundColor(0x99000000); fullLabel.setPadding(Ui.dp(8), Ui.dp(3), Ui.dp(8), Ui.dp(3)); fullLabel.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.WC, Ui.WC, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, Ui.dp(10), Ui.dp(10));
        stage.addView(fullLabel, lp);
        exitFull = Ui.tv(c, "✕", 18, 0xFFFFFFFF);
        exitFull.setGravity(Gravity.CENTER); exitFull.setBackgroundColor(0x99000000); exitFull.setVisibility(View.GONE);
        exitFull.setOnClickListener(v -> setFull(false));
        FrameLayout.LayoutParams lp2 = new FrameLayout.LayoutParams(Ui.dp(40), Ui.dp(40), Gravity.TOP | Gravity.END);
        lp2.setMargins(0, Ui.dp(8), Ui.dp(8), 0);
        stage.addView(exitFull, lp2);
        root.addView(stage, new LinearLayout.LayoutParams(Ui.MP, 0, 1));

        // ---- X / Y strip
        offsetStrip = new LinearLayout(c); offsetStrip.setBackgroundColor(Theme.surface); offsetStrip.setGravity(Gravity.CENTER_VERTICAL);
        offsetStrip.setPadding(Ui.dp(6), 0, Ui.dp(6), 0);
        xf = field(); yf = field();
        offsetStrip.addView(label("X"));
        offsetStrip.addView(rep("◀", () -> setOffsets(ox + 1, oy)), new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(46)));   // sprite moves left
        offsetStrip.addView(xf, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        offsetStrip.addView(rep("▶", () -> setOffsets(ox - 1, oy)), new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(46)));
        offsetStrip.addView(new View(c), new LinearLayout.LayoutParams(Ui.dp(10), 1));
        offsetStrip.addView(label("Y"));
        offsetStrip.addView(rep("▼", () -> setOffsets(ox, oy - 1)), new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(46)));    // Y down = smaller Y
        offsetStrip.addView(yf, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        offsetStrip.addView(rep("▲", () -> setOffsets(ox, oy + 1)), new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(46)));
        root.addView(offsetStrip);
        TextWatcher tw = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b1, int c1) {}
            public void onTextChanged(CharSequence s, int a1, int b1, int c1) {}
            public void afterTextChanged(Editable e1) {
                if (updating) return;
                setOffsets(parse(xf.getText().toString(), ox), parse(yf.getText().toString(), oy), false);
            }
        };
        xf.addTextChangedListener(tw); yf.addTextChangedListener(tw);

        // ---- colour replacement panel
        colorPanel = new LinearLayout(c); colorPanel.setOrientation(LinearLayout.VERTICAL); colorPanel.setBackgroundColor(Theme.surface);
        colorPanel.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6)); colorPanel.setVisibility(View.GONE);
        LinearLayout t0 = new LinearLayout(c); t0.setGravity(Gravity.CENTER_VERTICAL);
        TextView ct = Ui.tv(c, L.t("replace_colors"), 15, Theme.text); ct.setTypeface(null, android.graphics.Typeface.BOLD);
        t0.addView(ct, new LinearLayout.LayoutParams(0, Ui.WC, 1));
        t0.addView(Ui.btn(c, "✕", v -> showColorPanel(false)));
        colorPanel.addView(t0);
        srcChip = chip(); newChip = chip();
        srcChip.setOnClickListener(v -> Ui.menu(c, v, new String[]{L.t("pick_from_image"), L.t("edit_color"), L.t("use_black"), L.t("use_white")}, new Runnable[]{
                () -> { sampling = true; Ui.toast(L.t("tap_to_pick")); },
                () -> ColorDialog.show(c, L.t("src_color"), srcColor, false, col -> { srcColor = col; updateChips(); }),
                () -> { srcColor = 0xFF000000; updateChips(); }, () -> { srcColor = 0xFFFFFFFF; updateChips(); }}));
        newChip.setOnClickListener(v -> Ui.menu(c, v, new String[]{L.t("edit_color"), L.t("use_black"), L.t("use_white"), L.t("swap_colors")}, new Runnable[]{
                () -> ColorDialog.show(c, L.t("new_color"), newColor, true, col -> { newColor = col; updateChips(); }),
                () -> { newColor = 0xFF000000; updateChips(); }, () -> { newColor = 0xFFFFFFFF; updateChips(); },
                () -> { int t = srcColor; srcColor = newColor | 0xFF000000; newColor = t; updateChips(); }}));
        colorPanel.addView(colorRow(L.t("src_color"), srcChip, Ui.btn(c, L.t("pick_from_image"), v -> { sampling = true; Ui.toast(L.t("tap_to_pick")); })));
        colorPanel.addView(colorRow(L.t("new_color"), newChip, null));
        LinearLayout tr = new LinearLayout(c); tr.setGravity(Gravity.CENTER_VERTICAL);
        tr.addView(Ui.tv(c, L.t("tolerance"), 13, Theme.sub), new LinearLayout.LayoutParams(Ui.dp(90), Ui.WC));
        tolBar = new SeekBar(c); tolBar.setMax(100);
        tolLabel = Ui.tv(c, "0%", 13, Theme.text); tolLabel.setGravity(Gravity.END);
        tolBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { tol = p; tolLabel.setText(p + "%"); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        tr.addView(tolBar, new LinearLayout.LayoutParams(0, Ui.dp(40), 1));
        tr.addView(tolLabel, new LinearLayout.LayoutParams(Ui.dp(44), Ui.WC));
        colorPanel.addView(tr);
        LinearLayout ar = new LinearLayout(c); ar.setGravity(Gravity.END);
        ar.addView(Ui.btn(c, L.t("undo"), v -> undoReplace()));
        ar.addView(Ui.btn(c, L.t("apply"), v -> applyReplace()));
        colorPanel.addView(ar);
        root.addView(colorPanel);

        // ---- tool strip
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false); hs.setBackgroundColor(Theme.bar);
        toolStrip = new LinearLayout(c); toolStrip.setGravity(Gravity.CENTER_VERTICAL);
        modeBtn = Ui.btn(c, "", v -> chooseMode()); bgBtn = Ui.btn(c, L.t("bg"), v -> chooseBg());
        zoomBtn = Ui.btn(c, "100%", v -> chooseZoom());
        toolStrip.addView(modeBtn); toolStrip.addView(bgBtn);
        toolStrip.addView(Ui.btn(c, "−", v -> ov.setZoom(Math.round(ov.zoom / 1.25f))));
        toolStrip.addView(zoomBtn);
        toolStrip.addView(Ui.btn(c, "+", v -> ov.setZoom(Math.round(ov.zoom * 1.25f))));
        toolStrip.addView(Ui.btn(c, L.t("reset"), v -> reset()));
        toolStrip.addView(Ui.btn(c, L.t("replace_colors"), v -> showColorPanel(colorPanel.getVisibility() != View.VISIBLE)));
        toolStrip.addView(Ui.btn(c, L.t("info"), v -> showInfo()));
        toolStrip.addView(Ui.btn(c, "⛶", v -> setFull(true)));
        for (int i = 0; i < toolStrip.getChildCount(); i++) ((TextView) toolStrip.getChildAt(i)).setTextColor(Theme.barText);
        hs.addView(toolStrip);
        toolHost = hs;
        root.addView(hs, new LinearLayout.LayoutParams(Ui.MP, Ui.dp(44)));
        info = Ui.tv(c, "", 12, Theme.sub); info.setPadding(Ui.dp(12), Ui.dp(5), Ui.dp(12), Ui.dp(5)); info.setBackgroundColor(Theme.surface);
        root.addView(info);

        ov.onOffsets = (x, y) -> setOffsets(x, y, true);
        ov.onZoom = () -> zoomBtn.setText(ov.zoom + "%");
        ov.onTap = (x, y) -> { if (sampling) sampleAt(x, y); };
        load();
    }

    // ------------------------------------------------------------ small UI helpers
    TextView label(String s) { TextView t = Ui.tv(c, s, 14, Theme.sub); t.setPadding(Ui.dp(4), 0, Ui.dp(2), 0); return t; }

    EditText field() {
        EditText f = new EditText(c);
        f.setSingleLine(true); f.setTextColor(Theme.text); f.setTextSize(16); f.setGravity(Gravity.CENTER);
        f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return f;
    }

    TextView chip() {
        TextView t = Ui.tv(c, "", 13, 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER); t.setPadding(Ui.dp(10), 0, Ui.dp(10), 0);
        return t;
    }

    LinearLayout colorRow(String name, TextView chip, View extra) {
        LinearLayout r = new LinearLayout(c); r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.tv(c, name, 13, Theme.sub), new LinearLayout.LayoutParams(Ui.dp(90), Ui.WC));
        r.addView(chip, new LinearLayout.LayoutParams(Ui.dp(130), Ui.dp(36)));
        if (extra != null) r.addView(extra);
        return r;
    }

    /** Arrow button: acts on press and repeats while held. */
    TextView rep(String glyph, Runnable step) {
        TextView t = Ui.tv(c, glyph, 20, Theme.accent);
        t.setGravity(Gravity.CENTER); t.setBackground(Ui.ripple(0));
        final Runnable[] loop = new Runnable[1];
        loop[0] = () -> { step.run(); h.postDelayed(loop[0], 70); };
        t.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: step.run(); h.postDelayed(loop[0], 450); v.setPressed(true); return true;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: h.removeCallbacks(loop[0]); v.setPressed(false); return true;
                default: return true;
            }
        });
        return t;
    }

    static int parse(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return d; } }

    // ------------------------------------------------------------ loading / rendering
    void load() {
        try {
            if (type == Types.IMAGE) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (o.outWidth <= 0 || (long) o.outWidth * o.outHeight > 16_000_000L) throw new IllegalStateException("decode");
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (b == null) throw new IllegalStateException("decode");
                w = b.getWidth(); ht = b.getHeight();
                px = new int[w * ht]; b.getPixels(px, 0, w, 0, 0, w, ht);
                pngFmt = Png.isPng(data);
                int[] g = pngFmt ? Png.readOffsets(data) : null;
                hasGrab = g != null; ox = g != null ? g[0] : 0; oy = g != null ? g[1] : 0;
                canOffsets = pngFmt;
            } else {
                int[] pal = Gfx.palette(pp, pi);
                Gfx.Img img = type == Types.GFX ? Gfx.decodePic(data, pal) : Gfx.decodeFlat(data, pal);
                if (img == null) throw new IllegalStateException("decode");
                w = img.w; ht = img.h; px = img.px;
                ox = img.ox; oy = img.oy; canOffsets = type == Types.GFX;
            }
            failed = false;
            origOx = ox; origOy = oy; offDirty = false; pixDirty = false; lastPx = null;
            rebuild();
            ov.ox = ox; ov.oy = oy;
            applyMode();
            syncFields();
            offsetStrip.setVisibility(canOffsets && !full ? View.VISIBLE : View.GONE);
        } catch (RuntimeException x) {
            failed = true;
            info.setText(L.t("bad_image"));
            ov.setBitmap(null);
        }
        updateInfo();
    }

    void rebuild() {
        bmp = Bitmap.createBitmap(px, w, ht, Bitmap.Config.ARGB_8888);
        ov.setBitmap(bmp);
    }

    void applyMode() {
        int m;
        if (!canOffsets) m = OffsetView.GRAPHIC;
        else if (viewMode == 2) m = OffsetView.HUD;
        else if (viewMode == 1) m = OffsetView.SPRITE;
        else m = SpriteTools.classify(w, ht, origOx, origOy) == SpriteTools.HUD ? OffsetView.HUD : OffsetView.SPRITE;   // from ORIGINAL offsets
        ov.setMode(m);
        modeBtn.setText((canOffsets ? L.t(viewMode == 0 ? "mode_auto" : viewMode == 1 ? "mode_sprite" : "mode_hud") : L.t("mode_graphic")) + " ▾");
        zoomBtn.setText(ov.zoom + "%");
    }

    void updateInfo() {
        if (failed) return;
        String fmt = type == Types.GFX ? "Doom patch" : type == Types.FLAT ? "Flat" : pngFmt ? (hasGrab ? "PNG · grAb" : "PNG") : "Image";
        StringBuilder sb = new StringBuilder();
        sb.append(w).append('×').append(ht).append(" · ").append(fmt).append(" · ").append(Fmt.size(data.length));
        if (canOffsets) sb.append(" · x").append(ox).append("/y").append(oy);
        if (type != Types.IMAGE) sb.append(" · ").append(L.t("palette")).append(' ').append(pi + 1).append('/').append(Gfx.count(pp)).append(pp == null ? " (" + L.t("no_palette") + ")" : "");
        if (dirty()) sb.append(" •");
        info.setText(sb.toString());
        fullLabel.setText("x" + ox + "/y" + oy);
    }

    void syncFields() {
        updating = true;
        if (!xf.getText().toString().equals(String.valueOf(ox))) xf.setText(String.valueOf(ox));
        if (!yf.getText().toString().equals(String.valueOf(oy))) yf.setText(String.valueOf(oy));
        updating = false;
    }

    // ------------------------------------------------------------ offsets
    void setOffsets(int x, int y) { setOffsets(x, y, true); }

    void setOffsets(int x, int y, boolean updateFields) {
        if (!canOffsets || failed) return;
        if (type == Types.GFX) { x = SpriteTools.clampPatch(x); y = SpriteTools.clampPatch(y); }   // Doom patch header is 16-bit
        boolean was = dirty();
        ox = x; oy = y; ov.ox = x; ov.oy = y; ov.invalidate();
        offDirty = ox != origOx || oy != origOy;
        if (updateFields) syncFields();
        updateInfo();
        if (was != dirty()) c.refreshTabs();
    }

    void reset() {
        if (canOffsets) setOffsets(origOx, origOy);
        ov.resetView();
    }

    // ------------------------------------------------------------ dialogs / modes
    void chooseMode() {
        if (!canOffsets) { Ui.toast(L.t("no_offsets_fmt")); return; }
        Ui.choose(c, L.t("view_mode"), new String[]{L.t("mode_auto"), L.t("mode_sprite"), L.t("mode_hud")}, i -> { viewMode = i; applyMode(); });
    }

    void chooseBg() {
        Ui.choose(c, L.t("bg"), new String[]{L.t("bg_check"), L.t("bg_black"), L.t("bg_gray"), L.t("bg_white")}, i -> { ov.bg = BG[i]; Prefs.put("sp_bg", BG[i]); ov.invalidate(); });
    }

    void chooseZoom() {
        int[] z = {25, 50, 100, 200, 400, 800, 1600};
        String[] n = new String[z.length];
        for (int i = 0; i < z.length; i++) n[i] = z[i] + "%";
        Ui.choose(c, L.t("zoom"), n, i -> ov.setZoom(z[i]));
    }

    void showInfo() {
        if (failed) return;
        String fmt = type == Types.GFX ? "Doom patch" : type == Types.FLAT ? "Flat" : pngFmt ? (hasGrab ? "PNG · grAb" : "PNG") : "Raster image";
        java.util.ArrayList<String[]> rows = new java.util.ArrayList<>();
        rows.add(new String[]{L.t("name"), e.name});
        rows.add(new String[]{L.t("dimensions"), w + " × " + ht + " px"});
        rows.add(new String[]{L.t("format"), fmt});
        if (canOffsets) { rows.add(new String[]{L.t("x_off"), String.valueOf(ox)}); rows.add(new String[]{L.t("y_off"), String.valueOf(oy)}); }
        rows.add(new String[]{L.t("size"), Fmt.size(data.length)});
        ArchiveInfo.show(c, e.name, a, rows.toArray(new String[0][]));
    }

    void setFull(boolean f) {
        full = f;
        int v = f ? View.GONE : View.VISIBLE;
        topBar.setVisibility(v); toolHost.setVisibility(v); info.setVisibility(v);
        offsetStrip.setVisibility(f || !canOffsets ? View.GONE : View.VISIBLE);
        if (f) colorPanel.setVisibility(View.GONE);
        fullLabel.setVisibility(f && canOffsets ? View.VISIBLE : View.GONE);
        exitFull.setVisibility(f ? View.VISIBLE : View.GONE);
        c.setFull(f);
    }

    // ------------------------------------------------------------ colour replacement
    void showColorPanel(boolean show) {
        if (show && !(type == Types.GFX || type == Types.FLAT || pngFmt)) { Ui.toast(L.t("replace_unsupported")); return; }
        colorPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) sampling = false;
        updateChips();
    }

    void updateChips() {
        srcChip.setText(ColorDialog.hex(srcColor, false)); srcChip.setBackgroundColor(srcColor | 0xFF000000); srcChip.setTextColor(lum(srcColor) > 140 ? 0xFF000000 : 0xFFFFFFFF);
        newChip.setText(ColorDialog.hex(newColor, (newColor >>> 24) != 255)); newChip.setBackgroundColor(newColor); newChip.setTextColor(lum(newColor) > 140 || (newColor >>> 24) < 128 ? 0xFF000000 : 0xFFFFFFFF);
    }

    static int lum(int col) { return (Color.red(col) * 299 + Color.green(col) * 587 + Color.blue(col) * 114) / 1000; }

    void sampleAt(float x, float y) {
        Integer p = ov.sample(x, y);
        if (p == null || (p >>> 24) == 0) { Ui.toast(L.t("tap_inside")); return; }
        srcColor = p | 0xFF000000; sampling = false; updateChips();
        Ui.toast(L.t("color_sampled"));
    }

    void applyReplace() {
        if (failed || px == null) return;
        int[] before = px.clone();
        int n = SpriteTools.replaceColors(px, srcColor, newColor, tol);
        if (n == 0) { Ui.toast(L.f("colors_changed", 0)); return; }
        if (type != Types.IMAGE) {                       // Doom graphics are palettised: show exactly what will be saved
            int[] pal = Gfx.palette(pp, pi);
            HashMap<Integer, Integer> cache = new HashMap<>();
            for (int i = 0; i < px.length; i++) {
                if (px[i] == before[i]) continue;
                px[i] = (px[i] >>> 24) < 128 ? 0 : pal[Gfx.nearest(pal, px[i] | 0xFF000000, cache)];
            }
        }
        lastPx = before; lastPixDirty = pixDirty;
        boolean was = dirty();
        pixDirty = true;
        rebuild(); updateInfo();
        if (!was) c.refreshTabs();
        Ui.toast(L.f("colors_changed", n));
    }

    void undoReplace() {
        if (lastPx == null) { Ui.toast(L.t("nothing_undo")); return; }
        px = lastPx; lastPx = null; pixDirty = lastPixDirty;
        rebuild(); updateInfo(); c.refreshTabs();
    }

    // ------------------------------------------------------------ palettes
    void pal(int d) {
        if (type == Types.IMAGE || failed) return;
        if (pixDirty) { Ui.toast(L.t("save_first")); return; }
        int n = Gfx.count(pp);
        pi = ((pi + d) % n + n) % n;
        int so = ox, sy = oy;
        load();
        if (so != origOx || sy != origOy) setOffsets(so, sy);
    }

    void loadPlaypal() {
        c.pick(false, uris -> {
            try {
                byte[] b = MainActivity.readUri(uris.get(0));
                if (b.length < 768 || b.length % 768 != 0) { Ui.toast(L.t("bad_playpal")); return; }
                pp = b; pi = 0;
                Ui.toast(L.f("playpal_loaded", b.length / 768));
                if (!pixDirty) load(); else updateInfo();
            } catch (Exception x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    // ------------------------------------------------------------ save / export / import
    /** Entry bytes for the current state; untouched data is kept byte-exact. */
    byte[] build() {
        if (type == Types.IMAGE) {
            if (!pngFmt) return data;
            if (pixDirty) {
                byte[] out = png();
                return hasGrab || ox != 0 || oy != 0 ? Png.withOffsets(out, ox, oy) : out;
            }
            return offDirty ? Png.withOffsets(data, ox, oy) : data;
        }
        if (type == Types.GFX) {
            if (pixDirty) return Gfx.encodePic(px, w, ht, ox, oy, Gfx.palette(pp, pi));
            byte[] d = data.clone();
            Bin.p16(d, 4, ox); Bin.p16(d, 6, oy);
            return d;
        }
        return pixDirty ? Gfx.encodeFlat(px, w, ht, Gfx.palette(pp, pi)) : data;
    }

    byte[] png() {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bo);
        return bo.toByteArray();
    }

    void save() {
        if (failed) return;
        if (!dirty()) { Ui.toast(L.t("no_changes")); return; }
        try {
            byte[] out = build();
            data = out;
            commit(out);
            load();
        } catch (RuntimeException x) { Ui.toast(String.valueOf(x.getMessage())); }
    }

    void exportPng() {
        if (failed) return;
        try {
            byte[] out;
            if (type == Types.IMAGE && pngFmt) out = build();
            else if (type == Types.IMAGE) out = png();
            else out = canOffsets ? Png.withOffsets(png(), ox, oy) : png();
            export(e.name + ".png", out);
        } catch (RuntimeException x) { Ui.toast(String.valueOf(x.getMessage())); }
    }

    void importPng() {
        c.pick(false, uris -> {
            try {
                byte[] raw = MainActivity.readUri(uris.get(0));
                if (type == Types.IMAGE) { data = raw; commit(raw); load(); return; }
                Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (b == null) { Ui.toast(L.t("bad_image")); return; }
                int[] pal = Gfx.palette(pp, 0);
                byte[] out;
                if (type == Types.FLAT) {
                    int fw = w > 0 ? w : 64, fh = ht > 0 ? ht : 64;
                    if (b.getWidth() != fw || b.getHeight() != fh) b = Bitmap.createScaledBitmap(b, fw, fh, true);
                    int[] p = new int[fw * fh]; b.getPixels(p, 0, fw, 0, 0, fw, fh);
                    out = Gfx.encodeFlat(p, fw, fh, pal);
                } else {
                    int bw = b.getWidth(), bh = b.getHeight();
                    int[] p = new int[bw * bh]; b.getPixels(p, 0, bw, 0, 0, bw, bh);
                    int[] g = Png.readOffsets(raw);                       // PNG grAb offsets win, then current ones
                    int nx = g != null ? g[0] : (failed ? bw / 2 : ox), ny = g != null ? g[1] : (failed ? bh : oy);
                    out = Gfx.encodePic(p, bw, bh, SpriteTools.clampPatch(nx), SpriteTools.clampPatch(ny), pal);
                }
                data = out; commit(out); load();
            } catch (Exception x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    void offsetsDialog() {
        if (!canOffsets) { Ui.toast(L.t("no_offsets_fmt")); return; }
        Ui.form(c, L.t("offsets"), new String[]{"X", "Y"}, new String[]{"" + ox, "" + oy}, null, 0, (v, f) -> setOffsets(Ui.num(v[0]), Ui.num(v[1])));
    }

    void menu(View v) {
        Ui.menu(c, v, new String[]{L.t("export_png"), L.t("import_png"), L.t("offsets"), L.t("open_playpal"), L.t("zoom_fit"), L.t("zoom_100"), L.t("export_raw"), L.t("view_hex")}, new Runnable[]{
                this::exportPng, this::importPng, this::offsetsDialog, this::loadPlaypal,
                () -> ov.resetView(), () -> ov.setZoom(100),
                () -> export(Fmt.fileName(e, a), dirty() && !failed ? build() : data),
                () -> c.openHex(a, e)});
    }

    // ------------------------------------------------------------ Panel
    View view() { return root; }
    boolean dirty() { return !failed && (pixDirty || offDirty); }
    String label() { return dirty() ? title + " •" : title; }

    boolean back() {
        if (full) { setFull(false); return true; }
        if (sampling) { sampling = false; return true; }
        if (colorPanel.getVisibility() == View.VISIBLE) { showColorPanel(false); return true; }
        return false;
    }

    void close() { h.removeCallbacksAndMessages(null); if (full) setFull(false); }

    void confirmClose(Runnable ok) {
        if (!dirty()) { ok.run(); return; }
        new AlertDialog.Builder(c).setTitle(L.t("unsaved_sprite")).setMessage(L.f("unsaved_sprite_msg", e.name))
                .setPositiveButton(L.t("save"), (d, wi) -> { save(); ok.run(); })
                .setNegativeButton(L.t("discard"), (d, wi) -> ok.run())
                .setNeutralButton(L.t("cancel"), null).show();
    }
}
