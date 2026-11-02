#!/usr/bin/env bash
# ============================================================
#  start_backend.sh — Start Vyavahaar backend
# ============================================================
# Usage:
#   ./scripts/start_backend.sh           # default port 8000
#   ./scripts/start_backend.sh 9000      # custom port
# ============================================================
PORT="${1:-8000}"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(dirname "$SCRIPT_DIR")"

echo "Starting Vyavahaar backend on port $PORT..."

cd "$PROJECT_DIR/backend"
source venv/bin/activate

# Kill any existing instance
pkill -f "uvicorn app.main" 2>/dev/null && echo "Stopped previous instance." || true
sleep 1

echo "Backend: http://localhost:$PORT"
echo "Web demo: http://localhost:$PORT"
echo "API docs: http://localhost:$PORT/docs"
echo ""
echo "Press Ctrl+C to stop."
echo ""

python3 -m uvicorn app.main:app --host 0.0.0.0 --port "$PORT" --reload
