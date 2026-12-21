import com.sladedroid.core.*;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
public class Dump { public static void main(String[] a) throws Exception {
  for (File f : new File(".").listFiles()) { if (!f.getName().endsWith(".zip")) continue;
    Archive ar = Archive.open(f);
    StringBuilder sb = new StringBuilder();
    for (Entry e : ar.entries) { byte[] d = e.data(); CRC32 c = new CRC32(); c.update(d); sb.append(e.path()).append('\t').append(d.length).append('\t').append(c.getValue()).append('\n'); }
    // also re-save and re-read
    File o = new File(f.getName() + ".out"); ar.save(o);
    Archive r2 = Archive.open(o); StringBuilder s2 = new StringBuilder();
    for (Entry e : r2.entries) { byte[] d = e.data(); CRC32 c = new CRC32(); c.update(d); s2.append(e.path()).append('\t').append(d.length).append('\t').append(c.getValue()).append('\n'); }
    try (PrintWriter w = new PrintWriter(f.getName() + ".txt")) { w.print(sb); }
    try (PrintWriter w = new PrintWriter(f.getName() + ".re.txt")) { w.print(s2); }
  }
}}
