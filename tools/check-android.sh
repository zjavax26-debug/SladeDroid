#!/bin/sh
# Comprueba que TODA la app compila contra la API de Android (sin Gradle) y prueba el resaltador.
# Necesita un android.jar (stubs). Uso:  sh tools/check-android.sh [/ruta/android.jar]
# Si no pasas ruta, descarga android-34 de https://github.com/Sable/android-platforms.
set -e
JAR=${1:-${TMPDIR:-/tmp}/android-34.jar}
[ -f "$JAR" ] || curl -sL -o "$JAR" https://raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar
OUT=${TMPDIR:-/tmp}/sladedroid-app
rm -rf "$OUT" && mkdir -p "$OUT"
javac -Xlint:-options -source 11 -target 11 -cp "$JAR" -d "$OUT" $(find app/src/main/java -name '*.java')
echo "OK: la app compila contra $JAR"
javac -d "$OUT" -cp "$OUT:$JAR" core-tests/ui/HlTest.java
java -cp "$OUT:$JAR" com.sladedroid.HlTest | tail -1
