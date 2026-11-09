# Ghost — OpenCTI + Wazuh + Sysmon Threat Intelligence Platform

A Docker-Desktop/WSL2 proof of concept that deploys OpenCTI and Wazuh,
establishes a bidirectional IOC pipeline, and detects live IOCs on the
Windows host via the native Wazuh Agent + Sysmon.

---

## Project Overview

**Ghost** is a Cyber Threat Intelligence (CTI) dashboard that aggregates
security news and advisories from multiple public feeds and presents them
in a single cyberpunk-styled console. It is a self-contained full-stack
application that runs entirely in Docker — no external OpenCTI/Wazuh stack
is required for the dashboard itself.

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
The full OpenCTI + Wazuh + Sysmon PoC is documented further below.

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

## 0. Prerequisites (Task A)

1. **Enable WSL2** (PowerShell as Administrator):
   ```powershell
   dism.exe /online /enable-feature /featurename:Microsoft-Windows-Subsystem-Linux /all /norestart
   dism.exe /online /enable-feature /featurename:VirtualMachinePlatform /all /norestart
   wsl --set-default-version 2
   ```
2. Install **Docker Desktop for Windows** from https://www.docker.com/products/docker-desktop
   and ensure *"Use the WSL 2 based engine"* is enabled in Settings.
3. Allocate at least **8 GB RAM / 4 vCPU** to Docker Desktop (OpenCTI+ES is memory-heavy).

### Folder layout
```
C:\opencti\                       # OpenCTI stack
    .env
    docker-compose.yml
C:\wazuh-docker\                  # Wazuh stack (cloned repo)
    single-node\
        config\wazuh_cluster\
            ossec.conf
            rules\local_rules.xml
            etc\lists\
                opencti-ips
                opencti-hashes
C:\sentinel-sync\                 # Sync automation
    sync-intel.ps1
C:\Program Files (x86)\ossec-agent\   # Native Windows agent
    ossec.conf
    sysmon\sysmonconfig.xml
```

---

## 1. Deploy OpenCTI (Task B)

```powershell
mkdir C:\opencti
# Copy .env and docker-compose.yml from this bundle into C:\opencti\
cd C:\opencti
docker compose --env-file .env up -d
```
- UI: http://localhost:8080  (login with `OPENCTI_ADMIN_EMAIL` / `OPENCTI_ADMIN_PASSWORD`)
- The **AlienVault-OTX** connector (image `opencti/connectors-alienvault-otx:6.5.4`)
  starts automatically and imports pulses/indicators/observables every 12 h.
  For a higher rate limit, set `ALIENVAULT_OTX_API_KEY` in `.env`.

---

## 2. Deploy Wazuh (Task C)

```powershell
cd C:\
git clone https://github.com/wazuh/wazuh-docker.git -b v4.7.2
cd wazuh-docker\single-node

# Generate SSL certificates for indexer/dashboard/manager
docker compose -f generate-certs.yml run --rm generator

# Merge the OpenCTI <list> entries into the manager ossec.conf
#   (see wazuh-docker\manager-ossec.conf in this bundle)
# Place local_rules.xml into config\wazuh_cluster\rules\local_rules.xml
# Create empty CDB seed files so the manager boots cleanly:
mkdir config\wazuh_cluster\etc\lists
"" | Out-File -Encoding ascii -NoNewline config\wazuh_cluster\etc\lists\opencti-ips
"" | Out-File -Encoding ascii -NoNewline config\wazuh_cluster\etc\lists\opencti-hashes

# Bring the stack up
docker compose up -d
```
- Wazuh Dashboard: https://localhost:5601  (admin / wazuh-wui — change via indexer cert step)

### Manager `ossec.conf` additions (already in `wazuh-docker\manager-ossec.conf`)
```xml
<ruleset>
  ...
  <list>etc/lists/opencti-ips</list>
  <list>etc/lists/opencti-hashes</list>
</ruleset>
```

---

## 3. Sync Pipeline (Task D)

`sync\sync-intel.ps1` pulls malicious IPv4 + File observables from OpenCTI
GraphQL (`x_opencti_score > 50`), writes `key:value` CDB lists with **strict
LF endings** (CRLF stripped, no BOM), then reloads the manager:

```powershell
$env:OPENCTI_URL   = "http://localhost:8080"
$env:OPENCTI_TOKEN = "<your OpenCTI API token>"

C:\sentinel-sync\sync-intel.ps1
```

Schedule every 15 min via Task Scheduler, or run inside an Alpine cron
container that mounts `C:\wazuh-docker\single-node\config\wazuh_cluster\etc\lists`.

**Semantic consistency:** the script writes to
`...\config\wazuh_cluster\etc\lists\opencti-ips` and `opencti-hashes` — the
exact paths referenced by `<list>` in `ossec.conf` and by `<field>` in
`local_rules.xml`.

---

## 4. Custom Rules (Task E)

`wazuh-docker\local_rules.xml` defines:

| Rule ID | Sysmon Event | Field | CDB List | Level |
|--------:|-------------:|-------|----------|------:|
| 110101  | 3 (Network)  | `win.eventdata.destinationIp` | `etc/lists/opencti-ips`   | 12 |
| 110102  | 1 (Process)  | `win.eventdata.hashes`        | `etc/lists/opencti-hashes`| 12 |

Both IDs are within the user range 100000–120000 and use stable parent groups
`sysmon_event_3` / `sysmon_event_1` from the stock sysmon ruleset.

> **Operational note on 110102:** the `win.eventdata.hashes` field is emitted
> as `SHA256=<hash>,MD5=<hash>`. Wazuh CDB matching compares the field value
> against list keys. If exact-match misses occur, either (a) add a child
> decoder that extracts each hash into its own field, or (b) keep the list
> keys in the same `ALG=<hash>` form the agent emits. The script normalizes
> to bare lowercase hashes by default.

---

## 5. Windows Endpoint (Task F)

### Install Sysmon (SwiftOnSecurity baseline)
```powershell
# Run install-sysmon.ps1 from this bundle (downloads Sysmon + config)
.\windows-agent\install-sysmon.ps1
```
Or manually:
```powershell
sysmon64.exe -accepteula -i sysmonconfig.xml
```

### Install + configure the Wazuh Agent
1. Install the MSI from https://packages.wazuh.org/4.x/windows/wazuh-agent-4.7.2-1.msi
2. Replace `C:\Program Files (x86)\ossec-agent\ossec.conf` with
   `windows-agent\ossec.conf` (set `WAZUH_MANAGER_IP`).
3. Register the agent:
   ```powershell
   & "C:\Program Files (x86)\ossec-agent\agent-auth.exe" -m WAZUH_MANAGER_IP -A "WIN-HOST"
   Restart-Service WazuhSvc
   ```

---

## 6. Reactive path — Wazuh → OpenCTI Sighting (optional)

Forward level≥12 OpenCTI-match alerts back to OpenCTI as Sightings via the
Wazuh `integrator` module. Add to the manager `ossec.conf`:

```xml
<integration>
  <name>custom-command</name>
  <level>12</level>
  <hook_url>http://opencti:8080/graphql</hook_url>
  <command>python3 /var/ossec/integrations/opencti-sighting.py</command>
  <rule_id>110101,110102</rule_id>
</integration>
```
(The `opencti-sighting.py` integration posts a STIX Sighting relationship
back to OpenCTI — out of scope for this PoC bundle but stubbed here for
completeness.)

---

## 7. Verify

```powershell
# OpenCTI healthy
curl http://localhost:8080/health

# Wazuh manager sees the lists
docker exec -i wazuh.manager /var/ossec/bin/wazuh-control status
docker exec -i wazuh.manager ls -l /var/ossec/etc/lists/opencti-*

# Trigger a test: open a connection to a malicious IP in the list and watch
# the dashboard for rule 110101 firing.
```

## File index
| Bundle path | Deploy to |
|-------------|-----------|
| `opencti\.env` | `C:\opencti\.env` |
| `opencti\docker-compose.yml` | `C:\opencti\docker-compose.yml` |
| `wazuh-docker\manager-ossec.conf` | merge into `C:\wazuh-docker\single-node\config\wazuh_cluster\ossec.conf` |
| `wazuh-docker\local_rules.xml` | `C:\wazuh-docker\single-node\config\wazuh_cluster\rules\local_rules.xml` |
| `sync\sync-intel.ps1` | `C:\sentinel-sync\sync-intel.ps1` |
| `windows-agent\ossec.conf` | `C:\Program Files (x86)\ossec-agent\ossec.conf` |
| `windows-agent\install-sysmon.ps1` | run on the Windows host |