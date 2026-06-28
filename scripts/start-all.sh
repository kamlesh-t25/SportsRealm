#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export PATH="/opt/homebrew/bin:$PATH"

if [[ -f "$ROOT/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT/.env"
  set +a
  echo "Loaded config from .env"
else
  echo "No .env file found — using placeholder URLs from application.yml"
  echo "Copy .env.example to .env and set your Postgres + Redis URLs."
fi

echo "Building Java API..."
cd "$ROOT/api"
mvn -q -DskipTests package

echo "Starting Java API on port ${SERVER_PORT:-8092}..."
cd "$ROOT/api"
java -jar target/sportrealm-api-1.0.0-SNAPSHOT.jar &
echo $! > "$ROOT/.api.pid"

PORT="${SERVER_PORT:-8092}"
# Prefer Wi‑Fi (en0/en1); avoid VPN tunnel IPs (utun*) from the default-route trick.
LAN_IP="$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || true)"
if [[ -z "$LAN_IP" ]]; then
  LAN_IP="$(python3 -c "
import re, subprocess
out = subprocess.check_output(['ifconfig'], text=True)
iface = None
candidates = []
for line in out.splitlines():
    if line and not line.startswith('\t') and ':' in line:
        iface = line.split(':')[0]
    m = re.search(r'inet (\d+\.\d+\.\d+\.\d+)', line)
    if not m or m.group(1).startswith('127.'):
        continue
    if iface and iface.startswith('utun'):
        continue
    candidates.append(m.group(1))
print(candidates[0] if candidates else '')
" 2>/dev/null || true)"
fi

for i in {1..30}; do
  if curl -sf "http://localhost:${PORT}/api/health" >/dev/null; then
    echo "SportRealm API is up."
    echo "  API (this machine): http://localhost:${PORT}/api"
    if [[ -n "$LAN_IP" ]]; then
      echo "  API (LAN devices):  http://${LAN_IP}:${PORT}/api"
    fi
    echo "  Web: cd web && npm run dev"
    if [[ -n "$LAN_IP" ]]; then
      echo "  Portal on other devices (same Wi‑Fi): http://${LAN_IP}:5173"
      echo "  (Vite proxies /api and /ws to this machine — keep API running here.)"
    fi
    exit 0
  fi
  sleep 2
done

echo "API failed to start — check Postgres/Redis URLs in .env"
exit 1
