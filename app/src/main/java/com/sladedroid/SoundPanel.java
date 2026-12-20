package com.sladedroid;

import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import com.sladedroid.core.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/** Plays DMX sounds, WAV, OGG/MP3, MIDI and MUS (converted to MIDI); converts on export/import. */
class SoundPanel extends EntryPanel {
    int type; final byte[] raw; byte[] playData; String ext = "wav";
    MediaPlayer mp; File tmp; boolean playing;
    final LinearLayout root; final TextView info; final TextView playBtn; final SeekBar sb;
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() {
        public void run() {
            if (mp != null && playing) { try { sb.setProgress(mp.getCurrentPosition()); } catch (Exception ignored) {} h.postDelayed(this, 150); }
        }
    };

    SoundPanel(Archive a, Entry en, int type) {
        super(a, en);
        this.type = type; raw = en.data();
        MainActivity c = MainActivity.I;
        root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Theme.bg);
        root.addView(Ui.bar(c, en.name, Ui.ibtn(c, "⋮", v -> menu(v))));
        info = Ui.tv(c, "", 15, Theme.text); info.setPadding(Ui.dp(20), Ui.dp(24), Ui.dp(20), Ui.dp(12));
        root.addView(info);
        playBtn = Ui.tv(c, "▶  " + L.t("play"), 20, Theme.accent);
        playBtn.setGravity(android.view.Gravity.CENTER); playBtn.setBackground(Ui.ripple(Theme.surface)); playBtn.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MP, Ui.dp(72)); lp.setMargins(Ui.dp(20), Ui.dp(12), Ui.dp(20), Ui.dp(12));
        root.addView(playBtn, lp);
        sb = new SeekBar(c); sb.setPadding(Ui.dp(24), 0, Ui.dp(24), 0);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { if (user && mp != null) try { mp.seekTo(p); } catch (Exception ignored) {} }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(sb);
        prepare();
    }

    void prepare() {
        try {
            String d;
            switch (type) {
                case Types.SOUND:
                    playData = Snd.dmxToWav(raw);
                    int rate = Snd.dmxRate(raw), n = Math.max(0, playData.length - 44);
                    d = String.format(Locale.US, "DMX  %d Hz  %.2f s", rate, n / (double) rate);
                    break;
                case Types.MUS: playData = Mus.toMidi(raw); ext = "mid"; d = "MUS → MIDI  (" + Fmt.size(playData.length) + ")"; break;
                case Types.MIDI: playData = raw; ext = "mid"; d = "MIDI"; break;
                case Types.WAV: playData = raw; d = "WAV"; break;
                default:
                    playData = raw;
                    ext = raw.length > 3 && raw[0] == 'O' ? "ogg" : raw.length > 3 && raw[0] == 'f' ? "flac" : "mp3";
                    d = ext.toUpperCase(Locale.ROOT);
            }
            info.setText(d + "\n" + Fmt.size(raw.length));
            tmp = new File(MainActivity.I.getCacheDir(), "play." + ext);
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(playData); }
        } catch (Exception x) {
            info.setText(L.t("bad_sound") + ": " + x.getMessage());
            playBtn.setEnabled(false);
        }
    }

    void toggle() {
        if (playing) { stop(); return; }
        try {
            mp = new MediaPlayer();
            mp.setDataSource(tmp.getPath());
            mp.prepare();
            sb.setMax(Math.max(1, mp.getDuration()));
            mp.setOnCompletionListener(m -> stop());
            mp.start(); playing = true;
            playBtn.setText("■  " + L.t("stop"));
            h.post(tick);
        } catch (Exception x) { Ui.toast(L.t("bad_sound")); stop(); }
    }

    void stop() {
        playing = false;
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) {} mp.release(); mp = null; }
        playBtn.setText("▶  " + L.t("play")); sb.setProgress(0);
    }

    void importReplace() {
        MainActivity.I.pick(false, uris -> {
            try {
                byte[] in = MainActivity.readUri(uris.get(0));
                byte[] out = (type == Types.SOUND && Types.sniff(in, in.length, 0) == Types.WAV) ? Snd.wavToDmx(in) : in;
                commit(out);
                MainActivity.I.reopen(this, a, e);
            } catch (Exception x) { Ui.toast(String.valueOf(x.getMessage())); }
        });
    }

    void menu(View v) {
        Ui.menu(MainActivity.I, v, new String[]{L.t("export_conv"), L.t("export_raw"), L.t("import_replace"), L.t("plugins")}, new Runnable[]{
                () -> export(e.name + "." + ext, playData),
                () -> export(Fmt.fileName(e, a), raw),
                this::importReplace,
                () -> Plugins.runOnBytes("render_audio", playData, e.name + "." + ext, (out) -> {
                    if (out != null) export(e.name + ".wav", out);
                })});
    }

    View view() { return root; }
    void close() { stop(); }
}
