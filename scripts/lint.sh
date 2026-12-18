#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
"$DIR/ensure-tools.sh"
source "$DIR/env.sh"
FILES=()
while IFS= read -r file; do
  FILES+=("$file")
done < <(find "$ROOT/core/src" "$ROOT/app/src" -name '*.kt' | sort)
if [ "${#FILES[@]}" -eq 0 ]; then
  echo "nenhum arquivo Kotlin encontrado; esperado core/src e app/src com *.kt" >&2
  exit 1
fi
java -jar "$KTLINT_JAR" "${FILES[@]}"
