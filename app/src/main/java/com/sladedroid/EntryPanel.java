package com.sladedroid;

import com.sladedroid.core.*;
import java.io.*;

/** Base class of all single-entry viewers/editors. */
abstract class EntryPanel extends Panel {
    final Archive a; final Entry e;

    EntryPanel(Archive a, Entry e) { this.a = a; this.e = e; title = e.name; }

    void commit(byte[] d) {
        if (a != null) a.pushUndo();
        e.set(d);
        if (a != null) a.modified = true;
        if (e.backing != null) {
            try {
                if (Prefs.b("backup_bk", true) && e.backing.exists()) {            // safe overwrite: keep the previous version as name.bk
                    File bk = Archive.backupName(e.backing);
                    try (InputStream in = new FileInputStream(e.backing); OutputStream o = new FileOutputStream(bk)) {
                        byte[] b = new byte[65536]; int k;
                        while ((k = in.read(b)) > 0) o.write(b, 0, k);
                    }
                    Ui.toast(L.f("backup_saved", bk.getName()));
                }
                try (FileOutputStream o = new FileOutputStream(e.backing)) { o.write(d); }
            }
            catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); return; }
        }
        Ui.toast(L.t("saved"));
        MainActivity.I.refreshTabs();
    }

    void export(String name, byte[] d) { MainActivity.writeExport(a, name, d); }
}
