#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if ! command -v rsvg-convert >/dev/null 2>&1; then
  echo "rsvg-convert não encontrado (pkg install librsvg)" >&2
  exit 1
fi
rsvg-convert -w 192 -h 192 "$ROOT/scripts/icon.svg" -o "$ROOT/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
rsvg-convert -w 912 -h 138 "$ROOT/scripts/widget-preview.svg" -o "$ROOT/app/src/main/res/drawable/widget_preview.png"
echo "icon: app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
echo "widget preview: app/src/main/res/drawable/widget_preview.png"
