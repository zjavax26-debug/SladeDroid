#!/bin/sh
# Pruebas del núcleo en la JVM (sin Android). Uso:  sh core-tests/run.sh   (desde la carpeta SladeDroid)
set -e
OUT=${TMPDIR:-/tmp}/sladedroid-tests
rm -rf "$OUT" && mkdir -p "$OUT"
javac -d "$OUT" $(find app/src/main/java/com/sladedroid/core -name '*.java') core-tests/*.java
for t in CoreTest ZipTest SpriteTest FindTest SaveTest; do echo "== $t =="; java -cp "$OUT" $t | grep -v '^PASS' ; done
