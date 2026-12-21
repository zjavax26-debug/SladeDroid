package com.sladedroid;

import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.File;

/** Video player tab (framework VideoView + MediaController): MP4/M4V/WebM/MKV/3GP/MOV... whatever the device decoders support. */
class VideoPanel extends Panel {
    final MainActivity c = MainActivity.I;
    final File file; final Uri uri;
    final FrameLayout root;
    final VideoView vv;
    final LinearLayout errBox;
    int pos; boolean playing = true, loop;

    static boolean isVideo(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".mp4") || n.endsWith(".m4v") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".3gp") || n.endsWith(".3g2")
                || n.endsWith(".mov") || n.endsWith(".avi") || n.endsWith(".ts") || n.endsWith(".flv") || n.endsWith(".wmv") || n.endsWith(".mpg") || n.endsWith(".mpeg");
    }

    VideoPanel(File f) { this(f, Uri.fromFile(f), f.getName()); }

    /** content:// videos from other apps are played in place (no multi-GB copy into the cache). */
    VideoPanel(Uri u, String name) { this(null, u, name); }

    private VideoPanel(File f, Uri u, String name) {
        file = f; uri = u; title = name;
        root = new FrameLayout(c); root.setBackgroundColor(0xFF000000);
        vv = new VideoView(c);
        root.addView(vv, new FrameLayout.LayoutParams(Ui.MP, Ui.MP, Gravity.CENTER));
        MediaController mc = new MediaController(c);
        mc.setAnchorView(vv);
        vv.setMediaController(mc);
        vv.setKeepScreenOn(true);
        vv.setOnPreparedListener((MediaPlayer mp) -> { mp.setLooping(loop); if (pos > 0) vv.seekTo(pos); if (playing) vv.start(); });
        vv.setOnCompletionListener(mp -> { playing = false; pos = 0; });

        TextView more = Ui.ibtn(c, "⋮", v -> menu(v));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44), Gravity.TOP | Gravity.END);
        lp.setMargins(0, Ui.dp(4), Ui.dp(4), 0);
        more.setBackgroundColor(0x66000000); more.setTextColor(0xFFFFFFFF);
        root.addView(more, lp);

        errBox = new LinearLayout(c); errBox.setOrientation(LinearLayout.VERTICAL); errBox.setGravity(Gravity.CENTER); errBox.setVisibility(View.GONE);
        errBox.setBackgroundColor(0xDD000000);
        TextView et = Ui.tv(c, L.t("video_err"), 16, 0xFFFFFFFF); et.setGravity(Gravity.CENTER); et.setPadding(Ui.dp(24), 0, Ui.dp(24), Ui.dp(12));
        errBox.addView(et);
        TextView ext = Ui.btn(c, L.t("open_with"), v -> external());
        ext.setTextColor(0xFF64B5F6);
        errBox.addView(ext);
        root.addView(errBox, new FrameLayout.LayoutParams(Ui.MP, Ui.MP));
        vv.setOnErrorListener((mp, what, extra) -> { errBox.setVisibility(View.VISIBLE); return true; });

        vv.setVideoURI(u);
    }

    View view() { return root; }

    void onShow() { if (errBox.getVisibility() != View.VISIBLE && playing) { if (pos > 0) vv.seekTo(pos); vv.start(); } }

    void onHide() {
        try { pos = vv.getCurrentPosition(); playing = vv.isPlaying(); vv.pause(); } catch (RuntimeException ignored) {}
    }

    void close() { try { vv.stopPlayback(); } catch (RuntimeException ignored) {} }

    void external() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(file != null ? ShareProvider.uri(file) : uri, "video/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(Intent.createChooser(i, L.t("open_with")));
        } catch (Exception x) { Ui.toast(L.t("no_app")); }
    }

    void menu(View v) {
        Ui.menu(c, v, new String[]{L.t("open_with"), (loop ? "☑ " : "☐ ") + L.t("loop"), L.t("info")}, new Runnable[]{
                this::external,
                () -> loop = !loop,
                () -> Ui.info(c, title, (file != null ? file.getPath() + "\n" + Fmt.size(file.length()) : uri.toString()) + "\n" + (vv.getDuration() > 0 ? vv.getDuration() / 1000 + " s" : ""))});
    }
}
