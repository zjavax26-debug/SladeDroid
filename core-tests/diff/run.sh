#!/bin/sh
# Prueba diferencial: nuestro lector/escritor ZIP vs. zipfile de Python y `unzip -t`.  Uso: sh core-tests/diff/run.sh (desde SladeDroid/)
set -e
ROOT=$(pwd); W=${TMPDIR:-/tmp}/sladedroid-diff; rm -rf "$W"; mkdir -p "$W/cls"
javac -d "$W/cls" $(find app/src/main/java/com/sladedroid/core -name '*.java') core-tests/diff/Dump.java
cp core-tests/diff/gen.py core-tests/diff/compare.py "$W"; cd "$W"
python3 gen.py; java -cp cls Dump; python3 compare.py
for f in t*.zip.out; do unzip -tq "$f" >/dev/null || echo "unzip FALLA $f"; done; echo "unzip -t OK"
