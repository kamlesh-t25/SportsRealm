#!/usr/bin/env bash
# Smoke-test My Teams captain modal APIs (run while API is up).
set -euo pipefail

API_BASE="${API_BASE:-http://localhost:8092/api}"
PASS=0

pass() { echo "✓ $1"; PASS=$((PASS + 1)); }
fail() { echo "✗ $1"; exit 1; }

json_field() {
  python3 -c "import sys,json; d=json.load(sys.stdin); print(d$1)"
}

echo "=== Teams flow smoke test ==="

LOGIN=$(curl -sf -X POST "${API_BASE}/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@demo.local","password":"demo1234"}')
TOKEN=$(echo "$LOGIN" | json_field "['token']")
AUTH=(-H "Authorization: Bearer ${TOKEN}")

OWNED=$(curl -sf "${API_BASE}/teams/mine?section=owned&page=0&size=6" "${AUTH[@]}")
TEAM_ID=$(echo "$OWNED" | python3 -c "import sys,json; print(json.load(sys.stdin)['items'][0]['id'])")
[[ -n "$TEAM_ID" ]] && pass "List owned teams" || fail "List owned teams"

ACTIVE=$(curl -sf "${API_BASE}/teams/${TEAM_ID}/members?paged=true&status=ACTIVE&page=0&size=8" "${AUTH[@]}")
echo "$ACTIVE" | python3 -c "import sys,json; d=json.load(sys.stdin); assert 'items' in d and isinstance(d['items'], list)" \
  && pass "Paged active roster returns PageResponse" || fail "Paged active roster shape"

PENDING=$(curl -sf "${API_BASE}/teams/${TEAM_ID}/members?paged=true&status=PENDING&page=0&size=8" "${AUTH[@]}")
echo "$PENDING" | python3 -c "import sys,json; d=json.load(sys.stdin); assert 'items' in d" \
  && pass "Paged pending requests returns PageResponse" || fail "Paged pending shape"

SEARCH=$(curl -sf "${API_BASE}/teams/user-search?q=priya&paged=true&page=0&size=8" "${AUTH[@]}")
echo "$SEARCH" | python3 -c "import sys,json; d=json.load(sys.stdin); assert 'items' in d" \
  && pass "Paged user search returns PageResponse" || fail "Paged user search shape"

PATCH=$(curl -sf -X PATCH "${API_BASE}/teams/${TEAM_ID}" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d '{"name":"ABC XI"}')
echo "$PATCH" | grep -q '"name":"ABC XI"' && pass "Update team name" || fail "Update team name"

echo
echo "=== Teams smoke test: ${PASS} checks passed ==="
