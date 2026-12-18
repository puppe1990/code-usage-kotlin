#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLS="$ROOT/.tools"
ANDROID_JAR="$TOOLS/android-34.jar"
JSON_JAR="$TOOLS/json-20240303.jar"
JUNIT_CP="$TOOLS/junit-4.13.2.jar:$TOOLS/hamcrest-core-1.3.jar"
KTLINT_JAR="$TOOLS/ktlint-cli-1.5.0-all.jar"
FAKER_CP="$TOOLS/kotlin-faker-1.16.2.jar:$TOOLS/icu4j-73.2.jar:$TOOLS/generex-1.0.2.jar:$TOOLS/automaton-1.11-8.jar"
KOTLINC_BIN="${KOTLINC:-$(command -v kotlinc || true)}"
if [ -n "$KOTLINC_BIN" ]; then
  KOTLIN_HOME_DIR="$(dirname "$(dirname "$(readlink -f "$KOTLINC_BIN")")")"
else
  KOTLIN_HOME_DIR=""
fi
KOTLIN_LIB="${KOTLIN_HOME_DIR}/lib"
if [ ! -f "$KOTLIN_LIB/kotlin-stdlib.jar" ]; then
  KOTLIN_LIB="/data/data/com.termux/files/usr/opt/kotlin/lib"
fi
KSTD="$KOTLIN_LIB/kotlin-stdlib.jar"
KREFLECT="$KOTLIN_LIB/kotlin-reflect.jar"
KOTLIN_OPTS=(-jvm-target 1.8 -nowarn)
