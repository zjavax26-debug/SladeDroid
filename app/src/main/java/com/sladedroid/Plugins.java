package com.sladedroid;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Environment;
import android.text.TextUtils;
import com.sladedroid.core.*;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/**
 * External plugins. Two kinds:
 *  1) APK plugins: separate apps with an activity answering action com.sladedroid.action.PLUGIN
 *     (meta-data "sladedroid.ops" = comma list of ops). Protocol: see PLUGINS.md.
 *  2) JSON launchers: *.json files in <storage>/SladeDroid/plugins that start any installed app with templated extras.
 */
final class Plugins {
    static final String ACTION = "com.sladedroid.action.PLUGIN";

    static class P {
        String name, pkg, cls; String[] ops; JSONObject cfg; boolean apk;
        boolean has(String op) { for (String o : ops) if (o.trim().equals(op)) return true; return false; }
    }

    static File dir(Context c) {
        File d = new File(Environment.getExternalStorageDirectory(), "SladeDroid/plugins");
        if (!d.exists() && !d.mkdirs()) { d = new File(c.getExternalFilesDir(null), "plugins"); d.mkdirs(); }
        return d;
    }

    static ArrayList<P> list(Context c) {
        ArrayList<P> r = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(ACTION), PackageManager.GET_META_DATA)) {
                P p = new P();
                p.apk = true; p.pkg = ri.activityInfo.packageName; p.cls = ri.activityInfo.name; p.name = String.valueOf(ri.loadLabel(pm));
                String ops = ri.activityInfo.metaData != null ? ri.activityInfo.metaData.getString("sladedroid.ops", "custom") : "custom";
                p.ops = ops.split(",");
                r.add(p);
            }
        } catch (Exception ignored) {}
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) {
            if (!f.getName().endsWith(".json")) continue;
            try {
                JSONObject j = new JSONObject(readAll(f));
                if (!j.optBoolean("enabled", true)) continue;
                P p = new P();
                p.cfg = j; p.name = j.optString("name", f.getName()); p.pkg = j.optString("package", null); p.cls = j.optString("class", null);
                p.ops = j.optString("op", "test_map").split(",");
                r.add(p);
            } catch (Exception ignored) {}
        }
        return r;
    }

    static String readAll(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        }
    }

    static void installSamples(Context c) {
        File d = dir(c), f = new File(d, "example-doom-port.json");
        if (f.exists()) return;
        String s = "{\n  \"name\": \"Doom port (example - edit me)\",\n  \"enabled\": false,\n  \"op\": \"test_map\",\n"
                + "  \"package\": \"your.doom.port\",\n  \"class\": \"your.doom.port.MainActivity\",\n  \"action\": \"android.intent.action.VIEW\",\n"
                + "  \"send_data\": true,\n  \"uri\": \"content\",\n  \"extras\": { \"args\": \"-iwad {iwad} -file {file} -warp {warp}\" }\n}\n"
                + "// tokens: {file} {iwad} {map} {warp} {dir}. Set enabled=true after editing. See PLUGINS.md\n";
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); } catch (IOException ignored) {}
    }

    interface Result { void done(File out, String message); }

    /** Runs plugin p for op on file input. out is the file the plugin should write (may stay empty). */
    static void run(P p, String op, File input, String name, File out, Map<String, String> tok, Result cb) {
        MainActivity act = MainActivity.I;
        try {
            Intent i = new Intent(p.apk ? ACTION : p.cfg.optString("action", Intent.ACTION_VIEW));
            if (p.pkg != null && p.cls != null) i.setClassName(p.pkg, p.cls); else if (p.pkg != null) i.setPackage(p.pkg);
            Uri in = ShareProvider.uri(input);
            boolean sendData = p.apk || p.cfg.optBoolean("send_data", true);
            if (sendData) {
                Uri u = p.apk || "content".equals(p.cfg.optString("uri", "content")) ? in : Uri.fromFile(input);
                i.setDataAndType(u, p.apk ? "application/octet-stream" : p.cfg.optString("mime", "application/octet-stream"));
                i.setClipData(ClipData.newRawUri("in", u));
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            if (p.apk) {
                i.putExtra("op", op); i.putExtra("name", name);
                if (out != null) {
                    Uri ou = ShareProvider.uri(out);
                    i.putExtra("output", ou);
                    i.getClipData().addItem(new ClipData.Item(ou));
                    i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                }
                for (Map.Entry<String, String> t : tok.entrySet()) i.putExtra(t.getKey(), t.getValue());
                act.startForResult(i, (res, data) -> cb.done(res == android.app.Activity.RESULT_OK && out != null && out.length() > 0 ? out : null,
                        data != null ? data.getStringExtra("message") : null));
            } else {
                JSONObject ex = p.cfg.optJSONObject("extras");
                if (ex != null) for (Iterator<String> it = ex.keys(); it.hasNext(); ) {
                    String k = it.next(), v = ex.getString(k);
                    for (Map.Entry<String, String> t : tok.entrySet()) v = v.replace("{" + t.getKey() + "}", t.getValue());
                    i.putExtra(k, v);
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                act.startActivity(i);
                cb.done(null, null);
            }
        } catch (Exception x) { Ui.toast(L.t("plugin_fail") + ": " + x.getMessage()); }
    }

    static File work() { File d = new File(MainActivity.I.getCacheDir(), "work"); d.mkdirs(); return d; }

    /** Pick a plugin that supports op, then run it. */
    static void choose(String op, Ui.Cb<P> cb) {
        ArrayList<P> all = new ArrayList<>();
        for (P p : list(MainActivity.I)) if (p.has(op)) all.add(p);
        if (all.isEmpty()) {
            Ui.info(MainActivity.I, L.t("plugins"), L.f("no_plugin", op, dir(MainActivity.I).getPath()));
            return;
        }
        if (all.size() == 1) { cb.run(all.get(0)); return; }
        String[] n = new String[all.size()];
        for (int i = 0; i < n.length; i++) n[i] = all.get(i).name;
        Ui.choose(MainActivity.I, L.t("plugins"), n, i -> cb.run(all.get(i)));
    }

    /** Generic bytes -> plugin -> bytes (e.g. render_audio: MIDI -> WAV via FluidSynth plugin). */
    static void runOnBytes(String op, byte[] data, String name, Ui.Cb<byte[]> cb) {
        choose(op, p -> {
            try {
                File in = new File(work(), "in_" + Fmt.safe(name, false)), out = new File(work(), "out_" + System.nanoTime() + ".bin");
                try (FileOutputStream o = new FileOutputStream(in)) { o.write(data); }
                out.delete();
                run(p, op, in, name, out, new HashMap<>(), (f, msg) -> {
                    if (msg != null) Ui.toast(msg);
                    if (f == null) { cb.run(null); return; }
                    try { cb.run(Entry.ofFile(f).bytes()); } catch (IOException x) { cb.run(null); }
                });
            } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    static File saveCopy(Archive a, String fname) throws IOException {
        File f = new File(work(), fname);
        Archive t = new Archive(a.kind);
        t.iwad = a.iwad;
        for (Entry e : a.entries) t.entries.add(e.copy());
        t.save(f);   // only the copies are re-pointed; the open archive is untouched
        return f;
    }

    static String warp(String map) {
        String m = map.toUpperCase(Locale.ROOT);
        try {
            if (m.startsWith("MAP")) return "" + Integer.parseInt(m.substring(3));
            if (m.startsWith("E") && m.indexOf('M') > 0) return m.charAt(1) + " " + Integer.parseInt(m.substring(m.indexOf('M') + 1));
        } catch (NumberFormatException ignored) {}
        return "1";
    }

    static void testMap(Archive a, int head) {
        String map = a.entries.get(head).name;
        choose("test_map", p -> {
            try {
                File f = saveCopy(a, "test.wad");
                HashMap<String, String> tok = new HashMap<>();
                tok.put("file", f.getPath()); tok.put("iwad", Prefs.s("base", "")); tok.put("map", map); tok.put("warp", warp(map)); tok.put("dir", f.getParent());
                run(p, "test_map", f, map, null, tok, (o, m) -> {});
            } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    static void buildNodes(Archive a, int head) {
        choose("build_nodes", p -> {
            try {
                File in = saveCopy(a, "nodes_in.wad"), out = new File(work(), "nodes_out.wad");
                out.delete();
                HashMap<String, String> tok = new HashMap<>();
                tok.put("map", a.entries.get(head).name);
                run(p, "build_nodes", in, a.entries.get(head).name, out, tok, (f, msg) -> {
                    if (msg != null) Ui.toast(msg);
                    if (f == null) return;
                    try {
                        Archive r = Archive.open(f);
                        int h2 = -1; for (int m : r.maps()) if (r.entries.get(m).name.equalsIgnoreCase(a.entries.get(head).name)) h2 = m;
                        if (h2 < 0) { Ui.toast(L.t("not_found")); return; }
                        int e1 = a.mapEnd(head), e2 = r.mapEnd(h2);
                        a.pushUndo();
                        for (int i = e1 - 1; i > head; i--) a.entries.remove(i);
                        for (int i = h2 + 1; i < e2; i++) { Entry k = r.entries.get(i).copy(); k.data = r.entries.get(i).data(); k.src = null; k.zipName = null; a.entries.add(head + (i - h2), k); }
                        a.modified = true;
                        Ui.toast(L.t("nodes_built"));
                    } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
                });
            } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    /** "Open with" any installed app (e.g. a Doom port) when no launcher plugin is configured. */
    static void testWad(Archive a) {
        try {
            File f = saveCopy(a, a.file != null ? a.file.getName() : "test.wad");
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(ShareProvider.uri(f), "application/octet-stream");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            MainActivity.I.startActivity(Intent.createChooser(i, L.t("test_wad")));
        } catch (Exception x) { Ui.toast(String.valueOf(x.getMessage())); }
    }

    static void manager() {
        MainActivity c = MainActivity.I;
        ArrayList<P> l = list(c);
        StringBuilder sb = new StringBuilder();
        for (P p : l) sb.append(p.apk ? "[APK] " : "[JSON] ").append(p.name).append("  (").append(TextUtils.join(",", p.ops)).append(")\n");
        if (l.isEmpty()) sb.append(L.t("no_plugins")).append("\n");
        sb.append("\n").append(L.t("plugins_dir")).append(":\n").append(dir(c).getPath()).append("\n\nOps: test_map, build_nodes, render_audio, custom");
        new AlertDialog.Builder(c).setTitle(L.t("plugins")).setMessage(sb.toString()).setPositiveButton(L.t("ok"), null).show();
    }

    /** Entry-level plugin run: ops "custom" (any entry). Output is imported as a new entry on request. */
    static void runCustom(Archive a, Entry e) {
        choose("custom", p -> {
            try {
                File in = new File(work(), "in_" + Fmt.safe(e.name, false)), out = new File(work(), "out_" + System.nanoTime() + ".txt");
                try (FileOutputStream o = new FileOutputStream(in)) { o.write(e.data()); }
                run(p, "custom", in, e.name, out, new HashMap<>(), (f, msg) -> {
                    if (f == null) { Ui.toast(msg != null ? msg : L.t("no_output")); return; }
                    try {
                        byte[] d = Entry.ofFile(f).bytes();
                        Ui.confirm(MainActivity.I, L.t("import_output") + " (" + Fmt.size(d.length) + ")", () -> {
                            Entry n = new Entry(Fmt.safe(e.name, false) + "_OUT", d);
                            if (a != null) { a.pushUndo(); a.entries.add(a.entries.indexOf(e) + 1, n); a.modified = true; MainActivity.I.refreshTabs(); }
                        });
                    } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
                });
            } catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }
}
