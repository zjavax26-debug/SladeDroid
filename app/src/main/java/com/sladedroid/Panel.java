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
    void confirmClose(Runnable ok) {
        if (!dirty()) { ok.run(); return; }
        Ui.confirm(MainActivity.I, L.t("discard_q"), ok);
    }
}
