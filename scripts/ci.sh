#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
"$DIR/test.sh"
"$DIR/build-apk.sh"
