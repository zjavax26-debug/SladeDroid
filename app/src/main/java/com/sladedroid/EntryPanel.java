package com.sladedroid;

import com.sladedroid.core.*;
import java.io.FileOutputStream;
import java.io.IOException;

/** Base class of all single-entry viewers/editors. */
abstract class EntryPanel extends Panel {
    final Archive a; final Entry e;

    EntryPanel(Archive a, Entry e) { this.a = a; this.e = e; title = e.name; }

    void commit(byte[] d) {
        e.set(d);
        if (a != null) a.modified = true;
        if (e.backing != null) {
            try (FileOutputStream o = new FileOutputStream(e.backing)) { o.write(d); }
            catch (IOException x) { Ui.toast(String.valueOf(x.getMessage())); return; }
        }
        Ui.toast(L.t("saved"));
        MainActivity.I.refreshTabs();
    }

    void export(String name, byte[] d) { MainActivity.writeExport(a, name, d); }
}
