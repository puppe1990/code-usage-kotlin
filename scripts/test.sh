#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -euo pipefail
"$(cd "$(dirname "$0")" && pwd)/ensure-tools.sh"
source "$(cd "$(dirname "$0")" && pwd)/env.sh"
mkdir -p build/core-classes build/core-test-classes
rm -rf build/core-classes/* build/core-test-classes/*

echo "== compilando núcleo =="
kotlinc core/src/main/kotlin -classpath "$JSON_JAR" "${KOTLIN_OPTS[@]}" -d build/core-classes
echo "== compilando testes =="
kotlinc core/src/test/kotlin \
  -classpath "build/core-classes:$JSON_JAR:$JUNIT_CP:$KSTD:$KREFLECT:$FAKER_CP" \
  "${KOTLIN_OPTS[@]}" -d build/core-test-classes

TEST_CLASSES=()
while IFS= read -r file; do
  name="$(basename "$file" .kt)"
  TEST_CLASSES+=("com.gestaobem.codeusage.$name")
done < <(grep -rl '@Test' core/src/test/kotlin | sort)

echo "== rodando ${#TEST_CLASSES[@]} classes de teste =="
java -cp "build/core-classes:build/core-test-classes:$JSON_JAR:$JUNIT_CP:$KSTD:$KREFLECT:$FAKER_CP" \
  org.junit.runner.JUnitCore "${TEST_CLASSES[@]}"

echo "== rodando testes do bridge (node) =="
node --test "$ROOT"/bridge/test/*.test.mjs
