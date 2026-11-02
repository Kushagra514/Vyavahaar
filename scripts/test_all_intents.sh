#!/usr/bin/env bash
# ============================================================
#  test_all_intents.sh — Vyavahaar full intent test suite
# ============================================================
# Usage:
#   ./scripts/test_all_intents.sh
#   BACKEND_URL=http://192.168.1.5:8000 ./scripts/test_all_intents.sh
# ============================================================
set -euo pipefail

BASE="${BACKEND_URL:-http://localhost:8000}"
PASS=0; FAIL=0; TOTAL=0

echo "========================================"
echo " Vyavahaar — Full Intent Test Suite"
echo " Backend: $BASE"
echo " Time   : $(date)"
echo "========================================"

# ── Auth ──────────────────────────────────────
curl -sf -X POST "$BASE/api/v1/auth/request-otp" \
  -H "Content-Type: application/json" \
  -d '{"phone_number": "+919876543210"}' > /dev/null

RESP=$(curl -sf -X POST "$BASE/api/v1/auth/verify-otp" \
  -H "Content-Type: application/json" \
  -d '{"phone_number": "+919876543210", "otp_code": "123456"}')
TOKEN=$(echo "$RESP" | python3 -c "import sys,json; print(json.load(sys.stdin)['access_token'])" 2>/dev/null || echo "")
[ -z "$TOKEN" ] && echo "❌ Auth failed" && exit 1
echo "Auth: ✅  Token: ${TOKEN:0:20}..."
echo ""

# ── Test runner ───────────────────────────────
run_test() {
  local desc="$1" transcript="$2" expected_intent="$3"
  TOTAL=$((TOTAL+1))
  RESULT=$(curl -sf -X POST "$BASE/api/v1/assistant/process-command" \
    -H "Content-Type: application/json" \
    -H "Authorization: Bearer $TOKEN" \
    -d "{\"transcript\": \"$transcript\", \"detected_language\": \"hi\"}" 2>/dev/null || echo '{"intent":"ERROR","spoken_feedback":""}')

  INTENT=$(echo "$RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin).get('intent','ERROR'))" 2>/dev/null || echo "ERROR")
  FEEDBACK=$(echo "$RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin).get('spoken_feedback','')[:65])" 2>/dev/null || echo "")
  CONF=$(echo "$RESULT" | python3 -c "
import sys, json
d = json.load(sys.stdin)
tc = d.get('tool_call') or {}
print('🔐' if tc.get('requires_confirmation') else '  ')
" 2>/dev/null || echo "")

  if [ "$INTENT" = "$expected_intent" ]; then
    printf "  ✅ %s PASS  %-38s → %-32s\n" "$CONF" "$desc" "$INTENT"
    printf "              %s\n" "$FEEDBACK"
    PASS=$((PASS+1))
  else
    printf "  ❌ %s FAIL  %-38s got='%s' want='%s'\n" "$CONF" "$desc" "$INTENT" "$expected_intent"
    FAIL=$((FAIL+1))
  fi
}

# ── Hindi commands ────────────────────────────
echo "--- हिंदी (Hindi) ---"
run_test "Satsang events"         "Mujhe aaj ke satsang dikhao"        "search_events"
run_test "Cab booking"            "Mere liye cab book karo"             "request_ride"
run_test "Medicine search"        "Paracetamol ki jaankari do"          "search_medicine_information"
run_test "Font size up"           "Text size bada kar do"               "change_accessibility_settings"
run_test "Negation — no cab"      "Nahi cab mat book karo"              "cancelled"
run_test "Call family"            "Meri beti ko call karo"              "start_call"
run_test "Ambulance Hindi"        "Ambulance chahiye jaldi"             "request_ride"

echo ""
echo "--- English ---"
run_test "Events today"           "Show me events today"                "search_events"
run_test "Book a cab"             "Book a cab for me"                   "request_ride"
run_test "SOS / emergency"        "I need an ambulance emergency"       "send_sos_alert"
run_test "Medicine info"          "Tell me about paracetamol medicine"  "search_medicine_information"
run_test "Dont book cab"          "Don't book a cab"                    "cancelled"

echo ""
echo "--- Hinglish (Mixed) ---"
run_test "Events Hinglish"        "Aaj ke events show karo"             "search_events"
run_test "Cab Hinglish"           "Mujhe cab chahiye abhi"              "request_ride"
run_test "Font Hinglish"          "Font size increase karo please"      "change_accessibility_settings"
run_test "Satsang Hinglish"       "Nearby satsang dikhao please"        "search_events"

echo ""
echo "--- Safety / Edge Cases ---"
run_test "Unknown command"        "Pizza order karo"                    "unknown"
run_test "Garbled input"          "um ah hmm okay"                      "unknown"
run_test "Unsupported lang"       "Kannada bhasha mein bolo"            "unsupported_language"

echo ""
echo "========================================"
printf " Results: %d/%d passed" "$PASS" "$TOTAL"
[ "$FAIL" -gt 0 ] && printf ", %d FAILED ⚠️" "$FAIL"
echo ""
[ "$FAIL" -eq 0 ] && echo " ✅ All tests passed!" || echo " Check FAIL lines above"
echo "========================================"
exit $FAIL
