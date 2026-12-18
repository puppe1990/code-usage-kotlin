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
for pair in command-code:command_code grok:grok opencode:opencode codex:codex; do
  src="${pair%%:*}"
  dst="${pair##*:}"
  rsvg-convert -w 144 -h 144 "$ROOT/scripts/provider-icons/$src.svg" \
    -o "$ROOT/app/src/main/res/drawable-nodpi/ic_provider_$dst.png"
done
echo "assets: ic_launcher.png, widget_preview.png, ic_provider_*.png"
