# SportRealm — High-Level Design Document (HLD)

**Version:** 1.0  
**Status:** Draft  
**Last updated:** June 2026  
**Project type:** Student / portfolio project (production-minded architecture, zero paid dependencies at start)

---

## Table of Contents

1. [Document Purpose & Audience](#1-document-purpose--audience)
2. [Executive Summary](#2-executive-summary)
3. [Problem Statement & Vision](#3-problem-statement--vision)
4. [Goals, Non-Goals & Success Criteria](#4-goals-non-goals--success-criteria)
5. [Reference Product Analysis (CricHeroes)](#5-reference-product-analysis-cricheroes)
6. [Product Scope & Phased Delivery](#6-product-scope--phased-delivery)
7. [User Personas & Roles](#7-user-personas--roles)
8. [User Journeys & Flows](#8-user-journeys--flows)
9. [Functional Requirements (Detailed)](#9-functional-requirements-detailed)
10. [Non-Functional Requirements](#10-non-functional-requirements)
11. [Technology Stack (Free / Open Source Only)](#11-technology-stack-free--open-source-only)
12. [System Context & Boundaries](#12-system-context--boundaries)
13. [Architecture Overview](#13-architecture-overview)
14. [Component Design](#14-component-design)
15. [Multi-Sport Plugin Architecture](#15-multi-sport-plugin-architecture)
16. [Cricket Scoring Domain (Phase 1)](#16-cricket-scoring-domain-phase-1)
17. [Data Model & Database Schema](#17-data-model--database-schema)
18. [Event Sourcing & Match State](#18-event-sourcing--match-state)
19. [API Design (REST)](#19-api-design-rest)
20. [WebSocket Protocol (Go Engine)](#20-websocket-protocol-go-engine)
21. [Kafka / Redpanda Topics & Consumers](#21-kafka--redpanda-topics--consumers)
22. [Redis Data Structures & Caching](#22-redis-data-structures--caching)
23. [Authentication & Authorization](#23-authentication--authorization)
24. [Frontend Application Design](#24-frontend-application-design)
25. [Screen Inventory & UI Specifications](#25-screen-inventory--ui-specifications)
26. [Offline Scoring & Sync Strategy](#26-offline-scoring--sync-strategy)
27. [Search & Discovery](#27-search--discovery)
28. [File Storage & Media](#28-file-storage--media)
29. [Notifications (Phase 2)](#29-notifications-phase-2)
30. [Error Handling & Idempotency](#30-error-handling--idempotency)
31. [Security Design](#31-security-design)
32. [Deployment & Infrastructure](#32-deployment--infrastructure)
33. [Repository & Project Structure](#33-repository--project-structure)
34. [Local Development Setup](#34-local-development-setup)
35. [Testing Strategy](#35-testing-strategy)
36. [Observability (Free Tier)](#36-observability-free-tier)
37. [Performance & Scalability Targets](#37-performance--scalability-targets)
38. [Disaster Recovery & Backup](#38-disaster-recovery--backup)
39. [Risk Register & Mitigations](#39-risk-register--mitigations)
40. [Future Extensions](#40-future-extensions)
41. [Glossary](#41-glossary)
42. [Appendix A — Match State Machine](#appendix-a--match-state-machine)
43. [Appendix B — Sample Event Payloads](#appendix-b--sample-event-payloads)
44. [Appendix C — Sample API Responses](#appendix-c--sample-api-responses)
45. [Appendix D — Port & Environment Reference](#appendix-d--port--environment-reference)

---

## 1. Document Purpose & Audience

### 1.1 Purpose

This High-Level Design (HLD) document is the **single source of truth** for SportRealm — a multi-sport live scoring and tournament management platform inspired by CricHeroes, built as a **student project** using **100% free and open-source** technologies.

It covers:

- **Why** we are building this (product vision)
- **What** we are building (features, screens, APIs)
- **How** we are building it (architecture, data model, protocols, deployment)
- **When** we deliver it (phased roadmap)

This is not a slide deck or agenda. Every section contains implementable detail: schemas, endpoints, Redis keys, state machines, and edge cases.

### 1.2 Audience

| Audience | How to use this doc |
|----------|---------------------|
| **Developers (you / team)** | Implementation reference — copy schemas, APIs, folder structure |
| **Project reviewers / professors** | Understand scope, architecture decisions, and trade-offs |
| **Future contributors** | Onboard without tribal knowledge |
| **Portfolio readers** | See production-minded design in a student context |

### 1.3 Related documents (to be created later)

| Document | Purpose |
|----------|---------|
| `LLD.md` | Low-level design per module (class diagrams, method signatures) |
| `API.md` | OpenAPI/Swagger spec generated from code |
| `CRICKET_RULES.md` | Full cricket scoring rulebook with edge cases |
| `SETUP.md` | Step-by-step beginner setup guide (like RunRealm) |

### 1.4 Naming convention

- **Product name (codename):** SportRealm
- **First sport plugin:** Cricket (`sport_key = cricket`)
- **Repository layout:** Mirrors RunRealm (`web/`, `api/`, `engine/`, `scripts/`)

---

## 2. Executive Summary

SportRealm is a **web-first** platform for grassroots sports — starting with **cricket** — that allows:

1. **Organizers** to create tournaments, add teams/players, generate fixtures, and publish branded tournament pages.
2. **Scorers** to score matches **ball-by-ball** (or event-by-event) from a mobile-friendly web UI, with live updates pushed to fans.
3. **Fans / players** to follow live matches, view scorecards, points tables, leaderboards, and player statistics.

The system is designed from day one to support **multiple sports** via a **sport plugin architecture** and **event-sourced match state**, so adding football or basketball later does not require rewriting the core platform.

### 2.1 Architecture in one paragraph

A **React + Vite (JavaScript)** frontend talks to a **Spring Boot (Java)** REST API for all management operations (users, tournaments, teams, fixtures) and to a **Go engine** for real-time scoring via WebSockets. **PostgreSQL** stores permanent relational data and the append-only match event log. **Redis** holds live scoreboard snapshots for fast reads. **Redpanda** (Kafka-compatible, free, Docker) carries events between the Go engine, Java API (for async projections), and future notification workers. Everything runs locally via **Docker Compose** at zero cost.

### 2.2 Differentiation vs CricHeroes

| CricHeroes | SportRealm (our approach) |
|------------|---------------------------|
| Mobile-app-first | **Web-first** admin + scorer + public pages |
| Cricket-only data model | **Sport plugin** + event sourcing |
| Complex mobile onboarding | **5-step tournament wizard** on web |
| Premium/auth services | **Self-hosted JWT auth** — no paid SaaS |
| Closed ecosystem | **Open stack** you fully control and can demo locally |

---

## 3. Problem Statement & Vision

### 3.1 Problem

Grassroots cricket (and other local sports) rely on:

- WhatsApp groups for schedules and scores
- Paper scorebooks or memory
- Manual points table calculation in Excel
- No central player history across seasons

Existing solutions like CricHeroes solve this well but are **app-centric**, **cricket-hardcoded**, and use features locked behind premium tiers. For a student team learning full-stack engineering, we also need a stack that is **free**, **understandable**, and **portfolio-worthy**.

### 3.2 Vision

> *"Any local sports organizer can set up a tournament on the web in 15 minutes, assign a scorer with a link, and have fans follow live ball-by-ball updates — for cricket today, and any sport tomorrow."*

### 3.3 Target users (initial)

- College / university cricket leagues
- Local club tournaments (T20, 8-over, tennis ball)
- Corporate cricket days
- Student project demos and hackathons

---

## 4. Goals, Non-Goals & Success Criteria

### 4.1 Goals

| ID | Goal |
|----|------|
| G1 | End-to-end cricket tournament lifecycle on the web |
| G2 | Ball-by-ball live scoring with sub-second fan updates (local/LAN demo) |
| G3 | Automatic points table, NRR, and basic leaderboards |
| G4 | Sport-agnostic core with cricket as first plugin |
| G5 | 100% free tooling — no paid SaaS required to develop or demo |
| G6 | Architecture similar to real companies (Java control plane + Go data plane) |
| G7 | Clean, readable codebase suitable for academic evaluation |

### 4.2 Non-goals (explicitly out of scope for Phase 1)

| ID | Non-goal | Reason |
|----|----------|--------|
| NG1 | Native iOS/Android apps | Web responsive + PWA is enough for MVP |
| NG2 | Live video streaming | High cost/complexity; Phase 3+ |
| NG3 | AI-generated highlights | Expensive; not needed for core learning |
| NG4 | DLS rain rule calculator | Complex; Phase 2 |
| NG5 | ICC/BCCI official data feeds | Licensing; not for student MVP |
| NG6 | Payment / billing / subscriptions | Not needed initially |
| NG7 | Multi-language i18n | English only for MVP |
| NG8 | TypeScript / Next.js | Team choice: React + JS + Vite only |

### 4.3 Success criteria (Phase 1 complete)

- [ ] Organizer creates a 4-team T20 tournament with fixtures in under 15 minutes
- [ ] Scorer scores a full innings ball-by-ball from phone browser
- [ ] 10 concurrent browser tabs see live updates within 1 second on localhost
- [ ] Points table and top run-scorer update automatically after match ends
- [ ] Scoring mistake can be corrected with audit trail (compensating event)
- [ ] Full stack starts with one script: `./scripts/start-all.sh`
- [ ] No paid third-party service required

---

## 5. Reference Product Analysis (CricHeroes)

Understanding CricHeroes informs our feature set without copying their implementation.

### 5.1 CricHeroes core features

| Feature | Description | SportRealm Phase |
|---------|-------------|------------------|
| Live ball-by-ball scoring | Scorer records every delivery | **Phase 1** |
| Tournament pages | Branded page with schedule, table | **Phase 1** |
| Points table + NRR | ICC-style calculations | **Phase 1** |
| Leaderboards | Top batsmen, bowlers, fielders | **Phase 1** |
| Player profiles | Career stats | **Phase 1 (basic)** |
| Fixture auto-generator | Round-robin, knockout | **Phase 1** |
| Commentary | Over-by-over text | Phase 2 |
| Wagon wheel / charts | Visual analytics | Phase 2 |
| Offline scoring | Score without network | Phase 2 |
| Live streaming overlay | OBS integration | Phase 3 |
| Find players / ecosystem | Social discovery | Phase 3 |
| White-label tournament app | Custom branding app | Phase 3 |

### 5.2 CricHeroes scale (reference only)

- 40M+ users, 10M+ matches scored (we do **not** target this in MVP)
- Our design should **not break** at 100 concurrent live matches on a single student VM

### 5.3 What we do better (design intent)

1. **Web admin** — tournament setup without forcing app install
2. **Transparent architecture** — event log, audit, undo
3. **Multi-sport ready** — documented plugin contract
4. **Self-hosted** — entire demo runs on laptop via Docker

---

## 6. Product Scope & Phased Delivery

### 6.1 Phase 1 — MVP (Weeks 1–14)

**Theme:** Cricket only, web-only, local demo ready

| Module | Features |
|--------|----------|
| Auth | Register, login, JWT, optional Google OAuth |
| Organizations | Create org/club, invite members |
| Tournaments | Wizard: name, format, teams, groups, fixtures |
| Teams & players | CRUD, CSV import (basic), squad for tournament |
| Matches | Schedule, assign scorer, start/end match |
| Live scoring | Ball-by-ball, extras, wickets, strike rotation |
| Public pages | Match live view, scorecard, tournament page |
| Standings | Points table, NRR, top performers |
| Real-time | WebSocket live score push |
| Admin | Dashboard for organizer |

### 6.2 Phase 2 — Growth (Weeks 15–24)

| Module | Features |
|--------|----------|
| Scorer | Offline queue + sync, undo UI |
| Stats | Fall of wickets, partnerships, economy rates |
| Charts | Worm graph, run rate by over (simple SVG/Canvas) |
| Commentary | Manual notes per over |
| Notifications | Email or in-app (WebSocket) on match start/result |
| RBAC | Fine-grained roles (scorer, admin, viewer) |
| Search | Postgres full-text search |
| Edit live | Compensating events with audit log UI |

### 6.3 Phase 3 — Premium features (Weeks 25+)

| Module | Features |
|--------|----------|
| Streaming | Score ticker URL for OBS browser source |
| Second sport | Football plugin (goals, cards, halves) |
| PWA | Install scorer app to home screen |
| Public API | Embed widget for external sites |
| Deployment | Free-tier cloud demo |

### 6.4 Phase 4 — Platform

- Additional sports (badminton, basketball)
- Association pages
- Social feed, challenges
- Mobile apps (React Native — only if needed)

---

## 7. User Personas & Roles

### 7.1 Personas

#### P1 — Tournament Organizer (Ravi)

- **Age:** 25–45
- **Context:** Runs college or corporate cricket league
- **Needs:** Quick setup, fixtures, points table, assign scorers, share links
- **Pain:** Excel errors, WhatsApp chaos
- **Device:** Laptop (admin), phone (check scores)

#### P2 — Scorer (Priya)

- **Age:** 18–35
- **Context:** Assigned to score one match per week
- **Needs:** Fast ball entry, clear UI, works on phone, mistake correction
- **Pain:** CricHeroes app learning curve, network drops at ground
- **Device:** Phone (primary)

#### P3 — Player / Fan (Arjun)

- **Age:** 16–30
- **Context:** Plays in league or follows friends
- **Needs:** Live score, own stats, tournament standings
- **Pain:** Must install app to see basic score
- **Device:** Phone

#### P4 — Platform Admin (You — student team)

- **Context:** Operates demo instance
- **Needs:** Health checks, logs, seed data, moderation (minimal)

### 7.2 System roles (RBAC)

| Role | Scope | Permissions |
|------|-------|-------------|
| `PLATFORM_ADMIN` | Global | All orgs (demo only; optional) |
| `ORG_OWNER` | Organization | Delete org, billing (future), all org actions |
| `ORG_ADMIN` | Organization | Create tournaments, manage members |
| `TOURNAMENT_ADMIN` | Tournament | Edit tournament, teams, fixtures, assign scorers |
| `SCORER` | Match | Submit scoring events for assigned matches |
| `VIEWER` | Public | Read public pages (default authenticated user) |
| `ANONYMOUS` | Public | Read public match/tournament pages |

Roles are **additive** at scope level: a user can be `ORG_ADMIN` in Org A and `VIEWER` globally.

---

## 8. User Journeys & Flows

### 8.1 Organizer: Create and publish tournament

```
Login/Register
    → Create Organization ("MIT Cricket Club")
    → Create Tournament (wizard)
        Step 1: Name, logo, sport=cricket, format=T20, ball type=tennis
        Step 2: Add 4 teams (manual or CSV)
        Step 3: Add players to each team squad
        Step 4: Choose format → Round-robin (single group)
        Step 5: Auto-generate fixtures → review → confirm
    → Publish tournament (status: UPCOMING → LIVE when first match starts)
    → Share public URL: /tournaments/{slug}
    → Assign scorer per match (email/username or share scorer link)
```

### 8.2 Scorer: Score a live match

```
Receive match link / assignment notification
    → Open /score/{matchId} (login if required)
    → Pre-match: confirm playing XI, toss, elected to bat/bowl
    → Start innings 1
    → For each ball: tap outcome (0,1,2,3,4,6,W,WD,NB,LB,B)
    → Engine validates → event appended → Redis updated → WS broadcast
    → End innings → start innings 2 (target calculated)
    → End match → status COMPLETED → async stats job runs
```

### 8.3 Fan: Follow live match

```
Open /matches/{matchId} or /live
    → See current score, overs, batsmen, bowler
    → WebSocket subscription auto-updates UI
    → Optional: follow player / team (Phase 2)
```

### 8.4 Sequence: Ball scored end-to-end

```
Scorer UI          Go Engine           Redis           Redpanda         Java API         Fan UI
   |                   |                  |                |                |               |
   |-- WS: ball.bowled ->|                  |                |                |               |
   |                   |-- validate (cricket plugin)         |                |               |
   |                   |-- append event (Postgres via API or direct)         |               |
   |                   |-- SET scoreboard snapshot -------->|                |               |
   |                   |-- publish match.events ------------>|                |               |
   |<- WS: ack + state --|                  |                |                |               |
   |                   |                  |                |-- consume ---->|               |
   |                   |                  |                |                |-- update stats |
   |                   |-- WS broadcast ---------------------------------------->|-- live update |
```

*Note:* Phase 1 may write events to Postgres from Go directly or via internal HTTP call to Java — see Section 14.3.

---

## 9. Functional Requirements (Detailed)

### 9.1 Authentication & users

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-A1 | User registers with email + password (min 8 chars) | P0 |
| FR-A2 | User logs in, receives JWT (access token, 24h expiry) | P0 |
| FR-A3 | Password stored as BCrypt hash | P0 |
| FR-A4 | Optional Google OAuth login (free Google Cloud console) | P1 |
| FR-A5 | User profile: name, avatar URL, phone (optional) | P1 |
| FR-A6 | Logout clears client token | P0 |
| FR-A7 | Refresh token (Phase 2) | P2 |

### 9.2 Organizations

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-O1 | Create organization with name, slug, description | P0 |
| FR-O2 | Slug unique globally (`mit-cricket`) | P0 |
| FR-O3 | Org owner can invite members by email | P1 |
| FR-O4 | Member roles: OWNER, ADMIN, MEMBER | P0 |
| FR-O5 | List tournaments under org | P0 |

### 9.3 Tournaments

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-T1 | Create tournament under org | P0 |
| FR-T2 | Fields: name, slug, sport, format, start/end date, venue, logo, banner | P0 |
| FR-T3 | Cricket formats supported MVP: T20, T10, ODI (50), custom overs | P0 |
| FR-T4 | Tournament status: DRAFT, UPCOMING, LIVE, COMPLETED, CANCELLED | P0 |
| FR-T5 | Public page at `/tournaments/{slug}` when not DRAFT | P0 |
| FR-T6 | Points system configurable: win=2, tie=1, loss=0 (defaults) | P0 |
| FR-T7 | Groups / pools (single group MVP) | P0 |
| FR-T8 | Duplicate tournament from previous season (Phase 2) | P2 |

### 9.4 Teams & players

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-P1 | Create team with name, short name, logo | P0 |
| FR-P2 | Create player profile (name, optional user link) | P0 |
| FR-P3 | Register team in tournament with squad (max 15 players MVP) | P0 |
| FR-P4 | Playing XI selection per match | P0 |
| FR-P5 | CSV import: `name,team_name` (Phase 1 basic) | P1 |
| FR-P6 | Player public profile with aggregated stats | P1 |

### 9.5 Fixtures

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-F1 | Round-robin generator for N teams | P0 |
| FR-F2 | Knockout bracket (Phase 2) | P2 |
| FR-F3 | Match fields: teams, date/time, venue, round, match number | P0 |
| FR-F4 | Assign scorer(s) to match | P0 |
| FR-F5 | Reschedule match | P1 |

### 9.6 Match lifecycle

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-M1 | Match status: SCHEDULED, LIVE, INNINGS_BREAK, COMPLETED, ABANDONED, NO_RESULT | P0 |
| FR-M2 | Pre-match: toss, elected to bat/bowl | P0 |
| FR-M3 | Configure innings count (2 for cricket MVP) | P0 |
| FR-M4 | Start match → status LIVE | P0 |
| FR-M5 | Complete match → trigger standings/stats projection | P0 |
| FR-M6 | Abandon match with reason | P1 |

### 9.7 Live scoring (cricket)

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-S1 | Record legal delivery: runs off bat, byes, leg byes | P0 |
| FR-S2 | Extras: wide, no-ball (with run options) | P0 |
| FR-S3 | Wicket types: bowled, caught, lbw, run out, stumped, hit wicket, retired | P0 |
| FR-S4 | Strike rotation on odd runs, end of over | P0 |
| FR-S5 | Over progression (6 legal balls; wides/no-balls don't count as legal) | P0 |
| FR-S6 | Second innings target = first innings total + 1 | P0 |
| FR-S7 | Match result: win by runs/wickets, tie, no result | P0 |
| FR-S8 | Undo last ball (compensating event) | P1 |
| FR-S9 | Edit historical ball (compensating event + audit) | P2 |

### 9.8 Standings & statistics

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-ST1 | Points table: M, W, L, T, NR, Pts, NRR | P0 |
| FR-ST2 | NRR = (runs scored/overs faced) - (runs conceded/overs bowled) | P0 |
| FR-ST3 | Tournament leaderboard: most runs, most wickets | P0 |
| FR-ST4 | Player career stats across tournaments in org | P1 |
| FR-ST5 | Strike rate, economy, averages | P1 |

### 9.9 Public & discovery

| ID | Requirement | Priority |
|----|-------------|----------|
| FR-D1 | Home page: live matches, upcoming tournaments | P0 |
| FR-D2 | Public match page without login | P0 |
| FR-D3 | Search players/teams/tournaments by name | P1 |
| FR-D4 | Filter live matches by sport | P1 |

---

## 10. Non-Functional Requirements

### 10.1 Performance

| ID | Requirement | Target (local demo) |
|----|-------------|---------------------|
| NFR-P1 | Scoring event → fan UI update | < 1000 ms p95 on localhost |
| NFR-P2 | REST API read (tournament page) | < 300 ms p95 |
| NFR-P3 | Concurrent WebSocket clients per match | 50+ without degradation |
| NFR-P4 | Concurrent live matches (single machine) | 20+ |

### 10.2 Availability & reliability

| ID | Requirement | Target |
|----|-------------|--------|
| NFR-A1 | No silent data loss on scoring | Event log durable in Postgres |
| NFR-A2 | Scorer reconnect | Resume from last known sequence |
| NFR-A3 | Idempotent event submission | Same `clientEventId` not double-applied |

### 10.3 Security

| ID | Requirement |
|----|-------------|
| NFR-S1 | HTTPS in production |
| NFR-S2 | JWT validation on protected routes |
| NFR-S3 | Scorer can only post events to assigned matches |
| NFR-S4 | Org data isolated by org_id |
| NFR-S5 | Input validation on all APIs |
| NFR-S6 | Rate limiting on auth endpoints (Redis counter) |

### 10.4 Maintainability

| ID | Requirement |
|----|-------------|
| NFR-M1 | Single-command local start |
| NFR-M2 | README + SETUP guide for beginners |
| NFR-M3 | Consistent code style (Google Java Format for Java) |
| NFR-M4 | Modular packages in Go and Java |

### 10.5 Scalability (design for, not MVP test)

| ID | Requirement |
|----|-------------|
| NFR-SC1 | Go engine horizontally scalable (sticky sessions or Redis pub/sub) |
| NFR-SC2 | Stateless Java API behind load balancer |
| NFR-SC3 | Postgres read replicas (future) |
| NFR-SC4 | Partition `match_events` by month (future) |

---

## 11. Technology Stack (Free / Open Source Only)

### 11.1 Stack summary

| Layer | Technology | License | Cost |
|-------|------------|---------|------|
| Frontend | React 18 + Vite 5 + JavaScript | MIT | Free |
| Routing | react-router-dom v6 | MIT | Free |
| HTTP client | fetch API / axios | MIT | Free |
| Styling | CSS + optional Tailwind CSS | MIT | Free |
| Backend API | Java 21 + Spring Boot 3.2 | Apache 2.0 | Free |
| ORM | Spring Data JPA / Hibernate | LGPL | Free |
| Live engine | Go 1.22+ | BSD | Free |
| WebSocket | gorilla/websocket or net/http | BSD | Free |
| Database | PostgreSQL 16 | PostgreSQL License | Free |
| Cache | Redis 7 | BSD | Free |
| Message bus | Redpanda 24.x (Kafka API) | BSL (free dev) | Free |
| Build (Java) | Maven | Apache 2.0 | Free |
| Build (Go) | go mod | BSD | Free |
| Containers | Docker + Docker Compose | Apache 2.0 | Free |
| Auth | Spring Security + JWT (jjwt) | Apache/LGPL | Free |
| File storage | Local disk / MinIO (optional) | Apache 2.0 | Free |
| CI | GitHub Actions | Free for public repos | Free |

### 11.2 Explicitly excluded (paid or team decision)

| Excluded | Reason |
|----------|--------|
| Next.js | Team choice: Vite SPA |
| TypeScript | Team choice: JavaScript only |
| Clerk / Auth0 | Paid SaaS |
| AWS S3 / GCP (required) | Use local/MinIO; optional free cloud later |
| MongoDB Atlas | Postgres sufficient |
| Elasticsearch | Postgres FTS first |
| Kubernetes (MVP) | Docker Compose enough |

### 11.3 Alignment with RunRealm

SportRealm intentionally reuses the same architectural pattern as the existing RunRealm project on this machine:

```
web/     → React + Vite (port 5173)
api/     → Spring Boot (port 8090)
engine/  → Go (port 8091)
infra    → Postgres 5433, Redis 6380, Redpanda 9093
```

This reduces learning overhead and allows copy/adapt of `docker-compose.yml`, `start-all.sh`, and project conventions.

---

## 12. System Context & Boundaries

### 12.1 Context diagram

```
                    ┌─────────────────────────────────────────┐
                    │              SportRealm System           │
                    │                                          │
  ┌──────────┐      │  ┌─────────┐  ┌─────────┐  ┌─────────┐ │
  │ Organizer│──────┼─►│   Web   │  │Java API │  │Go Engine│ │
  └──────────┘      │  │  (React)│  │         │  │         │ │
                    │  └────┬────┘  └────┬────┘  └────┬────┘ │
  ┌──────────┐      │       │            │            │      │
  │  Scorer  │──────┼───────┘            │            │      │
  └──────────┘      │                    ▼            ▼      │
                    │              ┌─────────────────────┐   │
  ┌──────────┐      │              │ Postgres │ Redis │   │
  │   Fan    │──────┼──────────────│ Redpanda            │   │
  └──────────┘      │              └─────────────────────┘   │
                    └─────────────────────────────────────────┘
                              │
                    ┌─────────▼─────────┐
                    │ Google OAuth (opt) │
                    │ Free tier          │
                    └────────────────────┘
```

### 12.2 System boundaries

**Inside the system:**

- All UI, APIs, scoring logic, data storage, event processing

**Outside the system (Phase 1):**

- Payment gateways
- SMS OTP providers (use email/password only initially)
- Video CDN / live streaming
- External cricket data providers (CricAPI, etc.)

### 12.3 Trust boundaries

| Boundary | Trust level | Controls |
|----------|-------------|----------|
| Browser ↔ Java API | Semi-trusted | JWT, HTTPS, CORS |
| Browser ↔ Go Engine | Semi-trusted | JWT on WS handshake, match ACL |
| Go ↔ Postgres | Trusted | Private network |
| Java ↔ Kafka | Trusted | Private network |
| Public internet ↔ Public pages | Untrusted | Read-only endpoints, rate limit |

---

## 13. Architecture Overview

### 13.1 Architectural style

- **Modular monolith** (Java) + **Dedicated real-time microservice** (Go)
- **Event sourcing** for match state (append-only `match_events`)
- **CQRS-lite:** writes go through scoring engine; reads from Redis (hot) or Postgres (cold)
- **Plugin model** for sport-specific rules

### 13.2 Why Java + Go split?

| Concern | Java (Spring Boot) | Go (Engine) |
|---------|-------------------|-------------|
| CRUD, transactions, JPA | Excellent | Manual SQL |
| WebSocket fan-out at scale | Heavier | Excellent |
| Team familiarity (RunRealm) | Yes | Yes |
| Long-running batch jobs | Good (@Async, Kafka consumers) | Good (workers) |

### 13.3 Layer diagram

```
┌──────────────────────────────────────────────────────────────────┐
│ Presentation Layer                                                │
│  React pages: Home, Tournament, Match, Score, Admin, Auth         │
└────────────────────────────┬─────────────────────────────────────┘
                             │
┌────────────────────────────▼─────────────────────────────────────┐
│ API Gateway Layer (logical — no separate gateway MVP)               │
│  REST → Java :8090/api/*                                          │
│  WS   → Go   :8091/ws/*                                           │
└────────────────────────────┬─────────────────────────────────────┘
                             │
        ┌────────────────────┼────────────────────┐
        ▼                    ▼                    ▼
┌───────────────┐   ┌───────────────┐   ┌───────────────┐
│ Application   │   │ Scoring       │   │ Projection    │
│ Services (Java)│   │ Engine (Go)   │   │ Workers (Java)│
│ - UserService │   │ - Validator   │   │ - StandingsJob│
│ - Tournament  │   │ - Event append│   │ - StatsJob    │
│ - Fixture     │   │ - WS hub      │   │ - Leaderboard │
└───────┬───────┘   └───────┬───────┘   └───────┬───────┘
        │                   │                   │
        └───────────────────┼───────────────────┘
                            ▼
┌──────────────────────────────────────────────────────────────────┐
│ Data Layer                                                        │
│  PostgreSQL (source of truth) │ Redis (live) │ Redpanda (events)  │
└──────────────────────────────────────────────────────────────────┘
```

### 13.4 Request path summary

| Operation | Path |
|-----------|------|
| Login | Browser → Java `POST /api/auth/login` |
| Create tournament | Browser → Java `POST /api/tournaments` |
| Generate fixtures | Browser → Java `POST /api/tournaments/{id}/fixtures/generate` |
| Open scorer | Browser → Go WS `/ws/matches/{id}/score` |
| Submit ball | Browser → Go WS message `ball.bowled` |
| View live score (fan) | Browser → Go WS `/ws/matches/{id}/watch` OR poll Java `GET /api/matches/{id}/scoreboard` |
| View points table | Browser → Java `GET /api/tournaments/{id}/standings` |

---

## 14. Component Design

### 14.1 Frontend — `web/`

**Technology:** React 18, Vite 5, JavaScript (JSX), react-router-dom

**Sub-applications (same repo, route-based):**

| Route prefix | Purpose | Primary user |
|--------------|---------|--------------|
| `/` | Home, live matches | Fan |
| `/auth/*` | Login, register | All |
| `/tournaments/:slug` | Public tournament page | Fan |
| `/matches/:id` | Public live match | Fan |
| `/admin/*` | Organizer dashboard | Organizer |
| `/score/:matchId` | Scorer pad | Scorer |

**Key frontend modules:**

```
web/src/
├── main.jsx                 # Entry, router
├── api/
│   ├── client.js            # fetch wrapper + JWT header
│   └── endpoints.js         # URL constants
├── ws/
│   └── matchSocket.js       # WebSocket client with reconnect
├── context/
│   └── AuthContext.jsx      # User + token state
├── pages/                   # Route pages
├── components/              # Reusable UI
├── scorer/                  # Scoring pad components
│   ├── BallPad.jsx
│   ├── WicketDialog.jsx
│   └── OverSummary.jsx
└── styles/
```

**State management:** React Context + `useState`/`useReducer` for scorer state machine. No Redux unless complexity demands (Phase 2).

**API base URL:** `VITE_API_URL=http://localhost:8090/api`  
**WS base URL:** `VITE_WS_URL=ws://localhost:8091`

### 14.2 Java API — `api/`

**Technology:** Spring Boot 3.2, Java 21, Spring Data JPA, Spring Security, Spring Kafka, Spring Data Redis

**Package structure:**

```
com.sportrealm/
├── SportRealmApplication.java
├── config/
│   ├── SecurityConfig.java
│   ├── CorsConfig.java
│   └── KafkaConfig.java
├── controller/
│   ├── AuthController.java
│   ├── OrganizationController.java
│   ├── TournamentController.java
│   ├── TeamController.java
│   ├── PlayerController.java
│   ├── MatchController.java
│   └── PublicController.java
├── service/
│   ├── AuthService.java
│   ├── TournamentService.java
│   ├── FixtureService.java
│   ├── StandingsService.java
│   └── StatsProjectionService.java
├── repository/
│   └── (JPA repositories)
├── model/
│   └── (entities)
├── dto/
│   └── (request/response records)
├── security/
│   ├── JwtService.java
│   └── JwtAuthFilter.java
└── kafka/
    └── MatchEventConsumer.java
```

**Responsibilities:**

| Service | Responsibility |
|---------|----------------|
| `AuthService` | Register, login, JWT issue/validate |
| `TournamentService` | Tournament CRUD, publish, slug |
| `FixtureService` | Round-robin algorithm, match creation |
| `StandingsService` | Points table, NRR from completed matches |
| `StatsProjectionService` | Consume Kafka events, update aggregates |
| `MatchQueryService` | Read match metadata, event history (paginated) |

**What Java does NOT do in MVP:**

- Does not hold long-lived WebSocket connections for scoring (Go does)
- Does not validate ball-by-ball rules in request path (Go plugin does)

### 14.3 Go Engine — `engine/`

**Technology:** Go 1.22+, gorilla/websocket, go-redis, segmentio/kafka-go (or confluent-kafka-go)

**Package structure:**

```
engine/
├── cmd/engine/main.go
├── internal/
│   ├── config/config.go
│   ├── api/
│   │   ├── server.go
│   │   ├── ws_handler.go
│   │   └── health.go
│   ├── hub/
│   │   └── match_hub.go          # Per-match subscriber registry
│   ├── scoring/
│   │   ├── processor.go          # Event pipeline
│   │   └── repository.go         # Postgres event append
│   ├── sport/
│   │   ├── plugin.go             # Plugin interface
│   │   └── cricket/
│   │       ├── plugin.go
│   │       ├── validate.go
│   │       ├── apply.go
│   │       └── scoreboard.go
│   └── kafka/producer.go
```

**Responsibilities:**

| Component | Responsibility |
|-----------|----------------|
| `ws_handler` | Authenticate JWT, join match room |
| `processor` | Sequence events, call sport plugin, persist, publish |
| `match_hub` | Broadcast state to watchers + scorer ack |
| `cricket/plugin` | All cricket-specific rules |
| `repository` | INSERT into `match_events`, optional snapshot upsert |

**Event write path (Phase 1 decision):**

Go engine writes directly to Postgres `match_events` table using `pgx` driver for lowest latency. Java reads events for projections via Kafka consumer. Alternative: Go calls Java internal endpoint — rejected for MVP due to extra hop.

### 14.4 Infrastructure — Docker Compose

Services (same ports pattern as RunRealm, different DB name):

| Service | Container | Host port |
|---------|-----------|-----------|
| PostgreSQL | sportrealm-postgres | 5434 |
| Redis | sportrealm-redis | 6381 |
| Redpanda | sportrealm-redpanda | 9094 |

---

## 15. Multi-Sport Plugin Architecture

### 15.1 Design principle

The core platform knows about **matches, teams, tournaments, and generic events**. It does **not** know what a "wide" or a "goal" is — the **sport plugin** does.

### 15.2 Plugin interface (Go)

```go
// engine/internal/sport/plugin.go
type Plugin interface {
    SportKey() string
    Validate(state MatchState, event Event) error
    Apply(state MatchState, event Event) (MatchState, error)
    BuildScoreboard(state MatchState) ScoreboardJSON
    AllowedEventTypes() []string
}
```

### 15.3 Plugin interface (Java — for projections)

```java
public interface SportProjectionHandler {
    String sportKey();
    void onMatchCompleted(Match match, List<MatchEvent> events);
    void onEvent(MatchEvent event); // optional incremental
}
```

### 15.4 Plugin registry

```go
var registry = map[string]Plugin{
    "cricket": cricket.NewPlugin(),
    // "football": football.NewPlugin(),  // Phase 3
}
```

Frontend loads scorer UI by sport:

```javascript
// web/src/scorer/registry.js
export const scorerComponents = {
  cricket: CricketScorer,
  // football: FootballScorer,
};
```

### 15.5 Adding a new sport (checklist)

1. Define `sport` row in Postgres (`key`, `name`, `config_json`)
2. Implement Go plugin (validate, apply, scoreboard)
3. Implement Java projection handler (standings rules differ)
4. Build React scorer UI components
5. Add public match widgets
6. Document event types in `docs/sports/{sport}/EVENTS.md`

### 15.6 Cricket vs football (future) comparison

| Aspect | Cricket | Football |
|--------|---------|----------|
| Time model | Overs / balls | Minutes / halves |
| Score unit | Runs / wickets | Goals |
| Event granularity | Ball | Minute + event |
| Standings | NRR | Goal difference |
| Periods | Innings | Halves |

---

## 16. Cricket Scoring Domain (Phase 1)

### 16.1 Match formats (MVP)

| Format | Overs per innings | Innings |
|--------|-------------------|---------|
| T20 | 20 | 2 |
| T10 | 10 | 2 |
| ODI | 50 | 2 |
| Custom | 1–50 (config) | 2 |

### 16.2 Event types (cricket)

| Event type | Description |
|------------|-------------|
| `match.toss` | Toss winner, elected bat/bowl |
| `innings.start` | Innings number, batting/bowling teams |
| `innings.end` | Reason: all out, overs complete, declaration |
| `ball.bowled` | Legal or illegal delivery with outcome |
| `ball.undo` | Compensating event for last ball (Phase 1 optional) |
| `match.end` | Result summary |

### 16.3 Ball outcome model

```json
{
  "type": "ball.bowled",
  "innings": 1,
  "over": 5,
  "ballInOver": 3,
  "batsmanStrikerId": "uuid",
  "batsmanNonStrikerId": "uuid",
  "bowlerId": "uuid",
  "runsOffBat": 4,
  "extras": { "type": "NONE", "runs": 0 },
  "isLegalDelivery": true,
  "wicket": null
}
```

**Extras types:** `NONE`, `WIDE`, `NO_BALL`, `BYE`, `LEG_BYE`, `PENALTY`

**Wicket model:**

```json
{
  "type": "CAUGHT",
  "playerOutId": "uuid",
  "fielderId": "uuid",
  "bowlerCredited": true
}
```

**Wicket types MVP:** `BOWLED`, `CAUGHT`, `LBW`, `RUN_OUT`, `STUMPED`, `HIT_WICKET`

### 16.4 Strike rotation rules

- Odd runs off bat (1, 3, 5): striker ↔ non-striker swap
- End of over: swap striker/non-striker
- Wide/no-ball: re-bowl unless run-out on same ball (Phase 2)

### 16.5 Over counting

- Legal ball increments `ballInOver` 1..6 then new over
- Wide/no-ball: add runs, do NOT increment legal ball count (MVP standard)

### 16.6 Innings completion triggers

- 10 wickets fallen (all out)
- Overs completed (e.g. 20.0 overs in T20)
- Organizer ends innings manually (Phase 1 optional)

### 16.7 Match result

| Result type | Condition |
|-------------|-----------|
| `WIN_RUNS` | Chasing team overs completed with total > target |
| `WIN_WICKETS` | Target chased with wickets in hand |
| `TIE` | Scores level at end |
| `NO_RESULT` | Match abandoned before minimum overs |
| `SUPER_OVER` | Phase 2 |

### 16.8 NRR calculation

For each team in tournament:

```
NRR = (Total Runs Scored / Total Overs Faced) - (Total Runs Conceded / Total Overs Bowled)
```

Overs faced expressed as decimal: `overs + balls/6`

---

## 17. Data Model & Database Schema

### 17.1 Entity relationship overview

```
users ─────┬──── organization_members ──── organizations
           │
           └──── players (optional user_id)

organizations ──── tournaments ──── tournament_teams ──── teams
                      │                    │
                      │                    └── tournament_squads ── players
                      │
                      └── matches ──── match_events
                               │
                               └── match_officials (scorers)
```

### 17.2 Table definitions

#### `users`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| email | VARCHAR(255) UNIQUE NOT NULL | |
| password_hash | VARCHAR(255) | NULL if OAuth-only |
| display_name | VARCHAR(100) NOT NULL | |
| avatar_url | TEXT | |
| google_sub | VARCHAR(255) UNIQUE | Optional OAuth |
| created_at | TIMESTAMPTZ | |
| updated_at | TIMESTAMPTZ | |

#### `organizations`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| name | VARCHAR(200) NOT NULL | |
| slug | VARCHAR(100) UNIQUE NOT NULL | URL-safe |
| description | TEXT | |
| logo_url | TEXT | |
| owner_id | UUID FK → users | |
| created_at | TIMESTAMPTZ | |

#### `organization_members`

| Column | Type | Notes |
|--------|------|-------|
| org_id | UUID FK | |
| user_id | UUID FK | |
| role | VARCHAR(20) | OWNER, ADMIN, MEMBER |
| PK | (org_id, user_id) | |

#### `sports`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| key | VARCHAR(50) UNIQUE | `cricket` |
| name | VARCHAR(100) | |
| config_json | JSONB | Default rules |

#### `tournaments`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| org_id | UUID FK | |
| sport_id | UUID FK | |
| name | VARCHAR(200) | |
| slug | VARCHAR(100) | Unique per org |
| status | VARCHAR(20) | DRAFT, UPCOMING, LIVE, COMPLETED |
| format_config | JSONB | `{ "type": "T20", "overs": 20 }` |
| points_config | JSONB | `{ "win": 2, "tie": 1, "loss": 0 }` |
| start_date | DATE | |
| end_date | DATE | |
| venue | VARCHAR(255) | Default venue |
| logo_url | TEXT | |
| banner_url | TEXT | |
| created_at | TIMESTAMPTZ | |

#### `teams`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| org_id | UUID FK | |
| name | VARCHAR(200) | |
| short_name | VARCHAR(10) | e.g. MI |
| logo_url | TEXT | |

#### `players`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| org_id | UUID FK | Nullable for global player pool |
| user_id | UUID FK | Optional link to account |
| name | VARCHAR(200) | |
| created_at | TIMESTAMPTZ | |

#### `tournament_teams`

| Column | Type | Notes |
|--------|------|-------|
| tournament_id | UUID FK | |
| team_id | UUID FK | |
| group_name | VARCHAR(50) | e.g. Group A |
| PK | (tournament_id, team_id) | |

#### `tournament_squads`

| Column | Type | Notes |
|--------|------|-------|
| tournament_id | UUID FK | |
| team_id | UUID FK | |
| player_id | UUID FK | |
| jersey_number | INT | Optional |

#### `matches`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| tournament_id | UUID FK | |
| sport_id | UUID FK | Denormalized for queries |
| home_team_id | UUID FK | Batting team for toss display |
| away_team_id | UUID FK | |
| round | VARCHAR(50) | League, SF, Final |
| match_number | INT | |
| scheduled_at | TIMESTAMPTZ | |
| venue | VARCHAR(255) | |
| status | VARCHAR(20) | SCHEDULED, LIVE, etc. |
| toss_json | JSONB | `{ "winnerTeamId", "elected": "BAT" }` |
| result_json | JSONB | Set on completion |
| created_at | TIMESTAMPTZ | |

#### `match_officials`

| Column | Type | Notes |
|--------|------|-------|
| match_id | UUID FK | |
| user_id | UUID FK | |
| role | VARCHAR(20) | SCORER, UMPIRE |
| PK | (match_id, user_id, role) | |

#### `match_events` (append-only — source of truth)

| Column | Type | Notes |
|--------|------|-------|
| id | UUID PK | |
| match_id | UUID FK | Indexed |
| sequence_num | BIGINT NOT NULL | Per-match monotonic |
| event_type | VARCHAR(50) NOT NULL | |
| payload_json | JSONB NOT NULL | Sport-specific body |
| created_at | TIMESTAMPTZ | |
| created_by | UUID FK → users | Scorer |
| client_event_id | UUID | Idempotency key from client |
| UNIQUE | (match_id, sequence_num) | |
| UNIQUE | (match_id, client_event_id) | Where not null |

#### `match_snapshots` (optional cache)

| Column | Type | Notes |
|--------|------|-------|
| match_id | UUID PK | |
| sequence_num | BIGINT | Last applied |
| state_json | JSONB | Full derived state |
| updated_at | TIMESTAMPTZ | |

#### `player_tournament_stats` (projection)

| Column | Type | Notes |
|--------|------|-------|
| tournament_id | UUID | |
| player_id | UUID | |
| stats_json | JSONB | `{ runs, balls, wickets, ... }` |
| PK | (tournament_id, player_id) | |

#### `tournament_standings` (projection)

| Column | Type | Notes |
|--------|------|-------|
| tournament_id | UUID | |
| team_id | UUID | |
| played | INT | |
| won | INT | |
| lost | INT | |
| tied | INT | |
| no_result | INT | |
| points | INT | |
| nrr | DECIMAL(6,3) | |
| PK | (tournament_id, team_id) | |

### 17.3 Indexes

```sql
CREATE INDEX idx_match_events_match_seq ON match_events(match_id, sequence_num);
CREATE INDEX idx_matches_tournament ON matches(tournament_id);
CREATE INDEX idx_matches_status ON matches(status) WHERE status = 'LIVE';
CREATE INDEX idx_tournaments_slug ON tournaments(org_id, slug);
CREATE INDEX idx_players_name_trgm ON players USING gin (name gin_trgm_ops); -- Phase 2 search
```

### 17.4 Seed data (demo)

- 1 sport: cricket
- 1 org: "Demo Cricket League"
- 4 teams, 11 players each
- 1 T20 tournament, 6 league matches

---

## 18. Event Sourcing & Match State

### 18.1 Principles

1. **Never UPDATE** scoring state in place — only **INSERT** events
2. **Current state** = fold(all events) using sport plugin
3. **Snapshots** every N events (e.g. 24 balls) for fast recovery
4. **Undo** = new compensating event, not DELETE

### 18.2 MatchState (in-memory / Redis)

```json
{
  "matchId": "uuid",
  "sportKey": "cricket",
  "status": "LIVE",
  "innings": 1,
  "battingTeamId": "uuid",
  "bowlingTeamId": "uuid",
  "score": { "runs": 87, "wickets": 2, "overs": 10, "balls": 3 },
  "target": null,
  "striker": { "playerId": "uuid", "runs": 34, "balls": 28 },
  "nonStriker": { "playerId": "uuid", "runs": 12, "balls": 15 },
  "currentBowler": { "playerId": "uuid", "overs": 2, "balls": 3, "runs": 18, "wickets": 1 },
  "lastEvents": []
}
```

### 18.3 Rebuilding state

```
On engine start / reconnect:
  1. Load latest snapshot for match (if exists)
  2. Load events where sequence_num > snapshot.sequence_num
  3. Apply each event via cricket plugin
  4. Serve WebSocket clients current state
```

### 18.4 Compensating event (undo)

```json
{
  "type": "ball.undo",
  "undoesSequence": 42,
  "reason": "Wrong batsman selected"
}
```

Plugin reverses effect of event 42 and marks it undone in state metadata.

---

## 19. API Design (REST)

**Base URL:** `http://localhost:8090/api`  
**Auth header:** `Authorization: Bearer <jwt>`

### 19.1 Auth

| Method | Path | Body | Response |
|--------|------|------|----------|
| POST | `/auth/register` | `{ email, password, displayName }` | `{ token, user }` |
| POST | `/auth/login` | `{ email, password }` | `{ token, user }` |
| GET | `/auth/me` | — | `{ user }` |

### 19.2 Organizations

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/organizations` | Yes | Create org |
| GET | `/organizations/{id}` | Member | Get org |
| GET | `/organizations/{id}/tournaments` | Member | List tournaments |
| POST | `/organizations/{id}/members` | Admin | Invite member |

### 19.3 Tournaments

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/organizations/{orgId}/tournaments` | Admin | Create |
| GET | `/tournaments/{id}` | Member/Public | Details |
| PATCH | `/tournaments/{id}` | Admin | Update |
| POST | `/tournaments/{id}/publish` | Admin | DRAFT → UPCOMING |
| GET | `/public/tournaments/{slug}` | No | Public page data |

### 19.4 Teams & players

| Method | Path | Description |
|--------|------|-------------|
| POST | `/organizations/{orgId}/teams` | Create team |
| POST | `/organizations/{orgId}/players` | Create player |
| POST | `/tournaments/{id}/teams` | Register team in tournament |
| POST | `/tournaments/{id}/squads` | Add player to squad |
| POST | `/tournaments/{id}/import/csv` | Bulk import |

### 19.5 Fixtures & matches

| Method | Path | Description |
|--------|------|-------------|
| POST | `/tournaments/{id}/fixtures/generate` | `{ type: "ROUND_ROBIN" }` |
| GET | `/tournaments/{id}/matches` | List matches |
| GET | `/matches/{id}` | Match detail |
| POST | `/matches/{id}/officials` | Assign scorer |
| POST | `/matches/{id}/toss` | Record toss |
| POST | `/matches/{id}/start` | SCHEDULED → LIVE |
| GET | `/matches/{id}/scoreboard` | Current score (from Redis or rebuild) |
| GET | `/matches/{id}/events?page=0&size=50` | Event history |

### 19.6 Standings

| Method | Path | Description |
|--------|------|-------------|
| GET | `/tournaments/{id}/standings` | Points table |
| GET | `/tournaments/{id}/leaderboard/batting` | Top run scorers |
| GET | `/tournaments/{id}/leaderboard/bowling` | Top wicket takers |

### 19.7 Public

| Method | Path | Description |
|--------|------|-------------|
| GET | `/public/live` | All LIVE matches |
| GET | `/public/search?q=` | Basic search |

### 19.8 Standard error response

```json
{
  "error": "VALIDATION_ERROR",
  "message": "Email already registered",
  "timestamp": "2026-06-18T10:00:00Z",
  "path": "/api/auth/register"
}
```

### 19.9 HTTP status codes

| Code | Usage |
|------|-------|
| 200 | Success |
| 201 | Created |
| 400 | Validation error |
| 401 | Missing/invalid JWT |
| 403 | Not allowed for this match/org |
| 404 | Not found |
| 409 | Conflict (duplicate slug) |
| 500 | Server error |

---

## 20. WebSocket Protocol (Go Engine)

**URL:** `ws://localhost:8091/ws/matches/{matchId}/score?token=<jwt>` (scorer)  
**URL:** `ws://localhost:8091/ws/matches/{matchId}/watch` (fan — no auth MVP)

### 20.1 Message envelope

All messages JSON:

```json
{
  "type": "message_type",
  "payload": { },
  "clientEventId": "uuid-optional",
  "timestamp": "2026-06-18T10:00:00Z"
}
```

### 20.2 Client → Server (scorer)

| type | Description |
|------|-------------|
| `event.submit` | New scoring event `{ eventType, data }` |
| `ping` | Keepalive |

### 20.3 Server → Client

| type | Description |
|------|-------------|
| `state.full` | Full scoreboard on connect |
| `state.patch` | Delta update (Phase 2) |
| `event.ack` | `{ sequenceNum, clientEventId }` |
| `event.reject` | `{ reason, code }` |
| `pong` | Keepalive |

### 20.4 Connection lifecycle

1. Client connects with JWT (scorer) or open (fan)
2. Server sends `state.full`
3. Scorer sends `event.submit` for each ball
4. Server validates, persists, broadcasts `state.full` or patch to all in room
5. On disconnect, client reconnects → server sends `state.full` from rebuilt state

### 20.5 Hub design

```go
type MatchHub struct {
    matchID    string
    scorers    map[*Conn]bool
    watchers   map[*Conn]bool
    mu         sync.RWMutex
}
```

Broadcast to all watchers + scorer ack separately.

---

## 21. Kafka / Redpanda Topics & Consumers

### 21.1 Topics

| Topic | Producer | Key | Payload |
|-------|----------|-----|---------|
| `match.events` | Go engine | `matchId` | Full event JSON |
| `match.completed` | Go engine | `matchId` | Result summary |
| `tournament.standings.refresh` | Java | `tournamentId` | Trigger recalc |

### 21.2 Consumer groups

| Consumer | Group | Action |
|----------|-------|--------|
| `StatsProjectionConsumer` | `sportrealm-stats` | Update `player_tournament_stats` |
| `StandingsConsumer` | `sportrealm-standings` | Recompute on match.completed |
| `AuditLogger` (optional) | `sportrealm-audit` | Log to file |

### 21.3 Event payload (Kafka)

```json
{
  "eventId": "uuid",
  "matchId": "uuid",
  "tournamentId": "uuid",
  "sportKey": "cricket",
  "sequenceNum": 42,
  "eventType": "ball.bowled",
  "payload": { },
  "createdAt": "2026-06-18T10:00:00Z",
  "createdBy": "user-uuid"
}
```

### 21.4 Retention

- MVP: 7 days retention (Redpanda default config)
- Production: 30 days or compacted topics for latest standings

---

## 22. Redis Data Structures & Caching

### 22.1 Keys

| Key pattern | Type | TTL | Value |
|-------------|------|-----|-------|
| `match:{id}:scoreboard` | STRING (JSON) | 24h after match end | Full live scoreboard |
| `match:{id}:seq` | STRING | 24h | Last sequence number |
| `live:matches` | SET | — | Match IDs with status LIVE |
| `auth:ratelimit:{ip}` | STRING counter | 60s | Login attempt count |
| `ws:room:{matchId}:count` | STRING | — | Connected watcher count |

### 22.2 Cache invalidation

- On each scoring event: `SET match:{id}:scoreboard`
- On match complete: remove from `live:matches`, keep scoreboard 24h
- Java read path: try Redis first, fallback to Postgres event replay

### 22.3 Pub/Sub (horizontal scale Phase 2)

When multiple Go engine instances:

- Engine publishes to `channel:match:{id}` on state change
- All instances subscribe and forward to local WebSocket clients

---

## 23. Authentication & Authorization

### 23.1 JWT structure

```json
{
  "sub": "user-uuid",
  "email": "user@example.com",
  "name": "Ravi Kumar",
  "iat": 1718700000,
  "exp": 1718786400
}
```

**Algorithm:** HS256  
**Secret:** `JWT_SECRET` env var (256-bit random in production)

### 23.2 Authorization checks

| Action | Check |
|--------|-------|
| Create tournament | User is ORG_ADMIN+ |
| Start match | User is TOURNAMENT_ADMIN or assigned SCORER |
| Submit scoring event | User is assigned SCORER for match |
| View admin dashboard | Org member |
| View public match | No auth |

### 23.3 Google OAuth (optional)

- Frontend: `@react-oauth/google` (same as RunRealm)
- Backend: verify ID token, upsert user by `google_sub`
- Free: Google Cloud OAuth client (no billing required for auth)

### 23.4 CORS

```java
// Allow web dev server
allowedOrigins = ["http://localhost:5173"]
```

---

## 24. Frontend Application Design

### 24.1 Design principles

1. **Mobile-first scorer UI** — large tap targets (min 48px)
2. **Desktop-first admin** — tables, wizards, bulk actions
3. **Minimal deps** — no paid component libraries
4. **Progressive enhancement** — fan page works without WS (poll every 5s)

### 24.2 Global layout

```
┌─────────────────────────────────────────────┐
│ Header: Logo | Live | Tournaments | Login   │
├─────────────────────────────────────────────┤
│                                             │
│              Page Content                   │
│                                             │
├─────────────────────────────────────────────┤
│ Footer: About | GitHub | Demo               │
└─────────────────────────────────────────────┘
```

Admin layout adds left sidebar navigation.

### 24.3 Scorer pad layout (mobile)

```
┌─────────────────────────┐
│ MI 87/2 (10.3) vs CSK   │
│ Striker: 34(28)         │
├─────────────────────────┤
│ [0][1][2][3][4][6]      │
│ [WD][NB][W][LB][B]      │
├─────────────────────────┤
│ Last 6: 1 4 0 W 2 1     │
├─────────────────────────┤
│ [Undo]     [End Over]   │
└─────────────────────────┘
```

### 24.4 Environment variables

```bash
# web/.env
VITE_API_URL=http://localhost:8090/api
VITE_WS_URL=ws://localhost:8091
VITE_GOOGLE_CLIENT_ID=optional
```

---

## 25. Screen Inventory & UI Specifications

### 25.1 Public screens

| Screen | Route | Key elements |
|--------|-------|--------------|
| Home | `/` | Live matches carousel, featured tournaments |
| Live list | `/live` | Filter by sport, match cards |
| Tournament public | `/tournaments/:slug` | Banner, tabs: Matches, Standings, Stats |
| Match public | `/matches/:id` | Live score, scorecard tabs, overs list |
| Player public | `/players/:id` | Stats, recent innings |
| Search results | `/search?q=` | Combined results list |

### 25.2 Auth screens

| Screen | Route |
|--------|-------|
| Login | `/auth/login` |
| Register | `/auth/register` |

### 25.3 Admin screens (authenticated)

| Screen | Route | Key actions |
|--------|-------|-------------|
| Dashboard | `/admin` | Org selector, quick stats |
| Org settings | `/admin/org` | Edit name, members |
| Tournament list | `/admin/tournaments` | Create, duplicate |
| Tournament wizard | `/admin/tournaments/new` | 5-step flow |
| Tournament detail | `/admin/tournaments/:id` | Teams, fixtures, settings |
| Match detail admin | `/admin/matches/:id` | Assign scorer, reschedule |
| Team management | `/admin/teams` | CRUD |
| Player management | `/admin/players` | CRUD, import |

### 25.4 Scorer screens

| Screen | Route |
|--------|-------|
| Scorer match setup | `/score/:matchId/setup` | Playing XI, toss |
| Scorer pad | `/score/:matchId` | Ball entry |
| Innings break | `/score/:matchId/break` | Summary, start innings 2 |

---

## 26. Offline Scoring & Sync Strategy

**Phase 2 — documented here for design completeness**

### 26.1 Problem

Mobile network at cricket grounds is often unreliable.

### 26.2 Approach

1. Scorer PWA stores pending events in **IndexedDB** queue
2. Each event has `clientEventId` (UUID generated client-side)
3. On reconnect, events sent in order via WebSocket
4. Server deduplicates by `(match_id, client_event_id)`
5. If server sequence diverges, server sends `state.full` and client replays unsent only

### 26.3 Conflict policy

- **Scoring events:** Server is authoritative; scorer must accept `state.full` on conflict
- **Metadata edits (time/venue):** Last-write-wins in Java API

---

## 27. Search & Discovery

### 27.1 Phase 1

Simple SQL:

```sql
SELECT * FROM tournaments t
JOIN organizations o ON t.org_id = o.id
WHERE t.name ILIKE '%' || :q || '%'
  AND t.status != 'DRAFT'
LIMIT 20;
```

### 27.2 Phase 2

Postgres full-text:

```sql
ALTER TABLE players ADD COLUMN search_vector tsvector;
CREATE INDEX idx_players_fts ON players USING gin(search_vector);
```

### 27.3 Live discovery

Redis set `live:matches` polled by Java `GET /public/live` every request (set is small).

---

## 28. File Storage & Media

### 28.1 Phase 1 — local filesystem

```
uploads/
├── orgs/{orgId}/logo.png
├── tournaments/{id}/banner.jpg
└── teams/{id}/logo.png
```

Java serves via `GET /api/files/{path}` or static resource handler.

### 28.2 Phase 2 — MinIO (optional, still free)

Docker service `minio` on port 9000, S3-compatible SDK in Java.

### 28.3 Upload limits

| Type | Max size | Formats |
|------|----------|---------|
| Logo | 2 MB | PNG, JPG, WebP |
| Banner | 5 MB | PNG, JPG, WebP |

---

## 29. Notifications (Phase 2)

| Event | Channel |
|-------|---------|
| Match starting in 1 hour | Email (Java Mail + free Gmail SMTP) or in-app |
| Match result | WebSocket to followers |
| Scorer assigned | Email |

MVP: no notifications — share links manually via WhatsApp.

---

## 30. Error Handling & Idempotency

### 30.1 Scoring errors (Go → client)

| Code | Meaning | Client action |
|------|---------|---------------|
| `INVALID_STATE` | Ball when match not LIVE | Show error toast |
| `INVALID_EVENT` | Plugin validation failed | Show reason |
| `UNAUTHORIZED` | Not assigned scorer | Redirect login |
| `DUPLICATE_EVENT` | Same clientEventId | Treat as ack |
| `SEQUENCE_GAP` | Missing events | Request state.full |

### 30.2 Idempotency

- Client generates `clientEventId` per tap
- DB unique constraint `(match_id, client_event_id)`
- On duplicate INSERT, return existing sequence as ack

### 30.3 Transaction boundaries

- Event append + sequence increment + Redis update: best-effort ordering
- If Redis fails after Postgres commit: Kafka consumer or next read repairs Redis from events

---

## 31. Security Design

### 31.1 Threat model (student scope)

| Threat | Mitigation |
|--------|------------|
| Stolen JWT | Short expiry, HTTPS |
| Unauthorized scoring | Match official check in Go |
| SQL injection | JPA parameterized queries, pgx prepared statements |
| XSS | React escapes by default; sanitize rich text if added |
| CSRF | JWT in header (not cookie) for API |
| Brute force login | Redis rate limit 5/min per IP |
| File upload abuse | Type/size validation, random filenames |

### 31.2 Secrets management

| Secret | Storage |
|--------|---------|
| JWT_SECRET | Env var, not in git |
| DB password | docker-compose.yml for local only; env in prod |
| Google client secret | Env var |

### 31.3 `.gitignore`

```
.env
uploads/
*.pid
.bin/
target/
node_modules/
```

---

## 32. Deployment & Infrastructure

### 32.1 Local (primary for student project)

```bash
./scripts/start-infra.sh   # Docker: Postgres, Redis, Redpanda
./scripts/start-all.sh     # Go engine + Java API
cd web && npm run dev      # React
```

### 32.2 Production-like free deployment (optional)

| Component | Option |
|-----------|--------|
| Frontend | Netlify / Vercel / GitHub Pages (static `npm run build`) |
| Java + Go | Oracle Cloud Free VM (ARM, 4 OCPU) running Docker Compose |
| Postgres | Neon free tier OR Postgres on same VM |
| Redis | Upstash free OR Redis on same VM |
| Domain | Free subdomain or student domain |

### 32.3 Single VM Docker Compose (demo cloud)

All services on one VM:

- `nginx` reverse proxy → web static, `/api` → Java, `/ws` → Go
- Let's Encrypt via Certbot (free HTTPS)

### 32.4 Resource requirements (minimum)

| Resource | Local dev |
|----------|-----------|
| RAM | 8 GB recommended |
| CPU | 4 cores |
| Disk | 10 GB |

---

## 33. Repository & Project Structure

```
sportrealm/
├── docs/
│   ├── HLD.md                    # This document
│   ├── CRICKET_RULES.md          # Future
│   └── SETUP.md                  # Future
├── web/                          # React + Vite
│   ├── package.json
│   ├── vite.config.js
│   ├── index.html
│   └── src/
├── api/                          # Spring Boot
│   ├── pom.xml
│   └── src/main/java/com/sportrealm/
├── engine/                       # Go
│   ├── go.mod
│   ├── cmd/engine/main.go
│   └── internal/
├── scripts/
│   ├── start-infra.sh
│   ├── start-all.sh
│   └── seed-demo.sh
├── docker-compose.yml
├── .gitignore
└── README.md
```

---

## 34. Local Development Setup

### 34.1 Prerequisites

| Tool | Version |
|------|---------|
| Java JDK | 21 |
| Maven | 3.9+ |
| Go | 1.22+ |
| Node.js | 20 LTS |
| Docker Desktop | Latest |

### 34.2 First-time setup

```bash
git clone <repo>
cd sportrealm
./scripts/start-infra.sh
./scripts/start-all.sh
cd web && npm install && npm run dev
```

Open http://localhost:5173

### 34.3 Default credentials (seed)

| User | Email | Password | Role |
|------|-------|----------|------|
| Demo Admin | admin@demo.local | demo1234 | Org owner |
| Demo Scorer | scorer@demo.local | demo1234 | Scorer |

### 34.4 Health checks

| Service | URL |
|---------|-----|
| Java API | `GET http://localhost:8090/api/health` |
| Go engine | `GET http://localhost:8091/health` |

---

## 35. Testing Strategy

### 35.1 Java (JUnit 5)

| Layer | Tests |
|-------|-------|
| Unit | `StandingsService`, `FixtureService`, NRR calculation |
| Integration | `@SpringBootTest` + Testcontainers Postgres |
| API | `@WebMvcTest` controllers |

### 35.2 Go

| Layer | Tests |
|-------|-------|
| Unit | Cricket plugin: validate, apply, over progression |
| Integration | Event processor with test Redis |

Example test cases:

- Wide does not increment legal ball
- End of over swaps strike
- Wicket on last ball of over → new bowler next over
- Target calculation innings 2

### 35.3 Frontend

| Tool | Usage |
|------|-------|
| Vitest | Unit tests for utils |
| Manual | Scorer pad E2E on mobile viewport |

### 35.4 Load test (optional)

- `k6` script: 50 WebSocket clients on one match, script provided in `scripts/load/` (Phase 2)

---

## 36. Observability (Free Tier)

| Concern | Tool | Cost |
|---------|------|------|
| Logs | SLF4J → stdout, Docker logs | Free |
| Go logs | `log/slog` structured JSON | Free |
| Errors | Console + file (no Sentry paid) | Free |
| Metrics | Spring Actuator `/actuator/health` | Free |
| Tracing | Skip for MVP | — |

### 36.1 Log format

```
2026-06-18T10:00:00Z INFO  [matchId=abc] event appended seq=42 type=ball.bowled
```

---

## 37. Performance & Scalability Targets

### 37.1 MVP targets (localhost)

| Metric | Target |
|--------|--------|
| Event processing | < 50 ms |
| WS broadcast | < 100 ms |
| Standings recalc | < 2 s after match end |
| DB event replay (200 balls) | < 500 ms |

### 37.2 Scale path (documentation only)

1. **Vertical scale** — bigger VM
2. **Go replicas** — Redis pub/sub for WS fan-out
3. **Read replicas** — Postgres for public pages
4. **Partition events** — by `match_id` hash

---

## 38. Disaster Recovery & Backup

### 38.1 Student project (minimal)

| Data | Backup |
|------|--------|
| Postgres | `pg_dump` script weekly |
| Redis | Ephemeral — rebuild from events |
| Kafka | Ephemeral — events already in Postgres |
| Uploads | Copy `uploads/` folder |

### 38.2 Recovery procedure

1. Restore Postgres dump
2. Restart engine — replays Redis from latest events on first read
3. Recompute standings job for active tournaments

---

## 39. Risk Register & Mitigations

| ID | Risk | Impact | Likelihood | Mitigation |
|----|------|--------|------------|------------|
| R1 | Cricket rules complexity | High | High | Strict MVP format scope; document in CRICKET_RULES.md |
| R2 | Offline sync bugs | Medium | Medium | Phase 2; idempotency from day 1 |
| R3 | WebSocket disconnect during score | Medium | High | Reconnect + state.full |
| R4 | Team scope creep | High | High | Phased delivery; non-goals list |
| R5 | Free hosting limits | Low | Medium | Primary demo local; cloud optional |
| R6 | Go/Java duplication | Medium | Medium | Clear boundary: Go=live, Java=CRUD+projections |
| R7 | Postgres event table growth | Low | Low | Partitioning plan documented |

---

## 40. Future Extensions

| Extension | Effort | Depends on |
|-----------|--------|------------|
| Football plugin | 3–4 weeks | Plugin architecture |
| Knockout fixtures | 1 week | FixtureService |
| DLS calculator | 2 weeks | Cricket rules doc |
| OBS score ticker | 1 week | Public WS read-only URL |
| React Native app | 6+ weeks | Stable API |
| Multi-tenancy billing | 4+ weeks | Auth + org model (already have) |
| Elasticsearch search | 1 week | Traffic |

---

## 41. Glossary

| Term | Definition |
|------|------------|
| **Ball** | One delivery in cricket |
| **Over** | Six legal deliveries |
| **NRR** | Net Run Rate — tiebreaker in league tables |
| **Event sourcing** | Store changes as sequence of events, not mutable state |
| **Plugin** | Sport-specific rules module |
| **Projection** | Derived read model (standings, stats) from events |
| **Scorer** | Person entering live match data |
| **Compensating event** | New event that reverses a previous mistake |
| **Redpanda** | Kafka-compatible message broker, runs in Docker free |

---

## Appendix A — Match State Machine

```
                    ┌─────────────┐
                    │  SCHEDULED  │
                    └──────┬──────┘
                           │ start (toss recorded, XI set)
                           ▼
                    ┌─────────────┐
         ┌─────────│    LIVE     │─────────┐
         │         └──────┬──────┘         │
         │ abandon        │ innings break  │ complete
         ▼                ▼                ▼
  ┌─────────────┐  ┌─────────────┐  ┌─────────────┐
  │ ABANDONED   │  │INNINGS_BREAK│  │  COMPLETED  │
  └─────────────┘  └──────┬──────┘  └─────────────┘
                          │ start innings 2
                          ▼
                   (back to LIVE)
```

---

## Appendix B — Sample Event Payloads

### B.1 Toss

```json
{
  "type": "match.toss",
  "winnerTeamId": "team-uuid-mi",
  "elected": "BAT"
}
```

### B.2 Innings start

```json
{
  "type": "innings.start",
  "inningsNumber": 1,
  "battingTeamId": "team-uuid-mi",
  "bowlingTeamId": "team-uuid-csk",
  "strikerId": "player-1",
  "nonStrikerId": "player-2",
  "bowlerId": "player-9"
}
```

### B.3 Ball — four runs

```json
{
  "type": "ball.bowled",
  "innings": 1,
  "over": 0,
  "ballInOver": 1,
  "batsmanStrikerId": "player-1",
  "batsmanNonStrikerId": "player-2",
  "bowlerId": "player-9",
  "runsOffBat": 4,
  "extras": { "type": "NONE", "runs": 0 },
  "isLegalDelivery": true,
  "wicket": null
}
```

### B.4 Ball — wicket caught

```json
{
  "type": "ball.bowled",
  "innings": 1,
  "over": 5,
  "ballInOver": 4,
  "runsOffBat": 0,
  "extras": { "type": "NONE", "runs": 0 },
  "isLegalDelivery": true,
  "wicket": {
    "type": "CAUGHT",
    "playerOutId": "player-3",
    "fielderId": "player-10",
    "bowlerCredited": true
  }
}
```

### B.5 Match end

```json
{
  "type": "match.end",
  "resultType": "WIN_WICKETS",
  "winnerTeamId": "team-uuid-mi",
  "margin": 5,
  "marginUnit": "WICKETS"
}
```

---

## Appendix C — Sample API Responses

### C.1 Public live match scoreboard

```json
{
  "matchId": "uuid",
  "status": "LIVE",
  "format": "T20",
  "teams": {
    "home": { "id": "uuid", "name": "MI", "shortName": "MI" },
    "away": { "id": "uuid", "name": "CSK", "shortName": "CSK" }
  },
  "innings": 2,
  "battingTeamId": "uuid",
  "score": { "runs": 142, "wickets": 4, "overs": 18, "balls": 2 },
  "target": 186,
  "striker": { "name": "Rohit", "runs": 56, "balls": 41 },
  "nonStriker": { "name": "SKY", "runs": 23, "balls": 15 },
  "bowler": { "name": "Jadeja", "overs": 3, "balls": 2, "runs": 22, "wickets": 1 },
  "recentBalls": ["1", "4", "0", "W", "2", "1"]
}
```

### C.2 Standings

```json
{
  "tournamentId": "uuid",
  "standings": [
    {
      "position": 1,
      "team": { "id": "uuid", "name": "MI", "shortName": "MI" },
      "played": 3,
      "won": 2,
      "lost": 1,
      "tied": 0,
      "noResult": 0,
      "points": 4,
      "nrr": 1.245
    }
  ],
  "updatedAt": "2026-06-18T18:00:00Z"
}
```

---

## Appendix D — Port & Environment Reference

### D.1 Ports (local)

| Service | Port |
|---------|------|
| React (Vite) | 5173 |
| Java API | 8090 |
| Go Engine | 8091 |
| PostgreSQL | 5434 |
| Redis | 6381 |
| Redpanda (Kafka) | 9094 |

### D.2 Java environment variables

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5434/sportrealm
SPRING_DATASOURCE_USERNAME=sportrealm
SPRING_DATASOURCE_PASSWORD=sportrealm
SPRING_DATA_REDIS_PORT=6381
SPRING_KAFKA_BOOTSTRAP_SERVERS=localhost:9094
JWT_SECRET=change-me-in-production-min-32-chars
SERVER_PORT=8090
```

### D.3 Go environment variables

```bash
PORT=8091
REDIS_ADDR=localhost:6381
KAFKA_BROKERS=localhost:9094
DATABASE_URL=postgres://sportrealm:sportrealm@localhost:5434/sportrealm?sslmode=disable
JWT_SECRET=change-me-in-production-min-32-chars
API_URL=http://localhost:8090
```

---

## Document revision history

| Version | Date | Author | Changes |
|---------|------|--------|---------|
| 1.0 | June 2026 | SportRealm team | Initial comprehensive HLD |

---

*End of HLD*
