# Home dashboard

Links to the services in your homelab with their live status, a graph of your internet connection, and the status of the server.

## Start

1. Copy `.env.example` to `.env` and set `DB_PASSWORD`.
2. Run `docker compose up -d --build`.
3. Open http://localhost:82 and create the administrator account.

Stop it with `docker compose down`. The data stays in a Docker volume; `docker compose down -v` deletes it.

## What runs

| Container | What it is | Source |
|---|---|---|
| `frontend` | React + TypeScript, served by nginx, which also forwards `/api` to the backend | `frontend/` |
| `backend` | Spring Boot API and background checks | `src/` |
| `agent` | Reports all open ports, then stops | `agent/` |
| `port-logs` | Reads the logs of a port when you open them | `agent/` |
| `ofelia` | Starts the agent every day at 03:00 | `agent/ofelia.ini` |
| `database` | PostgreSQL. Tables are created by Flyway | `src/main/resources/db/migration/` |

Only the frontend is reachable from outside Docker.

## Good to know

- **Other devices:** every device in your network can open the dashboard at `http://<IP of this computer>:82`. Create the administrator account right after the first start, before someone else does. For access from the internet, put it behind HTTPS.
- **Internet:** response time is measured every 30 seconds against Cloudflare, or Google if that fails.
- **Logos:** a tile gets its logo from the service name (Jellyfin, Proxmox, Pi-hole and about 80 more, listed in `frontend/src/serviceIcons.ts`). Other names get a coloured letter.
- **Services:** checked every minute. Any answer below HTTP 500 counts as online. `localhost` means the computer running Docker. Use IP addresses if a local name such as `nas.local` is not found.
- **Agent:** needs `AGENT_TOKEN` in `.env`. It finds the dashboard by itself; to use a fixed address, set `DASHBOARD_ADDRESS` to an IP and port such as `192.168.1.10:82`. Do not use `127.0.0.1`: inside a container that is the container itself. It runs when you start the dashboard and every day at 03:00, or whenever you run `docker compose up agent`. A run is skipped if the computer is off or asleep at that time. The time is in `agent/ofelia.ini`, the time zone in `compose.yaml`. The `agent`, `port-logs` and `ofelia` containers can use the Docker socket, and the first two can also see all programs of the computer. Together that is as powerful as an administrator account on it.
- **Server card:** shows the machine Docker runs on. With Docker Desktop, that is its Linux machine and not Windows.
- **Errors:** the log collects service and internet outages and errors in the dashboard's backend. Entries are kept for 30 days. Only the administrator can see it.
- **Network:** a map from the main router to every service, with live status. Add your router as a service, with "router" in its name or an address ending in `.1`, to show its own status too. The lines show whether the dashboard reaches a service, not how the cables run.
- **Ports:** lists every open TCP port of the computer running Docker, such as SSH, and the ports of your services on other devices. Select a port to see the last 300 log lines of whatever uses it: from Docker for containers, from the system journal for everything else. Programs that only write their own log files show few or no lines. UDP ports are not listed. Only the administrator can see it.
- **History:** service checks are kept for 7 days, internet measurements for 30.
- **Restarting the backend signs everyone out.**

## Development

- `./mvnw test` runs the backend tests. Needs a JDK (25 or newer) and Docker.
- `cd frontend && npm install && npm run dev` starts the interface with live reload, using the API on port 8080.
