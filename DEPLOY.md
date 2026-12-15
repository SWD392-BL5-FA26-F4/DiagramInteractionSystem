# DICS — Production Deployment

Stack: **MySQL 8** + **Spring Boot 3 / Java 21** backend + **React/TypeScript/Vite**
frontend served by nginx. Deployment is a single Docker Compose file
(`docker-compose.yml`) with three services: `mysql`, `backend`, `frontend`.

The frontend container also acts as the entry point: nginx serves the built SPA
and proxies `/api/` and `/ws` (WebSocket, with `Upgrade` headers) to
`backend:8080`. This keeps browser traffic same-origin, so no CORS configuration
is needed in production.

## Prerequisites

- Docker Engine 24+ with the Compose plugin (`docker compose version`)
- Git

No local Java/Node/Maven installation is required — everything builds in containers.

## 1. Configure secrets

```bash
cp .env.example .env
```

Edit `.env` and replace every placeholder:

| Variable | Meaning |
|---|---|
| `MYSQL_PASSWORD` | Password for the application DB user (`MYSQL_USER`). |
| `MYSQL_ROOT_PASSWORD` | MySQL root password (used only for the healthcheck/admin). |
| `JWT_SECRET` | JWT signing secret. Generate with `openssl rand -base64 48`. Must decode to ≥ 32 bytes — never reuse a placeholder or a password you use elsewhere. |
| `MYSQL_DATABASE` / `MYSQL_USER` | Defaults `dics` / `dics`; change only if you also adjust grants. |
| `BACKEND_PORT` / `FRONTEND_PORT` | Host ports (defaults `8080` / `5173`). |

`.env` is gitignored. Compose **fails fast** if `MYSQL_PASSWORD`,
`MYSQL_ROOT_PASSWORD`, or `JWT_SECRET` is unset.

## 2. Build and start

```bash
docker compose up -d --build
docker compose ps
```

- `mysql` starts first; `backend` waits for its healthcheck
  (`mysqladmin ping`) before booting. MySQL data persists in the
  `mysql_data` named volume.
- The backend container runs as a non-root user. Its Dockerfile healthcheck
  polls `GET /actuator/health` — ensure `spring-boot-starter-actuator` is a
  backend dependency, otherwise the container will report `unhealthy`
  (the app itself still runs; remove the `HEALTHCHECK` or add actuator).
- Images: `backend/Dockerfile` (Maven build → Temurin 21 JRE Alpine runtime),
  `frontend/Dockerfile` (Node 20 build → nginx Alpine).

## 3. Verify

```bash
docker compose logs -f backend      # watch startup / Flyway migrations
curl -fsS http://localhost:8080/actuator/health     # backend (direct)
curl -fsS http://localhost:5173/                    # frontend SPA via nginx
curl -fsS http://localhost:5173/api/actuator/health # backend through the proxy
```

WebSocket endpoint: `ws://localhost:5173/ws/...` (proxied with Upgrade headers;
the path after `/ws` depends on the app's endpoint registration).

## 4. Day-2 operations

```bash
docker compose down            # stop (data volume kept)
docker compose down -v         # stop AND delete all database data — destructive
docker compose up -d --build   # rebuild after code changes (uses layer cache)
docker compose logs -f --tail=200 backend
docker compose exec mysql mysql -u dics -p dics   # ad-hoc DB shell
```

### Backup

The database lives in the `mysql_data` volume — back it up, don't just copy files:

```bash
docker compose exec mysql mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" dics > backup-$(date +%F).sql
# restore:
docker compose exec -T mysql mysql -u root -p"$MYSQL_ROOT_PASSWORD" dics < backup-YYYY-MM-DD.sql
```

Schedule this with cron/systemd on the server and keep copies off-host.

## 5. Putting it behind a real domain (TLS)

This stack terminates plain HTTP on `FRONTEND_PORT`. For real production:

1. Put a reverse proxy in front — Caddy, Traefik, or nginx + certbot —
   terminating HTTPS (e.g. Let's Encrypt) and forwarding to
   `localhost:${FRONTEND_PORT}`. Terminate WebSocket there too
   (`Upgrade`/`Connection` headers) so `wss://` works from browsers.
2. Alternatively switch the `frontend` service to publish 443 directly with
   mounted certificates — keep `nginx.conf`'s `/ws` proxy block unchanged.
3. Restrict host exposure: bind `BACKEND_PORT` to `127.0.0.1` (or don't publish
   it at all) so the API is reachable only through nginx; MySQL is already
   unpublished by default.
4. Set cookies/JWT secure flags consistently with HTTPS once TLS is on.

## Troubleshooting

- **`JWT_SECRET` / password errors at `up`**: `.env` missing or placeholder left in.
- **Backend restarting, "Communications link failure"**: MySQL still initializing
  — check `docker compose ps` shows `(healthy)` for mysql; first boot can take ~30s.
- **Frontend 502 on `/api`**: backend container down — `docker compose logs backend`.
- **WebSocket disconnects**: check the proxy in front preserves
  `Upgrade`/`Connection: upgrade`; `frontend/nginx.conf` already sets long
  read/send timeouts (86400s) for silent realtime sockets.
- **Port already in use**: change `FRONTEND_PORT`/`BACKEND_PORT` in `.env`.
