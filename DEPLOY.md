# DICS Production Deployment (Quick Reference)

For the complete, step-by-step internet deployment with free services, backups, TLS, monitoring and troubleshooting, see [docs/05-deployment-guide.md](docs/05-deployment-guide.md).

The Docker Compose stack has four services:

| Service | Role | Public |
|---|---|---|
| `frontend` | React SPA served by nginx; proxies `/api`, `/ws`, `/collab` | Through Caddy only |
| `backend` | Spring Boot REST/STOMP, authz, flush, version services | No |
| `collab-sidecar` | Node/Yjs sessions, LiveDocument, lock and `serverSeq` | No |
| `mysql` | MySQL 8 with Flyway-managed schema | No |

## Prerequisites

- Docker Engine 24+ with the Compose plugin
- Git
- A domain/subdomain if deploying publicly

No local Java, Node or Maven install is needed; the Dockerfiles build everything.

## 1. Configure secrets

```bash
cp .env.example .env
chmod 600 .env
```

Fill every placeholder:

| Variable | Meaning |
|---|---|
| `MYSQL_PASSWORD` | Password for the application DB user |
| `MYSQL_ROOT_PASSWORD` | MySQL root password |
| `JWT_SECRET` | Shared JWT signing secret; generate with `openssl rand -base64 48` |
| `INTERNAL_SECRET` | Shared Spring ↔ sidecar callback secret; `openssl rand -base64 32` |
| `MYSQL_DATABASE` / `MYSQL_USER` | Defaults `dics` / `dics` |
| `BACKEND_PORT` / `FRONTEND_PORT` | Published host ports; bind to `127.0.0.1` in production |
| `FLUSH_DEBOUNCE_MS` | Sidecar persist debounce, 250–1000 ms |

`.env` is gitignored. Compose fails fast when a required secret is missing.

## 2. Build and start

```bash
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose logs -f --tail=200 backend
```

MySQL starts first and must become healthy before the backend boots. Flyway migrations run during backend startup.

## 3. Verify

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
curl -fsS http://127.0.0.1:8080/api/health
curl -fsS http://127.0.0.1:5173/api/health
curl -I http://127.0.0.1:5173/
```

With production values `FRONTEND_PORT=127.0.0.1:5173` and `BACKEND_PORT=127.0.0.1:8080`, neither port is reachable from the internet.

## 4. Public HTTPS

Install Caddy on the host and use:

```caddyfile
dis.example.com {
    encode zstd gzip
    reverse_proxy 127.0.0.1:5173
}
```

Caddy obtains/renews Let's Encrypt certificates and handles WebSocket upgrades. Open only TCP 22, 80 and 443 in the provider firewall and host firewall.

## 5. Day-2 operations

```bash
docker compose ps
docker compose logs -f --tail=200
docker compose restart backend
docker compose down       # keeps mysql_data
docker compose up -d      # start again
```

Never run `docker compose down -v` on production; it deletes MySQL data.

Back up with a logical dump, not by copying the volume:

```bash
set -a; source .env; set +a
docker compose exec -T -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql \
  mysqldump -uroot --single-transaction --routines --triggers "$MYSQL_DATABASE" \
  | gzip > backup-$(date +%F-%H%M).sql.gz
```

Keep encrypted/off-host copies and test restore. The full guide includes a backup script, restore procedure and rollback plan.

## Troubleshooting

- **Compose rejects secrets:** `.env` is missing or still contains placeholders.
- **Backend restarts:** MySQL may still be initializing, or the VM may be out of memory. Check `docker compose logs mysql backend` and `free -h`.
- **Frontend 502:** backend or sidecar is down; inspect `docker compose ps`.
- **WebSocket disconnects:** confirm Caddy/proxy preserves Upgrade headers; nginx already has long timeouts.
- **Collaboration fails but login works:** verify `JWT_SECRET` and `INTERNAL_SECRET` match in Spring and the sidecar.
- **Port already in use:** change `FRONTEND_PORT` or `BACKEND_PORT`.