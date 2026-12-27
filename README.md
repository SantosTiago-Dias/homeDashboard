# Home dashboard

Links to the services in your homelab with their live status, a graph of your internet connection, and the status of the server.

## Start

1. Copy `.env.example` to `.env` and set `DB_PASSWORD`.
2. Run `docker compose up -d --build`.
3. Open http://localhost:8080 and create the administrator account.

Stop it with `docker compose down`. The data stays in a Docker volume; `docker compose down -v` deletes it.

## What runs

| Container | What it is | Source |
|---|---|---|
| `frontend` | React + TypeScript, served by nginx, which also forwards `/api` to the backend | `frontend/` |
| `backend` | Spring Boot API and background checks | `src/` |
| `database` | PostgreSQL. Tables are created by Flyway | `src/main/resources/db/migration/` |

Only the frontend is reachable from outside Docker.

## Good to know

- **Other devices:** every device in your network can open the dashboard at `http://<IP of this computer>:8080`. Create the administrator account right after the first start, before someone else does. For access from the internet, put it behind HTTPS.
- **Internet:** response time is measured every 30 seconds against Cloudflare, or Google if that fails.
- **Logos:** a tile gets its logo from the service name (Jellyfin, Proxmox, Pi-hole and about 80 more, listed in `frontend/src/serviceIcons.ts`). Other names get a coloured letter.
- **Services:** checked every minute. Any answer below HTTP 500 counts as online. `localhost` means the computer running Docker. Use IP addresses if a local name such as `nas.local` is not found.
- **Server and ports:** a container cannot see Windows itself, so `agent/agent.ps1` runs on Windows and reports every 10 seconds. Set `AGENT_TOKEN` in `.env`, then double-click `agent/start-agent.cmd`. To start it with Windows, put a shortcut to that file in the folder that opens with Win+R, `shell:startup`. Without the agent the server card shows the machine Docker runs on and the ports map is empty.
- **Errors:** the log collects service and internet outages, errors from the Windows event log (needs the agent) and errors in the dashboard's backend. Entries are kept for 30 days. Only the administrator can see it.
- **Ports map:** shows TCP ports and is only visible to the administrator.
- **History:** service checks are kept for 7 days, internet measurements for 30.
- **Restarting the backend signs everyone out.**

## Development

- `./mvnw test` runs the backend tests. Needs a JDK (25 or newer) and Docker.
- `cd frontend && npm install && npm run dev` starts the interface with live reload, using the API on port 8080.
