#!/usr/bin/env bash
# Aurora headless verification: GLES shader check + deterministic software-GL renders (world vistas
# and scripted gameplay scenarios) + image QC + unit tests.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/verify"
mkdir -p "$OUT"
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/tmp/opencode/xdg}"
mkdir -p "$XDG_RUNTIME_DIR" && chmod 700 "$XDG_RUNTIME_DIR"
if ! pgrep -x weston >/dev/null 2>&1; then
  setsid nohup weston --backend=headless --xwayland --socket=wl-headless --width=1280 --height=720 >"$XDG_RUNTIME_DIR/weston.log" 2>&1 < /dev/null &
  sleep 3
fi
export DISPLAY="${DISPLAY:-:1}"
cd "$ROOT"

echo "== 1. Shader compilation under real GLES 3.0 (EGL surfaceless) =="
./gradlew --console=plain -q :tools:glslcheck:run

echo "== 2. Fresh headless smoke renders (llvmpipe, 1120x630) =="
: > "$OUT/benchmark.txt"
for view in outpost monolith; do
  ./gradlew --console=plain -q :desktop:run --args="--view $view --shot $OUT/smoke_$view.png --width 1120 --height 630 --frames 4" 2>&1 \
    | grep -E "Aurora\] (SHOT|STATS)" | tee -a "$OUT/benchmark.txt"
done
for script in hud combat scanner orbit orbit_interior star_map orbit_mining planet_surface; do
  ./gradlew --console=plain -q :desktop:run --args="--script $script --shot $OUT/smoke_$script.png --width 1120 --height 630 --frames 3" 2>&1 \
    | grep -E "Aurora\] (SHOT|STATS)" | tee -a "$OUT/benchmark.txt"
done

echo "== 3. Image QC: gallery (vistas + gameplay) + fresh smoke renders =="
java "$ROOT/tools/qc/ImgCheck.java" "$ROOT/docs/screenshots" "$OUT" | tee "$OUT/qc-report.txt"

echo "== 4. Unit + simulation tests =="
./gradlew --console=plain test

echo "VERIFY-HEADLESS: PASS"
