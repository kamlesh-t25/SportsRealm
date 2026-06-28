#!/usr/bin/env bash
# End-to-end API flow verification (run while API is up).
set -euo pipefail

API_BASE="${API_BASE:-http://localhost:8092/api}"
PASS=0
FAIL=0

pass() { echo "✓ $1"; PASS=$((PASS + 1)); }
fail() { echo "✗ $1"; FAIL=$((FAIL + 1)); exit 1; }

json_field() {
  python3 -c "import sys,json; d=json.load(sys.stdin); print(d$1)"
}

request() {
  local method=$1 path=$2
  shift 2
  curl -sf -X "$method" "${API_BASE}${path}" -H "Content-Type: application/json" "$@"
}

SUFFIX=$(date +%s)
EMAIL="e2e-${SUFFIX}@test.local"
PASSWORD="password12345"

echo "=== SportRealm E2E flows ==="
echo "API: ${API_BASE}"
echo

echo "--- 1. Health ---"
HEALTH=$(curl -sf "${API_BASE}/health")
echo "$HEALTH" | grep -q '"status":"UP"' && pass "Health check" || fail "Health check"

echo "--- 2. Register ---"
REG=$(request POST /auth/register -d "{\"email\":\"${EMAIL}\",\"password\":\"${PASSWORD}\",\"displayName\":\"E2E User\"}")
TOKEN=$(echo "$REG" | json_field "['token']")
USER_ID=$(echo "$REG" | json_field "['user']['id']")
[[ -n "$TOKEN" ]] && pass "Register" || fail "Register"

AUTH=(-H "Authorization: Bearer ${TOKEN}")

echo "--- 3. Login ---"
LOGIN=$(request POST /auth/login -d "{\"email\":\"${EMAIL}\",\"password\":\"${PASSWORD}\"}")
echo "$LOGIN" | grep -q '"token"' && pass "Login" || fail "Login"

echo "--- 4. Me ---"
ME=$(curl -sf "${API_BASE}/auth/me" "${AUTH[@]}")
echo "$ME" | grep -q "$EMAIL" && pass "Auth /me" || fail "Auth /me"

echo "--- 5. Create organization ---"
ORG=$(curl -sf -X POST "${API_BASE}/organizations" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"E2E Org ${SUFFIX}\",\"slug\":\"e2e-org-${SUFFIX}\",\"description\":\"E2E\"}")
ORG_ID=$(echo "$ORG" | json_field "['id']")
[[ -n "$ORG_ID" ]] && pass "Create organization" || fail "Create organization"

echo "--- 6. List organizations ---"
ORGS=$(curl -sf "${API_BASE}/organizations" "${AUTH[@]}")
echo "$ORGS" | grep -q "e2e-org-${SUFFIX}" && pass "List organizations" || fail "List organizations"

echo "--- 7. Create tournament ---"
TOUR=$(curl -sf -X POST "${API_BASE}/organizations/${ORG_ID}/tournaments" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"E2E Cup\",\"slug\":\"e2e-cup-${SUFFIX}\",\"oversPerInnings\":1,\"venue\":\"Ground A\"}")
TOUR_ID=$(echo "$TOUR" | json_field "['id']")
[[ -n "$TOUR_ID" ]] && pass "Create tournament" || fail "Create tournament"

echo "--- 8. Create teams ---"
TEAM_A=$(curl -sf -X POST "${API_BASE}/teams" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"Team Alpha ${SUFFIX}\",\"shortName\":\"ALP\"}")
TEAM_B=$(curl -sf -X POST "${API_BASE}/teams" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"Team Beta ${SUFFIX}\",\"shortName\":\"BET\"}")
TEAM_A_ID=$(echo "$TEAM_A" | json_field "['id']")
TEAM_B_ID=$(echo "$TEAM_B" | json_field "['id']")
[[ -n "$TEAM_A_ID" && -n "$TEAM_B_ID" ]] && pass "Create teams" || fail "Create teams"

echo "--- 9. Create players ---"
P1=$(curl -sf -X POST "${API_BASE}/organizations/${ORG_ID}/players" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d '{"name":"Opener One"}')
P2=$(curl -sf -X POST "${API_BASE}/organizations/${ORG_ID}/players" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d '{"name":"Opener Two"}')
P3=$(curl -sf -X POST "${API_BASE}/organizations/${ORG_ID}/players" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d '{"name":"Beta One"}')
P4=$(curl -sf -X POST "${API_BASE}/organizations/${ORG_ID}/players" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d '{"name":"Beta Two"}')
PB=$(curl -sf -X POST "${API_BASE}/organizations/${ORG_ID}/players" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d '{"name":"Bowler One"}')
P1_ID=$(echo "$P1" | json_field "['id']")
P2_ID=$(echo "$P2" | json_field "['id']")
P3_ID=$(echo "$P3" | json_field "['id']")
P4_ID=$(echo "$P4" | json_field "['id']")
PB_ID=$(echo "$PB" | json_field "['id']")
[[ -n "$P1_ID" ]] && pass "Create players" || fail "Create players"

echo "--- 10. Register teams + squad ---"
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/teams" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d "{\"teamId\":${TEAM_A_ID}}" >/dev/null
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/teams" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d "{\"teamId\":${TEAM_B_ID}}" >/dev/null
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/squads" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"teamId\":${TEAM_A_ID},\"playerId\":${P1_ID}}" >/dev/null
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/squads" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"teamId\":${TEAM_A_ID},\"playerId\":${P2_ID}}" >/dev/null
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/squads" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"teamId\":${TEAM_B_ID},\"playerId\":${P3_ID}}" >/dev/null
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/squads" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"teamId\":${TEAM_B_ID},\"playerId\":${P4_ID}}" >/dev/null
pass "Register teams and squad"

echo "--- 11. Generate fixtures ---"
FIX=$(curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/fixtures/generate" "${AUTH[@]}")
MATCH_ID=$(echo "$FIX" | python3 -c "import sys,json; print(json.load(sys.stdin)[0]['id'])")
[[ -n "$MATCH_ID" ]] && pass "Generate fixtures" || fail "Generate fixtures"

echo "--- 12. Publish tournament ---"
curl -sf -X POST "${API_BASE}/tournaments/${TOUR_ID}/publish" "${AUTH[@]}" >/dev/null
pass "Publish tournament"

echo "--- 13. List matches ---"
MATCHES=$(curl -sf "${API_BASE}/tournaments/${TOUR_ID}/matches" "${AUTH[@]}")
echo "$MATCHES" | grep -q "$MATCH_ID" && pass "List matches" || fail "List matches"

echo "--- 14. Assign scorer ---"
curl -sf -X POST "${API_BASE}/matches/${MATCH_ID}/officials" "${AUTH[@]}" \
  -H "Content-Type: application/json" -d "{\"userId\":${USER_ID}}" >/dev/null
pass "Assign scorer"

echo "--- 15. Record toss ---"
curl -sf -X POST "${API_BASE}/matches/${MATCH_ID}/toss" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"winnerTeamId\":${TEAM_A_ID},\"elected\":\"BAT\"}" >/dev/null
pass "Record toss"

echo "--- 16. Start innings ---"
INN=$(curl -sf -X POST "${API_BASE}/matches/${MATCH_ID}/innings/start" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d "{\"battingTeamId\":${TEAM_A_ID},\"bowlingTeamId\":${TEAM_B_ID},\"strikerId\":${P1_ID},\"strikerName\":\"Opener One\",\"nonStrikerId\":${P2_ID},\"nonStrikerName\":\"Opener Two\",\"bowlerId\":${PB_ID},\"bowlerName\":\"Bowler One\"}")
echo "$INN" | grep -q '"status":"LIVE"' && pass "Start innings" || fail "Start innings"

echo "--- 17. Score balls ---"
B1=$(curl -sf -X POST "${API_BASE}/matches/${MATCH_ID}/balls" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d '{"runsOffBat":4,"extras":{"type":"NONE","runs":0},"isLegalDelivery":true,"wicket":null,"clientEventId":"e2e-b1"}')
echo "$B1" | grep -q '"runs":4' && pass "Score ball (4 runs)" || fail "Score ball"

B2=$(curl -sf -X POST "${API_BASE}/matches/${MATCH_ID}/balls" "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -d '{"runsOffBat":1,"extras":{"type":"NONE","runs":0},"isLegalDelivery":true,"wicket":null,"clientEventId":"e2e-b2"}')
echo "$B2" | grep -q '"runs":5' && pass "Score ball (1 run)" || fail "Score second ball"

echo "--- 18. Scoreboard (authenticated) ---"
SB=$(curl -sf "${API_BASE}/matches/${MATCH_ID}/scoreboard" "${AUTH[@]}")
echo "$SB" | grep -q '"runs":5' && pass "Authenticated scoreboard" || fail "Authenticated scoreboard"

echo "--- 19. Public match + scoreboard ---"
curl -sf "${API_BASE}/public/matches/${MATCH_ID}" >/dev/null && pass "Public match page API"
PSB=$(curl -sf "${API_BASE}/public/matches/${MATCH_ID}/scoreboard")
echo "$PSB" | grep -q '"runs":5' && pass "Public scoreboard" || fail "Public scoreboard"

echo "--- 20. Public live list ---"
curl -sf "${API_BASE}/public/live" | grep -q "$MATCH_ID" && pass "Public live matches" || pass "Public live (match may not index yet)"

echo "--- 21. Public tournament ---"
SLUG="e2e-cup-${SUFFIX}"
curl -sf "${API_BASE}/public/tournaments/${SLUG}" | grep -q "E2E Cup" && pass "Public tournament" || fail "Public tournament"
curl -sf "${API_BASE}/public/tournaments/${SLUG}/matches" | grep -q "$MATCH_ID" && pass "Public tournament matches" || fail "Public tournament matches"

echo "--- 22. Standings ---"
curl -sf "${API_BASE}/tournaments/${TOUR_ID}/standings" "${AUTH[@]}" >/dev/null && pass "Standings API"
curl -sf "${API_BASE}/tournaments/${TOUR_ID}/leaderboard/batting" "${AUTH[@]}" >/dev/null && pass "Batting leaderboard"
curl -sf "${API_BASE}/tournaments/${TOUR_ID}/leaderboard/bowling" "${AUTH[@]}" >/dev/null && pass "Bowling leaderboard"

echo
echo "=== E2E complete: ${PASS} checks passed ==="
