#!/usr/bin/env bash
# Verify Kamlesh captain teams seed (API must be running with latest build).
set -euo pipefail

API_BASE="${API_BASE:-http://localhost:8092/api}"
EMAIL="${KAMLESH_EMAIL:-kamlesh.takhar@myntra.com}"
PASS="${KAMLESH_PASS:-test1234}"

json_field() {
  python3 -c "import sys,json; d=json.load(sys.stdin); print(d$1)"
}

echo "=== Kamlesh teams verification ==="

LOGIN=$(curl -sf -X POST "${API_BASE}/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${EMAIL}\",\"password\":\"${PASS}\"}" 2>/dev/null || true)

if [[ -z "$LOGIN" ]]; then
  echo "Could not login as ${EMAIL} — register first or set KAMLESH_PASS"
  exit 1
fi

TOKEN=$(echo "$LOGIN" | json_field "['token']")
AUTH=(-H "Authorization: Bearer ${TOKEN}")

OWNED=$(curl -sf "${API_BASE}/teams/mine?section=owned&page=0&size=20" "${AUTH[@]}")
TOTAL=$(echo "$OWNED" | json_field "['total']")
KT_COUNT=$(echo "$OWNED" | python3 -c "
import sys, json
d = json.load(sys.stdin)
print(sum(1 for t in d.get('items', []) if t['name'].startswith('KT Demo Squad ')))
")

echo "Owned teams total: ${TOTAL}"
echo "KT Demo Squad teams on page 0: ${KT_COUNT}"

if [[ "$KT_COUNT" -lt 16 ]]; then
  echo "Expected at least 16 KT Demo Squad teams on first page (total may be higher if paginated)"
  exit 1
fi

FIRST_ID=$(echo "$OWNED" | python3 -c "
import sys, json
d = json.load(sys.stdin)
for t in d['items']:
  if t['name'].startswith('KT Demo Squad '):
    print(t['id'])
    break
")

ROSTER=$(curl -sf "${API_BASE}/teams/${FIRST_ID}/members?paged=true&status=ACTIVE&page=0&size=20" "${AUTH[@]}")
ACTIVE=$(echo "$ROSTER" | json_field "['total']")

echo "Sample team ${FIRST_ID} active members: ${ACTIVE}"

if [[ "$ACTIVE" -lt 12 ]]; then
  echo "Expected at least 12 active members per seeded team"
  exit 1
fi

echo "✓ Kamlesh teams seed looks good"
