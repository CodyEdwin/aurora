#!/usr/bin/env bash
# Verifies the Android debug APK: package identity, SDK levels, GLES 3.0 feature, native libs and assets.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-$ROOT/android/build/outputs/apk/debug/android-debug.apk}"
AAPT2="${AAPT2:-/root/android-sdk/build-tools/35.0.1/aapt2}"
if [ ! -f "$APK" ]; then
  echo "APK not found: $APK (run ./gradlew :android:assembleDebug)" >&2
  exit 1
fi
echo "== aapt2 badging =="
BADGING="$("$AAPT2" dump badging "$APK")"
echo "$BADGING" | grep -E "^package:|^sdkVersion:|^targetSdkVersion:|uses-feature: name='android.hardware.opengles" | head -8
echo "$BADGING" | grep -q "package: name='com.codyedwin.aurora'" || { echo "FAIL: wrong package name" >&2; exit 1; }
echo "$BADGING" | grep -qE "(minSdkVersion|sdkVersion):'24'" || { echo "FAIL: minSdk is not 24" >&2; exit 1; }
echo "$BADGING" | grep -q "uses-gl-es: '0x30000'" || { echo "FAIL: GLES 3.0 feature missing" >&2; exit 1; }
echo "$BADGING" | grep -q "native-code: 'arm64-v8a' 'armeabi-v7a'" || { echo "FAIL: native ABIs missing" >&2; exit 1; }

echo "== contents (native libs + generated assets) =="
LISTING="$(unzip -l "$APK")"
for required in \
  "lib/arm64-v8a/libgdx.so" \
  "lib/armeabi-v7a/libgdx.so" \
  "assets/shaders/lighting.frag" \
  "assets/shaders/common/sky.glsl" \
  "assets/generated/models/starship_aurora.glb" \
  "assets/generated/models/ship_grav.glb" \
  "assets/generated/models/ship_shield_cargo.glb" \
  "assets/generated/models/sentinel_frame.glb" \
  "assets/generated/textures/hull_panel_albedo.png" \
  "assets/generated/materials/materials.json" \
  "assets/generated/ui/ui_font.png"; do
  if ! echo "$LISTING" | grep -q " $required$"; then
    echo "FAIL: missing $required in APK" >&2
    exit 1
  fi
  echo "  ok  $required"
done
SIZE="$(du -h "$APK" | cut -f1)"
COUNT="$(echo "$LISTING" | grep -c "assets/generated/" || true)"
echo "APK: $APK ($SIZE, $COUNT generated asset entries)"
echo "VERIFY-APK: PASS"
