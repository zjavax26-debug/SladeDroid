package com.sladedroid;

import android.view.View;

/** A tab: explorer, archive, or entry viewer. */
abstract class Panel {
    String title = "";
    abstract View view();
    String label() { return title; }
    void onShow() {}
    void onHide() {}
    boolean back() { return false; }
    boolean dirty() { return false; }
    void close() {}

    /** Label without the "modified" dot. */
    static String plain(String s) { return s.endsWith(" •") ? s.substring(0, s.length() - 2) : s; }

    /** Writes the pending changes, then runs ok. ok is NOT run if saving failed or was cancelled. Every panel that can be dirty overrides it. */
    void saveThen(Runnable ok) { ok.run(); }

    /** Closing a tab with unsaved work: the same Save / Don't save / Cancel question everywhere. */
    void confirmClose(Runnable ok) {
        if (!dirty()) { ok.run(); return; }
        Ui.unsaved(MainActivity.I, L.f("unsaved_name", plain(label())), () -> saveThen(ok), ok);
    }
}
