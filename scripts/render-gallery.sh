#!/usr/bin/env bash
# Renders the deterministic screenshot gallery (world vistas + gameplay/HUD/menu scripts) with the
# headless GL harness. Usage: scripts/render-gallery.sh [outDir] [width] [height]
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
export DISPLAY="${DISPLAY:-:1}"
cd "$ROOT"
# World vistas (no HUD).
for view in outpost title dawn_expanse cobalt_flats lake wreck monolith overview; do
  ./gradlew --console=plain -q :desktop:run --args="--view $view --shot $OUT/$view.png --width $W --height $H --frames 6" 2>&1 | grep -E "Aurora\] SHOT|Exception|error:" || true
done
# Gameplay / HUD / menu scripted scenarios.
for script in title hud combat scanner inventory pause victory death host join direct sandbox shipyard crafting orbit orbit_combat orbit_cockpit orbit_interior orbit_dock orbit_power star_map jump orbit_mining planet_surface outpost_v2 background_select career career_skills crew market contraband_scan colonist_outpost field_guide fleet interior_loot star_map_moon traffic_comms traffic_lanes outpost_rigs; do
  ./gradlew --console=plain -q :desktop:run --args="--script $script --shot $OUT/game_$script.png --width $W --height $H --frames 4" 2>&1 | grep -E "Aurora\] SHOT|Exception|error:" || true
done
