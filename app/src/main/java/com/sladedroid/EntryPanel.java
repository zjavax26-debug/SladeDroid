package com.sladedroid;

import com.sladedroid.core.*;
import java.io.*;

/** Base class of all single-entry viewers/editors. */
abstract class EntryPanel extends Panel {
    final Archive a; final Entry e;

    EntryPanel(Archive a, Entry e) { this.a = a; this.e = e; title = e.name; }

    /**
     * Stores the edited bytes. Entry of an archive: replaces the entry in memory (undoable) and marks the archive modified;
     * the archive is written to disk by its own Save. Standalone file: replaced on disk right away, atomically.
     * Returns false (and keeps the editor dirty) if the file could not be written.
     */
    boolean commit(byte[] d) {
        if (e.backing != null) {
            try { FileIO.writeAtomic(e.backing, d); }
            catch (IOException x) { Ui.info(MainActivity.I, L.t("save_fail"), Ui.err(x)); return false; }
        }
        if (a != null) { a.pushUndo(); a.modified = true; }
        e.set(d);
        Ui.toast(L.t(a != null ? "applied" : "saved"));
        MainActivity.I.refreshTabs();
        return true;
    }

    /** "Save archive to file" from inside an editor: applies this editor's pending edits, then writes the whole archive. */
    void saveArchive() { saveThen(() -> { if (a != null) MainActivity.I.saveArchiveOf(a); }); }

    void export(String name, byte[] d) { MainActivity.writeExport(a, name, d); }
}
