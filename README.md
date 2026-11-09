# Ghost — Threat Intelligence Platform

A Docker-Desktop/WSL2 proof of concept that aggregates security news
and advisories from multiple public feeds and presents them in a single
cyberpunk-styled console.

---

## Project Overview

**Ghost** is a Cyber Threat Intelligence (CTI) dashboard that aggregates
security news and advisories from multiple public feeds and presents them
in a single cyberpunk-styled console. It is a self-contained full-stack
application that runs entirely in Docker.

### Architecture

```
┌──────────────────────┐        ┌──────────────────────┐
│   Frontend (:8080)   │  /api  │   Backend  (:8081)   │
│   React 18 + Vite    │ ──────▶│   Spring Boot 3.2.5  │
│   served by nginx    │  /ws   │   (Java 17, H2 file) │
└──────────────────────┘        └──────────────────────┘
                                         │
                                         ▼
                          Security news feeds (12 sources):
                          BleepingComputer, The Hacker News,
                          Dark Reading, Krebs on Security,
                          SecurityWeek, CISA Advisories, …
```

| Component | Tech | Port | Image |
|-----------|------|------|-------|
| Backend   | Spring Boot 3.2.5 / Java 17 / H2 (file) | `8081` | `threat-intel-platform-backend` |
| Frontend  | React 18 / Vite 5 / nginx | `8080` | `threat-intel-platform-frontend` |

### Features
- **Live security news aggregation** from 12 sources (RSS/HTML scraping), refreshed on a schedule.
- **Dashboard overview** with severity breakdowns and source statistics.
- **Watchlist** with keyword/alias matching and automatic alerts.
- **Alerts** with acknowledgement workflow and test-alert support.
- **Exploit discovery** from news articles (PoC links, exploit references).
- **Three UI themes:** Cyberpunk (matrix green, default), Dark (red on dark), Light (red on white).
- **WebSocket push** (`/ws`) for live updates to the dashboard.
- **REST API** under `/api/**` secured with an API key.
- **Persistent H2 database** stored on the `sentinel-data` Docker volume.

### Key environment variables
| Variable | Default | Purpose |
|----------|---------|---------|
| `SENTINEL_API_KEY` | `sentinel-dashboard-key-2024` | API key for `/api/**` requests |
| `CORS_ALLOWED_ORIGIN` | `http://localhost:8080` | Allowed origin for CORS |

---

## Quick Start — Run the Dashboard (step by step)

This runs the self-contained Ghost CTI dashboard (backend + frontend) in Docker.

### Step 1 — Prerequisites
- **Docker Desktop** with the WSL 2 engine enabled.
- Allocate at least **2 GB RAM** to Docker Desktop.

Start Docker Desktop and wait until the engine is ready:
```powershell
docker info    # should print server info, not an error
```

### Step 2 — Build and start the stack
From the repository root (the folder containing `docker-compose.yml`):
```powershell
docker compose up -d --build
```
This builds both images and starts the containers in the background:
- `sentinel-backend`  →  http://localhost:8081
- `sentinel-frontend` →  http://localhost:8080

### Step 3 — Verify the services
```powershell
docker compose ps                          # both services should be "Up"
curl http://localhost:8080                 # returns the dashboard HTML
curl http://localhost:8081/api/news/sources  # returns the feed source list
```
The backend logs show news being fetched from each source:
```powershell
docker compose logs -f backend
```

### Step 4 — Open the dashboard
Open **http://localhost:8080** in your browser. Use the theme picker in the
sidebar to switch between **Cyberpunk**, **Dark**, and **Light**.

### Step 5 — Stop / restart
```powershell
docker compose stop        # stop containers, keep data
docker compose start       # restart
docker compose down        # stop and remove containers (volume kept)
docker compose down -v     # stop and delete the data volume too
```

### Optional — Run the Vite dev server (hot reload, port 5173)
For frontend development with hot module replacement, run Vite directly. Node.js
is required on the host (or run it inside a Node container):
```powershell
cd frontend
npm install
npm run dev                # serves http://localhost:5173, proxies /api → :8081
```

---

## Testing

Backend smoke tests run via Docker using Maven:
```powershell
bash backend/run-tests.sh
```
Tests cover Dashboard, Security News, Watchlist, and Alerts endpoints.