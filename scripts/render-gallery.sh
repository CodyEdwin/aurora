#!/usr/bin/env bash
# Renders the deterministic screenshot gallery with the headless GL harness (software rasterizer friendly).
# Usage: scripts/render-gallery.sh [outDir] [width] [height]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${1:-$ROOT/docs/screenshots}"
W="${2:-1280}"
H="${3:-720}"
mkdir -p "$OUT"
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/tmp/opencode/xdg}"
mkdir -p "$XDG_RUNTIME_DIR" && chmod 700 "$XDG_RUNTIME_DIR"
if ! pgrep -x weston >/dev/null 2>&1; then
  setsid nohup weston --backend=headless --xwayland --socket=wl-headless --width=1280 --height=720 >"$XDG_RUNTIME_DIR/weston.log" 2>&1 < /dev/null &
  sleep 3
fi
# Find the Xwayland display exported by weston (usually :1).
export DISPLAY="${DISPLAY:-:1}"
cd "$ROOT"
for view in outpost title dawn_expanse cobalt_flats wreck monolith lake overview; do
  ./gradlew --console=plain -q :desktop:run --args="--view $view --shot $OUT/$view.png --width $W --height $H --frames 6" 2>&1 | grep -E "Aurora\] (SHOT|STATS)|Exception|error:" || true
done
