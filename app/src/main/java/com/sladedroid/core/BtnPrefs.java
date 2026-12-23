package com.sladedroid.core;

import java.util.*;

/** Order + enabled flags of a customizable button bar, stored as "id:1,id:0,..." (unknown ids dropped, new ids appended). */
public final class BtnPrefs {
    private BtnPrefs() {}

    public static final class Item {
        public final String id; public boolean on;
        public Item(String id, boolean on) { this.id = id; this.on = on; }
    }

    public static ArrayList<Item> load(String saved, String[] all, String[] defOn) {
        HashSet<String> known = new HashSet<>(Arrays.asList(all)), on = new HashSet<>(Arrays.asList(defOn)), done = new HashSet<>();
        ArrayList<Item> r = new ArrayList<>();
        if (saved != null && !saved.trim().isEmpty()) {
            for (String p : saved.split(",")) {
                int c = p.indexOf(':');
                String id = (c < 0 ? p : p.substring(0, c)).trim();
                if (!known.contains(id) || !done.add(id)) continue;
                r.add(new Item(id, c < 0 || !p.substring(c + 1).trim().equals("0")));
            }
            for (String id : all) if (done.add(id)) r.add(new Item(id, on.contains(id)));   // buttons added by a newer version
        } else {
            for (String id : defOn) if (known.contains(id) && done.add(id)) r.add(new Item(id, true));
            for (String id : all) if (done.add(id)) r.add(new Item(id, false));
        }
        return r;
    }

    public static String save(List<Item> l) {
        StringBuilder sb = new StringBuilder();
        for (Item i : l) { if (sb.length() > 0) sb.append(','); sb.append(i.id).append(':').append(i.on ? '1' : '0'); }
        return sb.toString();
    }

    public static ArrayList<String> enabled(String saved, String[] all, String[] defOn) {
        ArrayList<String> r = new ArrayList<>();
        for (Item i : load(saved, all, defOn)) if (i.on) r.add(i.id);
        return r;
    }
}
