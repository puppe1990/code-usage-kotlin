#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TOOLS="$ROOT/.tools"
mkdir -p "$TOOLS"
fetch() {
  local name="$1" url="$2"
  if [ ! -s "$TOOLS/$name" ]; then
    echo "baixando $name..." >&2
    curl -fsSL -o "$TOOLS/$name" "$url"
  fi
}
fetch android-34.jar https://raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar
fetch junit-4.13.2.jar https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar
fetch hamcrest-core-1.3.jar https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar
fetch json-20240303.jar https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar
fetch ktlint-cli-1.5.0-all.jar https://repo1.maven.org/maven2/com/pinterest/ktlint/ktlint-cli/1.5.0/ktlint-cli-1.5.0-all.jar
fetch kotlin-faker-1.16.2.jar https://repo1.maven.org/maven2/io/github/serpro69/kotlin-faker/1.16.2/kotlin-faker-1.16.2.jar
fetch icu4j-73.2.jar https://repo1.maven.org/maven2/com/ibm/icu/icu4j/73.2/icu4j-73.2.jar
fetch generex-1.0.2.jar https://repo1.maven.org/maven2/com/github/mifmif/generex/1.0.2/generex-1.0.2.jar
fetch automaton-1.11-8.jar https://repo1.maven.org/maven2/dk/brics/automaton/automaton/1.11-8/automaton-1.11-8.jar
