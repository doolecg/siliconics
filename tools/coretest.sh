#!/bin/sh
# Compiles and tests only the named core packages, so work on one package is not stopped by another.
# Usage: tools/coretest.sh net [cable ...]     (no names: root package only)
set -e
cd "$(dirname "$0")/.."
J=build/coretest; mkdir -p "$J"
JAR="$J/junit.jar"
[ -f "$JAR" ] || curl -sSfo "$JAR" https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.13.4/junit-platform-console-standalone-1.13.4.jar
OUT="$J/$(echo "root $*" | tr ' ' _)-$$"; mkdir -p "$OUT"; trap 'rm -rf "$OUT"' EXIT
R=dev/siliconics/core
for s in main test; do
  ls core/src/$s/java/$R/*.java
  for p in "$@"; do find "core/src/$s/java/$R/$p" -name '*.java' 2>/dev/null; done
done > "$OUT/files"
javac --release 21 -Xlint:all -encoding UTF-8 -cp "$JAR" -d "$OUT/c" $(cat "$OUT/files")
java -jar "$JAR" execute --disable-banner --details=tree --class-path "$OUT/c" --scan-class-path "$OUT/c"
