package com.sladedroid.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.regex.Matcher;

/** Recursive search: names, file contents and entry names inside WAD / PK3 / ZIP archives. Pure Java (testable on the JVM). */
public final class Find {
    private Find() {}

    public static final int CONTAINS = 0, PREFIX = 1, SUFFIX = 2, WORDS = 3, REGEX = 4;
    public static final int T_ALL = 0, T_DIRS = 1, T_FILES = 2, T_IMAGES = 3, T_AUDIO = 4, T_VIDEO = 5, T_ARCHIVES = 6, T_TEXT = 7;
    public static final int MAX_HITS = 5000, MAX_DEPTH = 32;
    static final long MAX_CONTENT = 4L * 1024 * 1024;

    /** Case-insensitive matcher shared by the explorer filter bar and the recursive search. */
    public static final class Name {
        final int mode; final String text, low; final String[] words; final Pattern re;
        public final boolean valid;

        public Name(int mode, String text) {
            this.mode = mode;
            this.text = text == null ? "" : text.trim();
            this.low = this.text.toLowerCase(Locale.ROOT);
            Pattern p = null; boolean ok = true;
            if (mode == REGEX && !this.text.isEmpty()) {
                try { p = Pattern.compile(this.text, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); } catch (PatternSyntaxException e) { ok = false; }
            }
            re = p; valid = ok;
            words = mode == WORDS && !low.isEmpty() ? low.split("\\s+") : new String[0];
        }

        public boolean empty() { return text.isEmpty(); }

        /** Does a file / entry name match? An empty query matches everything. */
        public boolean ok(String s) {
            if (!valid) return false;
            if (text.isEmpty()) return true;
            switch (mode) {
                case PREFIX: return s.toLowerCase(Locale.ROOT).startsWith(low);
                case SUFFIX: return s.toLowerCase(Locale.ROOT).endsWith(low);
                case WORDS: { String l = s.toLowerCase(Locale.ROOT); for (String w : words) if (!l.contains(w)) return false; return true; }
                case REGEX: return re.matcher(s).find();
                default: return s.toLowerCase(Locale.ROOT).contains(low);
            }
        }

        /** Position of the first match inside a long text (prefix / suffix behave like "contains" here), or -1. */
        public int indexIn(String s) {
            if (!valid || text.isEmpty()) return -1;
            if (mode == REGEX) { Matcher m = re.matcher(s); return m.find() ? m.start() : -1; }
            String l = s.toLowerCase(Locale.ROOT);
            if (mode == WORDS) {
                int first = Integer.MAX_VALUE;
                for (String w : words) { int i = l.indexOf(w); if (i < 0) return -1; first = Math.min(first, i); }
                return first == Integer.MAX_VALUE ? -1 : first;
            }
            return l.indexOf(low);
        }
    }

    public static final class Query {
        public int mode, type;
        public String text = "";
        public boolean currentOnly, contents, inner, ignoreNoSearch, hidden;
        public long minSize = -1, maxSize = -1, before = -1, after = -1;   // bytes / epoch ms, -1 = not set
    }

    public static final class Hit {
        public File file;
        public String inner;          // entry name / path inside the archive, null for plain files
        public int index = -1;        // entry index inside the archive (inner hits)
        public long size, mtime;
        public boolean dir;
        public String note;           // "12: matching line" for content hits
    }

    public interface Sink { void hit(Hit h); void progress(int dirs, int files); }

    static HashSet<String> set(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }
    static final HashSet<String> IMG = set("png jpg jpeg gif bmp webp"), AUD = set("wav ogg mp3 mid midi mus flac opus m4a aac"),
            VID = set("mp4 m4v webm mkv 3gp mov avi"), TXT = set("txt cfg ini md lua json xml zs zsc acs dec deh bex html css js log csv yml yaml gldefs mapinfo decorate zscript");

    static String ext(String n) { int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }

    public static boolean typeOk(int t, File f, boolean dir) {
        switch (t) {
            case T_ALL: return true;
            case T_DIRS: return dir;
            case T_FILES: return !dir;
            default: break;
        }
        if (dir) return false;
        String x = ext(f.getName());
        switch (t) {
            case T_IMAGES: return IMG.contains(x);
            case T_AUDIO: return AUD.contains(x);
            case T_VIDEO: return VID.contains(x);
            case T_ARCHIVES: return Archive.looksLikeArchive(f.getName());
            case T_TEXT: return TXT.contains(x);
            default: return true;
        }
    }

    static boolean metaOk(Query q, long size, long mtime, boolean dir) {
        if (!dir) {
            if (q.minSize >= 0 && size < q.minSize) return false;
            if (q.maxSize >= 0 && size > q.maxSize) return false;
        } else if (q.minSize >= 0 || q.maxSize >= 0) return false;
        if (q.before >= 0 && mtime >= q.before) return false;
        if (q.after >= 0 && mtime < q.after) return false;
        return true;
    }

    /** Walks root (iteratively, loop-safe) and reports every match to sink. Stops on cancel or after MAX_HITS. */
    public static void run(File root, Query q, Sink sink, AtomicBoolean cancel) {
        Name nm = new Name(q.mode, q.text);
        if (!nm.valid) return;
        ArrayDeque<File> stack = new ArrayDeque<>();
        ArrayDeque<Integer> depth = new ArrayDeque<>();
        HashSet<String> seen = new HashSet<>();
        stack.push(root); depth.push(0);
        int dirs = 0, files = 0, hits = 0;
        while (!stack.isEmpty() && !cancel.get()) {
            File d = stack.pop();
            int dp = depth.pop();
            try { if (!seen.add(d.getCanonicalPath())) continue; } catch (IOException e) { continue; }
            File[] l = d.listFiles();
            if (l == null) continue;
            if (q.ignoreNoSearch) {
                boolean skip = false;
                for (File f : l) if (f.getName().equals(".nosearch")) { skip = true; break; }
                if (skip) continue;
            }
            dirs++;
            for (File f : l) {
                if (cancel.get()) return;
                String n = f.getName();
                if (!q.hidden && n.startsWith(".")) continue;
                boolean isDir = f.isDirectory();
                long len = isDir ? 0 : f.length(), lm = f.lastModified();
                if (isDir) {
                    if (!q.currentOnly && dp < MAX_DEPTH) { stack.push(f); depth.push(dp + 1); }
                    if (typeOk(q.type, f, true) && metaOk(q, 0, lm, true) && nm.ok(n) && !(nm.empty() && q.type != T_DIRS)) {
                        sink.hit(hit(f, null, -1, 0, lm, true, null));
                        if (++hits >= MAX_HITS) return;
                    }
                    continue;
                }
                if ((++files & 63) == 0) sink.progress(dirs, files);
                boolean meta = metaOk(q, len, lm, false), typed = typeOk(q.type, f, false);
                if (meta && typed && (nm.ok(n))) {
                    sink.hit(hit(f, null, -1, len, lm, false, null));
                    if (++hits >= MAX_HITS) return;
                } else if (q.contents && !nm.empty() && meta && typed && len > 0 && len <= MAX_CONTENT) {
                    String note = contentMatch(f, nm);
                    if (note != null) { sink.hit(hit(f, null, -1, len, lm, false, note)); if (++hits >= MAX_HITS) return; }
                }
                if (q.inner && !nm.empty() && meta && (q.type == T_ALL || q.type == T_FILES || q.type == T_ARCHIVES) && Archive.looksLikeArchive(n)) {
                    try {
                        Archive a = Archive.open(f);
                        for (int i = 0; i < a.entries.size(); i++) {
                            if (cancel.get()) return;
                            Entry e = a.entries.get(i);
                            String en = a.kind == Archive.ZIP ? e.path() : e.name;
                            if (nm.ok(en)) {
                                sink.hit(hit(f, en, i, e.size(), lm, false, null));
                                if (++hits >= MAX_HITS) return;
                            }
                        }
                    } catch (Exception | OutOfMemoryError ignored) { /* unreadable archive: skip */ }
                }
            }
        }
        sink.progress(dirs, files);
    }

    static Hit hit(File f, String inner, int idx, long size, long mtime, boolean dir, String note) {
        Hit h = new Hit();
        h.file = f; h.inner = inner; h.index = idx; h.size = size; h.mtime = mtime; h.dir = dir; h.note = note;
        return h;
    }

    /** "line: text" of the first match if the file looks like text, else null. */
    static String contentMatch(File f, Name nm) {
        try (InputStream in = new FileInputStream(f)) {
            byte[] head = new byte[512];
            int n = in.read(head);
            if (n <= 0 || !Types.looksText(Arrays.copyOf(head, n))) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream((int) Math.min(f.length(), MAX_CONTENT) + 16);
            bo.write(head, 0, n);
            byte[] buf = new byte[65536]; int k;
            while ((k = in.read(buf)) > 0 && bo.size() <= MAX_CONTENT) bo.write(buf, 0, k);
            String s = new String(bo.toByteArray(), StandardCharsets.UTF_8);
            int i = nm.indexIn(s);
            if (i < 0) return null;
            int line = 1;
            for (int p = 0; p < i; p++) if (s.charAt(p) == '\n') line++;
            int ls = s.lastIndexOf('\n', i) + 1, le = s.indexOf('\n', i);
            if (le < 0) le = s.length();
            return line + ": " + s.substring(ls, Math.min(le, ls + 120)).trim();
        } catch (IOException e) {
            return null;
        }
    }
}
