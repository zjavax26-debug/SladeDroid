package com.sladedroid;
public class HlTest {
  static int fails = 0;
  static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }
  static boolean has(int[] r, int st, int en) { for (int i = 0; i + 2 < r.length; i += 3) if (r[i] == st && r[i+1] == en) return true; return false; }
  public static void main(String[] a) {
    String code = "// comment\nclass Foo : Actor {\n  int x = 0x1F; string s = \"hi \\\" there\";\n  /* block\n spans */ bool b;\n}\n#include \"x.acs\"\n";
    int[] r = Hl.scan(code, Hl.CODE);
    check(has(r, 0, 10), "line comment 0..10");
    check(has(r, 11, 16), "keyword 'class'");
    int cs = code.indexOf("0x1F"); check(has(r, cs, cs + 4), "hex number");
    int ss = code.indexOf("\"hi"); int se = code.indexOf("there\"") + 6; check(has(r, ss, se), "string with escaped quote");
    int bs = code.indexOf("/*"); int be = code.indexOf("*/") + 2; check(has(r, bs, be), "block comment across lines");
    int ps = code.indexOf("#include"); check(has(r, ps, code.indexOf("\n", ps)), "preprocessor line");
    String deh = "Patch File for DeHackEd v3.0\n# comment\nThing 1 (Player)\nHit points = 100\nFrame 2\n";
    int[] d = Hl.scan(deh, Hl.DEH);
    check(has(d, 29, 38), "DEH comment");
    int ts = deh.indexOf("Thing"); check(has(d, ts, deh.indexOf("\n", ts)), "DEH 'Thing' header line");
    int hs = deh.indexOf("Hit"); check(has(d, hs, deh.indexOf("=", hs)), "DEH key before '='");
    check(Hl.mode("DEHACKED") == Hl.DEH && Hl.mode("zscript.txt") == Hl.NONE && Hl.mode("ZSCRIPT") == Hl.CODE && Hl.mode("x.acs") == Hl.CODE && Hl.mode("readme.txt") == Hl.NONE && Hl.mode("a.bex") == Hl.DEH, "mode by name");
    StringBuilder big = new StringBuilder(); for (int i = 0; i < 50000; i++) big.append("int a").append(i).append(" = ").append(i).append("; // c\n");
    long t = System.nanoTime(); int[] br = Hl.scan(big, Hl.CODE); long ms = (System.nanoTime() - t) / 1000000;
    check(br.length > 0 && ms < 1500, "scan 50k lines in " + ms + " ms");
    System.out.println(fails == 0 ? "HL OK" : "HL FAILED");
  }
}
