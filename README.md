# SportRealm

Grassroots cricket scoring and tournament management.

## Stack

- **Frontend:** React 18 + Vite (JavaScript)
- **Backend:** Java 21 + Spring Boot 3 (REST + WebSocket)
- **Auth:** Email/password + Google Sign-In (optional)
- **Data:** PostgreSQL + Redis (you provide URLs — no Docker in this repo)

## Configuration

1. Copy the example env file:

```bash
cp .env.example .env
```

2. Edit `.env` with your Postgres and Redis URLs and a JWT secret:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://HOST:5432/sportrealm
SPRING_DATASOURCE_USERNAME=...
SPRING_DATASOURCE_PASSWORD=...
SPRING_DATA_REDIS_HOST=...
SPRING_DATA_REDIS_PORT=6379
JWT_SECRET=sportrealm-dev-secret-change-in-production-min-32-chars
```

The app also accepts `SPORTREALM_JWT_SECRET` if you prefer that naming convention.

3. **Google Sign-In (optional):** Create an OAuth 2.0 Client ID in [Google Cloud Console](https://console.cloud.google.com/apis/credentials) (Web application). Add `http://localhost:5173` to authorized JavaScript origins.

```bash
# Root .env (API)
GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com

# web/.env (frontend)
VITE_GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com
```

Email/password login works without Google configured.

## Quick start

```bash
chmod +x scripts/*.sh
./scripts/start-all.sh
```

On Windows PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-all.ps1
```

Then start the frontend:

```bash
cd web && npm install && npm run dev
```

Use Node 18+ (`nvm use 20` recommended).

- **Web:** http://localhost:5173
- **API:** http://localhost:8092/api

### Same Wi‑Fi / LAN (phones, tablets, other laptops)

The dev server listens on all network interfaces. After `./scripts/start-all.sh`, run `cd web && npm run dev` and open the **Network** URL Vite prints on other devices (usually `http://192.168.x.x:5173` from Wi‑Fi — **not** a `172.x` VPN address). API and WebSocket traffic is proxied through Vite on your machine.

For Google Sign-In from a LAN device, add that origin (e.g. `http://192.168.1.5:5173`) to your OAuth client's authorized JavaScript origins. Email/password login works without that step.
- **Demo organizer:** `admin@demo.local` / `demo1234`
- **Demo scorer:** `scorer@demo.local` / `demo1234`

## How the app is organized

| Concept | What it is |
|---------|------------|
| **Organization** | Runs tournaments (e.g. your college league) |
| **Tournament** | A competition inside an org |
| **Team** | Created by any user under **My teams** — name must be unique platform-wide |
| **Player profile** | Org roster entry for squads/scorecards; optionally linked to a login email |
| **Organizer** | Org OWNER/ADMIN — creates tournaments, searches & adds existing teams |
| **Scorer** | User assigned to a match — uses the scorer pad |
| **Fan** | No login — watches public live pages |

**Typical flow:** create teams on **My teams** → log in as organizer → **Create tournament** wizard → add players → search teams by name → pick squads → publish fixtures.

## End-to-end flow check

With the API running and `.env` configured:

```bash
./scripts/e2e-flows.sh
```

## Docs

See `docs/HLD.md` for the full design document.
