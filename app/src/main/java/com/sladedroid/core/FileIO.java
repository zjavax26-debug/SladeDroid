package com.sladedroid.core;

import java.io.*;

/**
 * Safe file replacement used for every write the app does to a user's file (archives and standalone files):
 * write a hidden temp file next to the target, flush it to disk, then swap it in with rename(2), which replaces the
 * target atomically. The old file is therefore intact until the new one is complete, so a crash, a full disk or a
 * write error can never leave a half-written WAD / PK3 behind - no ".bk" copies needed.
 */
public final class FileIO {
    private FileIO() {}

    static File tempFor(File dst) { return new File(dst.getParentFile(), "." + dst.getName() + "." + Long.toHexString(System.nanoTime()) + ".sdtmp"); }
    static File sideFor(File dst) { return new File(dst.getParentFile(), "." + dst.getName() + ".sdold"); }

    /**
     * Before writing: creates the folder, finishes or cleans up what an interrupted save left behind and checks the
     * free space, so problems are reported at once instead of after minutes of writing.
     */
    public static void prepare(File dst, long need) throws IOException {
        File dir = dst.getParentFile();
        if (dir == null) throw new ArchiveError("readonly", dst.getName());
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new ArchiveError("readonly", dir.getPath());
        if (dst.isDirectory()) throw new ArchiveError("replace", dst.getName());
        File side = sideFor(dst);
        if (side.exists()) { if (!dst.exists()) side.renameTo(dst); else side.delete(); }    // crash while swapping: the old file is the real one
        File[] l = dir.listFiles();
        String pre = "." + dst.getName() + ".";
        if (l != null) for (File f : l) if (f.getName().startsWith(pre) && f.getName().endsWith(".sdtmp")) f.delete();
        long free = dir.getUsableSpace();
        if (free > 0 && free < need + (need >> 4) + (4L << 20)) throw new ArchiveError("space", dir.getPath());
    }

    /** Opens the temp file for writing; a refusal means the folder is read-only (or not ours). */
    public static FileOutputStream create(File tmp) throws IOException {
        try { return new FileOutputStream(tmp); }
        catch (FileNotFoundException x) { throw new ArchiveError("readonly", String.valueOf(tmp.getParent())); }
    }

    /** Forces written data to the storage. A file system that cannot do it is not an error. */
    public static void sync(File f) {
        try (FileInputStream in = new FileInputStream(f)) { in.getFD().sync(); } catch (IOException ignored) { }
    }

    /** Moves tmp over dst. rename() replaces atomically; if the file system refuses, swap through a side name and roll back on failure. */
    public static void install(File tmp, File dst) throws IOException {
        if (tmp.renameTo(dst)) return;
        File side = sideFor(dst);
        if (dst.exists()) {
            side.delete();
            if (!dst.renameTo(side)) throw new ArchiveError("replace", dst.getName());
            if (tmp.renameTo(dst)) { side.delete(); return; }
            side.renameTo(dst);
        }
        throw new ArchiveError("replace", dst.getName());
    }

    /** Atomic replacement of a whole (small) file. */
    public static void writeAtomic(File dst, byte[] data) throws IOException {
        dst = dst.getAbsoluteFile();
        prepare(dst, data.length);
        File tmp = tempFor(dst);
        try {
            try (FileOutputStream o = create(tmp)) { o.write(data); }
            sync(tmp);
            install(tmp, dst);
        } catch (IOException | RuntimeException x) {
            tmp.delete();
            throw x;
        }
    }

    public static byte[] readAll(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream((int) Math.min(Math.max(f.length(), 16), 1 << 26));
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toByteArray();
        }
    }
}
