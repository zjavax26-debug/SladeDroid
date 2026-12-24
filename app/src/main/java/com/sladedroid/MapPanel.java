package com.sladedroid;

import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.util.ArrayList;
import java.util.Locale;

/** Map viewer + light editor (vertices, linedefs, things) for Doom / Hexen maps; UDMF is view-only. */
class MapPanel extends Panel implements MapCanvas.Listener {
    final Archive a; final int head; final MapData m; MapCanvas cv;
    final LinearLayout root, tools; final TextView info; final TextView[] modeBtn = new TextView[3]; TextView moveBtn;
    final ArrayList<MapData> undo = new ArrayList<>();
    boolean changed;
    static final String[] LF = {"Impassable", "Block monsters", "Two-sided", "Upper unpegged", "Lower unpegged", "Secret", "Block sound", "Not on map", "Already on map"};
    static final String[] TF_DOOM = {"Skill 1-2", "Skill 3", "Skill 4-5", "Ambush", "Multiplayer only"};
    static final String[] TF_HEXEN = {"Skill 1-2", "Skill 3", "Skill 4-5", "Ambush", "Dormant", "Fighter", "Cleric", "Mage", "Single", "Coop", "Deathmatch"};

    MapPanel(Archive a, int head, MapData m) {
        this.a = a; this.head = head; this.m = m;
        title = a.entries.get(head).name;
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        root.addView(Ui.bar(c, title + "  [" + m.formatName() + "]", Ui.ibtn(c, "↶", v -> undo()), Ui.ibtn(c, "✓", v -> save()), Ui.ibtn(c, "⋮", v -> menu(v))));
        LinearLayout modes = new LinearLayout(c); modes.setBackgroundColor(Theme.surface); modes.setGravity(Gravity.CENTER_VERTICAL);
        String[] mn = {L.t("m_verts"), L.t("m_lines"), L.t("m_things")};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            modeBtn[i] = Ui.btn(c, mn[i], v -> setMode(k));
            modes.addView(modeBtn[i], new LinearLayout.LayoutParams(0, Ui.dp(44), 1));
        }
        moveBtn = Ui.btn(c, L.t("move"), v -> { cv.move = !cv.move; upd(); });
        modes.addView(moveBtn, new LinearLayout.LayoutParams(0, Ui.dp(44), 1));
        modes.addView(Ui.btn(c, "+", v -> addThing()), new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));
        root.addView(modes);
        cv = new MapCanvas(c, m); cv.ls = this;
        root.addView(cv, new LinearLayout.LayoutParams(Ui.MP, 0, 1));
        info = Ui.tv(c, "", 13, Theme.text); info.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(2)); info.setBackgroundColor(Theme.surface);
        root.addView(info);
        tools = new LinearLayout(c); tools.setBackgroundColor(Theme.surface);
        root.addView(tools);
        upd(); onSelect();
    }

    void setMode(int k) { cv.mode = k; cv.clearSel(); upd(); onSelect(); }

    void upd() {
        for (int i = 0; i < 3; i++) modeBtn[i].setTextColor(i == cv.mode ? Theme.accent : Theme.sub);
        for (int i = 0; i < 3; i++) modeBtn[i].setTypeface(null, i == cv.mode ? 1 : 0);
        moveBtn.setTextColor(cv.move ? 0xFFFFC107 : Theme.sub);
        moveBtn.setText(cv.move ? "✥ " + L.t("move") : L.t("move"));
    }

    View view() { return root; }
    boolean dirty() { return changed; }
    String label() { return changed ? title + " •" : title; }

    // ---- listener
    public void before() { push(); }
    public void after() { changed = true; onSelect(); MainActivity.I.refreshTabs(); }
    void push() { undo.add(m.copy()); if (undo.size() > 50) undo.remove(0); }

    void undo() {
        if (undo.isEmpty()) return;
        MapData o = undo.remove(undo.size() - 1);
        m.verts.clear(); m.verts.addAll(o.verts); m.lines.clear(); m.lines.addAll(o.lines); m.things.clear(); m.things.addAll(o.things);
        cv.clearSel(); onSelect(); changed = true;
    }

    public void onSelect() {
        MainActivity c = MainActivity.I;
        tools.removeAllViews();
        String s;
        if (cv.selT >= 0) {
            MapData.T t = m.things.get(cv.selT);
            s = String.format(Locale.US, "%s #%d: %s (%d)  @ %d,%d  ∠%d", L.t("m_thing"), cv.selT, MapData.thingName(t.type), t.type, t.x, t.y, t.angle);
        } else if (cv.selL >= 0) {
            MapData.L l = m.lines.get(cv.selL);
            s = String.format(Locale.US, "%s #%d: v%d→v%d  special %d  tag %d  flags %d", L.t("m_line"), cv.selL, l.v1, l.v2, l.special, l.tag, l.flags);
        } else if (cv.selV >= 0) {
            MapData.V v = m.verts.get(cv.selV);
            s = String.format(Locale.US, "%s #%d: %d, %d", L.t("m_vertex"), cv.selV, v.x, v.y);
        } else s = String.format(Locale.US, "%d %s · %d %s · %d %s%s", m.verts.size(), L.t("m_verts").toLowerCase(), m.lines.size(), L.t("m_lines").toLowerCase(), m.things.size(), L.t("m_things").toLowerCase(),
                m.editable() ? "" : "   (" + L.t("readonly") + ")");
        info.setText(s);
        if (!m.editable() || !cv.hasSel()) return;
        tools.addView(Ui.btn(c, L.t("edit"), v -> edit()));
        if (cv.selT >= 0 || cv.selL >= 0) tools.addView(Ui.btn(c, L.t("delete"), v -> delete()));
        if (cv.selL >= 0) { tools.addView(Ui.btn(c, L.t("flip"), v -> flip())); tools.addView(Ui.btn(c, L.t("split"), v -> split())); }
        if (cv.selT >= 0) tools.addView(Ui.btn(c, L.t("duplicate"), v -> dupThing()));
    }

    void edit() {
        MainActivity c = MainActivity.I;
        boolean hx = m.format == 1;
        if (cv.selT >= 0) {
            MapData.T t = m.things.get(cv.selT);
            String[] lb = hx ? new String[]{"X", "Y", "Z", L.t("angle"), L.t("type"), "TID", "Special", "Arg 1", "Arg 2", "Arg 3", "Arg 4", "Arg 5"} : new String[]{"X", "Y", L.t("angle"), L.t("type")};
            String[] vl = hx ? new String[]{"" + t.x, "" + t.y, "" + t.z, "" + t.angle, "" + t.type, "" + t.tid, "" + t.special, "" + t.args[0], "" + t.args[1], "" + t.args[2], "" + t.args[3], "" + t.args[4]} : new String[]{"" + t.x, "" + t.y, "" + t.angle, "" + t.type};
            Ui.form(c, MapData.thingName(t.type), lb, vl, hx ? TF_HEXEN : TF_DOOM, t.flags, (v, f) -> {
                push();
                t.x = Ui.num(v[0]); t.y = Ui.num(v[1]);
                if (hx) { t.z = Ui.num(v[2]); t.angle = Ui.num(v[3]); t.type = Ui.num(v[4]); t.tid = Ui.num(v[5]); t.special = Ui.num(v[6]); for (int k = 0; k < 5; k++) t.args[k] = Ui.num(v[7 + k]); }
                else { t.angle = Ui.num(v[2]); t.type = Ui.num(v[3]); }
                t.flags = f; after(); cv.invalidate();
            });
        } else if (cv.selL >= 0) {
            MapData.L l = m.lines.get(cv.selL);
            String[] lb = hx ? new String[]{"Special", "Arg 1", "Arg 2", "Arg 3", "Arg 4", "Arg 5", "V1", "V2", L.t("front"), L.t("back")} : new String[]{"Special", "Tag", "V1", "V2", L.t("front"), L.t("back")};
            String[] vl = hx ? new String[]{"" + l.special, "" + l.args[0], "" + l.args[1], "" + l.args[2], "" + l.args[3], "" + l.args[4], "" + l.v1, "" + l.v2, "" + l.front, "" + l.back}
                    : new String[]{"" + l.special, "" + l.tag, "" + l.v1, "" + l.v2, "" + l.front, "" + l.back};
            Ui.form(c, L.t("m_line") + " #" + cv.selL, lb, vl, LF, l.flags, (v, f) -> {
                push();
                l.special = Ui.num(v[0]);
                int o = 1;
                if (hx) { for (int k = 0; k < 5; k++) l.args[k] = Ui.num(v[1 + k]); l.tag = l.args[0]; o = 6; } else { l.tag = Ui.num(v[1]); o = 2; }
                int nv = m.verts.size();
                l.v1 = Math.max(0, Math.min(nv - 1, Ui.num(v[o]))); l.v2 = Math.max(0, Math.min(nv - 1, Ui.num(v[o + 1])));
                l.front = Ui.num(v[o + 2]); l.back = Ui.num(v[o + 3]); l.flags = f; after(); cv.invalidate();
            });
        } else if (cv.selV >= 0) {
            MapData.V vx = m.verts.get(cv.selV);
            Ui.form(c, L.t("m_vertex") + " #" + cv.selV, new String[]{"X", "Y"}, new String[]{"" + vx.x, "" + vx.y}, null, 0, (v, f) -> {
                push(); vx.x = Ui.num(v[0]); vx.y = Ui.num(v[1]); after(); cv.invalidate();
            });
        }
    }

    void delete() {
        push();
        if (cv.selT >= 0) m.things.remove(cv.selT);
        else if (cv.selL >= 0) m.lines.remove(cv.selL);
        cv.clearSel(); after();
    }

    void flip() {
        push();
        MapData.L l = m.lines.get(cv.selL);
        int t = l.v1; l.v1 = l.v2; l.v2 = t; t = l.front; l.front = l.back; l.back = t;
        after(); cv.invalidate();
    }

    void split() {
        push();
        MapData.L l = m.lines.get(cv.selL);
        if (l.v1 >= m.verts.size() || l.v2 >= m.verts.size()) return;
        MapData.V a1 = m.verts.get(l.v1), b1 = m.verts.get(l.v2);
        m.verts.add(new MapData.V((a1.x + b1.x) / 2, (a1.y + b1.y) / 2));
        MapData.L n = new MapData.L();
        n.v1 = m.verts.size() - 1; n.v2 = l.v2; n.flags = l.flags; n.special = l.special; n.tag = l.tag; n.front = l.front; n.back = l.back; n.args = l.args.clone();
        l.v2 = n.v1;
        m.lines.add(n);
        after(); cv.invalidate();
    }

    void dupThing() {
        push();
        MapData.T t = m.things.get(cv.selT), n = new MapData.T();
        n.x = t.x + 16; n.y = t.y - 16; n.z = t.z; n.angle = t.angle; n.type = t.type; n.flags = t.flags; n.special = t.special; n.tid = t.tid; n.args = t.args.clone();
        m.things.add(n); cv.selT = m.things.size() - 1;
        after(); cv.invalidate();
    }

    void addThing() {
        if (!m.editable()) { Ui.toast(L.t("readonly")); return; }
        Ui.prompt(MainActivity.I, L.t("thing_type"), "3001", s -> {
            push();
            MapData.T t = new MapData.T();
            t.x = cv.snap(cv.cx); t.y = cv.snap(cv.cy); t.type = Ui.num(s); t.flags = m.format == 1 ? 0x7 | 0x700 : 7;
            m.things.add(t);
            cv.mode = 2; cv.selT = m.things.size() - 1; cv.selV = cv.selL = -1;
            after(); upd(); cv.invalidate();
        });
    }

    void saveThen(Runnable ok) { save(); if (!changed) ok.run(); }

    void save() {
        if (!m.editable()) { Ui.toast(L.t("readonly")); return; }
        a.pushUndo();
        m.save(a, head);
        changed = false;
        Ui.toast(L.t("map_saved"));
        MainActivity.I.refreshTabs();
    }

    void clearNodes() {
        a.pushUndo();
        int end = a.mapEnd(head);
        for (int i = head + 1; i < end; i++) {
            String n = a.entries.get(i).name.toUpperCase(Locale.ROOT);
            if (n.equals("SEGS") || n.equals("SSECTORS") || n.equals("NODES") || n.equals("REJECT") || n.equals("BLOCKMAP")) a.entries.get(i).set(new byte[0]);
        }
        a.modified = true;
        Ui.toast(L.t("nodes_cleared"));
    }

    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("fit"), L.t("grid") + ": " + cv.grid, L.t("clear_nodes"), L.t("test_map"), L.t("build_nodes"), L.t("view_text")}, new Runnable[]{
                cv::fit,
                () -> { int[] g = {1, 4, 8, 16, 32, 64, 128}; int i = 0; while (i < g.length && g[i] != cv.grid) i++; cv.grid = g[(i + 1) % g.length]; cv.invalidate(); Ui.toast(L.t("grid") + ": " + cv.grid); },
                this::clearNodes,
                () -> { if (changed) save(); Plugins.testMap(a, head); },
                () -> { if (changed) save(); Plugins.buildNodes(a, head); },
                () -> { for (int i = head + 1; i < a.mapEnd(head); i++) if (a.entries.get(i).name.equalsIgnoreCase("TEXTMAP")) MainActivity.I.openEntry(a, a.entries.get(i)); }});
    }
}
