#!/usr/bin/env bash
# ============================================================
#  setup_phone.sh — Wire your Android phone to the backend
# ============================================================
# Run this after plugging in your phone with USB debugging ON.
# It sets up ADB reverse port forwarding, builds the APK, and
# installs it — so the Android app reaches localhost:8000 on
# the laptop even over USB.
# ============================================================
set -euo pipefail

ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
JAVA_HOME="${JAVA_HOME:-$HOME/.jdks/openjdk-17}"
export PATH="$PATH:$ANDROID_HOME/platform-tools:$JAVA_HOME/bin"

echo "========================================"
echo " Vyavahaar — Phone Setup & APK Install"
echo "========================================"
echo ""

# ── 1. Check ADB ─────────────────────────────
echo "[1/4] Checking ADB..."
adb version
echo ""

# ── 2. Check device ──────────────────────────
echo "[2/4] Looking for connected device..."
adb devices
DEVICE_COUNT=$(adb devices 2>/dev/null | grep -c "device$" || true)

if [ "$DEVICE_COUNT" -eq 0 ]; then
  echo ""
  echo "❌ No Android device detected."
  echo ""
  echo "To connect your phone:"
  echo "  1. Connect via USB cable"
  echo "  2. On phone: Settings → Developer Options → USB Debugging → ON"
  echo "  3. Phone will ask 'Allow USB debugging from this computer?' → tap ALLOW"
  echo "  4. Run this script again"
  exit 1
fi

echo "✅ Device detected ($DEVICE_COUNT device(s))"
echo ""

# ── 3. ADB reverse port forwarding ───────────
echo "[3/4] Setting up ADB reverse port forwarding..."
adb reverse tcp:8000 tcp:8000
echo "✅ adb reverse tcp:8000 tcp:8000 done"
echo "   Phone can now reach backend at http://localhost:8000"
echo ""

# ── 4. Build + install APK ───────────────────
echo "[4/4] Building APK..."
cd "$(dirname "$0")/.."
cd android

export JAVA_HOME
export ANDROID_HOME
./gradlew assembleDebug 2>&1 | grep -E "BUILD|error:|warning:|FAIL|task :" | tail -20

APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK" ]; then
  SIZE=$(du -sh "$APK" | cut -f1)
  echo "✅ APK built: $APK ($SIZE)"
  echo "Installing to phone..."
  adb install -r "$APK"
  echo ""
  echo "✅ App installed! Launch 'Vyavahaar' on your phone."
  echo "   The app will use http://localhost:8000 (via ADB tunnel)"
else
  echo "❌ APK not found — check build output above"
  exit 1
fi

echo ""
echo "========================================"
echo " Done! Your phone is wired up."
echo ""
echo " Useful commands:"
echo "   Check ADB connection:  adb devices"
echo "   Re-run port forward:   adb reverse tcp:8000 tcp:8000"
echo "   See backend logs:      tail -f /tmp/uvicorn.log"
echo "   Re-install APK:        adb install -r android/app/build/outputs/apk/debug/app-debug.apk"
echo "========================================"
