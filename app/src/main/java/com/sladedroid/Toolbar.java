package com.sladedroid;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import com.sladedroid.core.BtnPrefs;
import java.util.HashMap;
import java.util.Map;

/** Customizable bottom button bars (explorer / archive / text editor). Order and visibility live in preferences ("tb_<key>"). */
final class Toolbar {
    private Toolbar() {}
    static int rev = 0;      // bumped when the user saves a new layout; panels rebuild when they notice it

    interface Click { void on(View v); }

    static final class Tool {
        final int icon; final Click click, hold;
        Tool(int icon, Click click) { this(icon, click, null); }
        Tool(int icon, Click click, Click hold) { this.icon = icon; this.click = click; this.hold = hold; }
    }

    static final class Bar {
        final LinearLayout view; final HashMap<String, IconView> icons = new HashMap<>(); int count;
        Bar(LinearLayout v) { view = v; }
        void setIcon(String id, int icon) { IconView v = icons.get(id); if (v != null) v.setIcon(icon); }
        void show(boolean on) { view.setVisibility(on && count > 0 ? View.VISIBLE : View.GONE); }
    }

    static final String[] KEYS = {"explorer", "archive", "text"};

    static String[] all(String key) {
        switch (key) {
            case "archive": return new String[]{"filter", "add", "import", "save", "undo", "redo", "select_all", "info"};
            case "text": return new String[]{"find", "goto", "numbers", "wrap", "syntax", "save", "hex"};
            default: return new String[]{"search", "view", "add", "refresh", "recent", "select_all", "sort", "hidden", "rsearch", "home", "up"};
        }
    }

    static String[] defOn(String key) {
        switch (key) {
            case "archive": return new String[]{"filter", "add", "import", "save", "undo", "select_all"};
            case "text": return new String[]{"find", "goto", "numbers", "wrap", "save"};
            default: return new String[]{"search", "view", "add", "refresh", "recent", "select_all"};
        }
    }

    static int iconFor(String id) {
        switch (id) {
            case "search": case "find": return Icons.SEARCH;
            case "view": case "hex": return Icons.GRID;
            case "add": return Icons.PLUS;
            case "refresh": return Icons.REFRESH;
            case "recent": return Icons.HISTORY;
            case "select_all": return Icons.SELECT;
            case "sort": return Icons.SORT;
            case "hidden": return Icons.EYE;
            case "rsearch": return Icons.TREE;
            case "home": return Icons.HOME;
            case "up": return Icons.UP;
            case "filter": return Icons.FILTER;
            case "import": return Icons.IMPORT;
            case "save": return Icons.SAVE;
            case "undo": return Icons.UNDO;
            case "redo": return Icons.REDO;
            case "info": return Icons.INFO;
            case "goto": return Icons.HASH;
            case "numbers": return Icons.LIST;
            case "wrap": return Icons.ENTER;
            case "syntax": return Icons.CODE;
            default: return Icons.MENU;
        }
    }

    static String label(String id) { return L.t("tb_" + id); }

    /** Builds the bar from the saved layout; ids without a tool in the map are skipped. */
    static Bar build(Context c, String key, Map<String, Tool> tools) {
        LinearLayout row = new LinearLayout(c);
        row.setBackgroundColor(Theme.bar); row.setGravity(Gravity.CENTER_VERTICAL);
        Bar bar = new Bar(row);
        for (String id : BtnPrefs.enabled(Prefs.s("tb_" + key, ""), all(key), defOn(key))) {
            final Tool t = tools.get(id);
            if (t == null) continue;
            final String bid = id;
            IconView v = new IconView(c, t.icon, Theme.barText);
            v.setBackground(Ui.ripple(0));
            v.setContentDescription(label(bid));
            v.setOnClickListener(x -> t.click.on(x));
            v.setOnLongClickListener(x -> { if (t.hold != null) t.hold.on(x); else Ui.toast(label(bid)); return true; });
            row.addView(v, new LinearLayout.LayoutParams(0, Ui.dp(48), 1));
            bar.icons.put(id, v);
            bar.count++;
        }
        row.setVisibility(bar.count == 0 ? View.GONE : View.VISIBLE);
        return bar;
    }
}
