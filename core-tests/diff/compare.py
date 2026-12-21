import json, sys
exp = json.load(open("exp.json")); bad = 0
for fn, ents in exp.items():
    want = sorted([tuple(e) for e in ents if e[0] and not e[0].endswith("/")], key=lambda t: t[0].lower())
    for suf in (".txt", ".re.txt"):
        got = [(n, int(s), int(c)) for n, s, c in (l.split("\t") for l in open(fn + suf, encoding="utf-8").read().split("\n") if l)]
        if sorted(got) != sorted(want): bad += 1; print("MISMATCH", fn, suf)
        for n in set(x[0] for x in want):
            if [g for g in got if g[0] == n] != [w for w in want if w[0] == n]: bad += 1; print("ORDER", fn, suf, n)
print("ZIPs comparados:", len(exp), "x 2 | problemas:", bad); sys.exit(1 if bad else 0)
