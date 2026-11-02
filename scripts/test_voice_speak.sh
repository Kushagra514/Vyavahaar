#!/usr/bin/env bash
# ============================================================
#  test_voice_speak.sh — Vyavahaar end-to-end voice API test
# ============================================================
# Usage:
#   ./scripts/test_voice_speak.sh                           # default: Satsang query
#   ./scripts/test_voice_speak.sh "Cab book karo"
#   ./scripts/test_voice_speak.sh "Show me events today"
#   BACKEND_URL=http://192.168.1.5:8000 ./scripts/test_voice_speak.sh "..."
# ============================================================
set -euo pipefail

BASE="${BACKEND_URL:-http://localhost:8000}"
TRANSCRIPT="${1:-Mujhe aaj ke satsang dikhao}"

echo "========================================"
echo " Vyavahaar Voice Test"
echo " Backend  : $BASE"
echo " Transcript: $TRANSCRIPT"
echo "========================================"
echo ""

# ── Step 1: Check backend is up ──────────────
echo "[0/3] Checking backend..."
if ! curl -sf "$BASE/health" > /dev/null; then
  echo "❌ Backend not reachable at $BASE"
  echo "   Start it: cd ~/Downloads/Vyavaahar/backend && source venv/bin/activate && uvicorn app.main:app --host 0.0.0.0 --port 8000"
  exit 1
fi
echo "✅ Backend is up"
echo ""

# ── Step 2: Auth ─────────────────────────────
echo "[1/3] Authenticating (dev OTP)..."
curl -sf -X POST "$BASE/api/v1/auth/request-otp" \
  -H "Content-Type: application/json" \
  -d '{"phone_number": "+919876543210"}' | python3 -m json.tool

VERIFY_RESP=$(curl -sf -X POST "$BASE/api/v1/auth/verify-otp" \
  -H "Content-Type: application/json" \
  -d '{"phone_number": "+919876543210", "otp_code": "123456"}')

TOKEN=$(echo "$VERIFY_RESP" | python3 -c "import sys,json; print(json.load(sys.stdin)['access_token'])" 2>/dev/null || echo "")
if [ -z "$TOKEN" ]; then
  echo "❌ Auth failed: $VERIFY_RESP"
  exit 1
fi
echo "✅ Token: ${TOKEN:0:25}..."
echo ""

# ── Step 3: Send voice command ────────────────
echo "[2/3] Sending voice command..."
RESULT=$(curl -sf -X POST "$BASE/api/v1/assistant/process-command" \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d "{\"transcript\": \"$TRANSCRIPT\", \"detected_language\": \"hi\"}" 2>/dev/null)

echo "[3/3] Full API response:"
echo "$RESULT" | python3 -m json.tool

# Extract fields
FEEDBACK=$(echo "$RESULT" | python3 -c "
import sys, json
d = json.load(sys.stdin)
fb = d.get('spoken_feedback') or ''
print(fb if fb.strip() else 'Jawab nahi mila. Dobara prayas karein.')
" 2>/dev/null || echo "Parse error")

INTENT=$(echo "$RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin).get('intent','unknown'))" 2>/dev/null)
CONFIRM=$(echo "$RESULT" | python3 -c "
import sys, json
d = json.load(sys.stdin)
tc = d.get('tool_call') or {}
print('YES ⚠️' if tc.get('requires_confirmation') else 'No')
" 2>/dev/null)

echo ""
echo "========================================"
echo "  Intent      : $INTENT"
echo "  Confirmation: $CONFIRM"
echo "  Feedback    : $FEEDBACK"
echo "========================================"

# ── Speak the response ────────────────────────
echo ""
echo "Speaking response..."
if command -v espeak-ng &>/dev/null; then
  espeak-ng -v hi+f3 -s 120 -a 180 "$FEEDBACK" 2>/dev/null || espeak-ng "$FEEDBACK"
elif command -v espeak &>/dev/null; then
  espeak -v hi "$FEEDBACK" 2>/dev/null || espeak "$FEEDBACK"
elif command -v say &>/dev/null; then
  say "$FEEDBACK"
else
  echo "(No TTS found. Install: sudo apt install espeak-ng)"
fi
