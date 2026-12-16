# Deployment Guide: DIS on the Public Internet

**Purpose:** step-by-step production deployment for the Diagram Interaction System (DIS)  
**Target cost:** USD 0/month using free tiers (a custom domain is optional)  
**Verified against repository configuration:** 2026-12-16  
**Audience:** a developer or operator with SSH access and basic Linux/Docker knowledge

> Free-tier quotas and eligibility change frequently. Verify the current terms in each provider console before you depend on them.

## 1. Deployment target and network exposure

The repository deploys one Docker Compose stack with four services:

| Service | Container port | Public exposure | Purpose |
|---|---:|---|---|
| `frontend` | 80 | Only through Caddy | Serves the React SPA and proxies `/api`, `/ws`, `/collab` |
| `backend` | 8080 | No | Spring Boot REST, STOMP, authz, flush and version services |
| `collab-sidecar` | 4600 | No | Yjs WebSocket sessions, LiveDocument, per-diagram lock and `serverSeq` |
| `mysql` | 3306 | No | Six domain entities, Flyway schema, temp snapshots and version history |

The public entry point is **Caddy on TCP 80/443**. It terminates TLS and forwards all traffic to the frontend nginx container. Nginx keeps browser traffic same-origin:

```text
Browser
  | HTTPS/WSS :443
  v
Caddy (host)
  | HTTP :5173 (bound to 127.0.0.1)
  v
frontend nginx
  |-- /api, /ws  -> backend:8080
  |-- /collab    -> collab-sidecar:4600
  `-- /*         -> React SPA
                      |
backend <---- internal callbacks ----> collab-sidecar
   |                                      |
   `-------------- MySQL ----------------'
```

Only Caddy should be reachable from the internet. MySQL, the sidecar, the backend and the raw frontend port stay private.

## 2. Choosing the free services

### 2.1 Recommended no-cost stack

| Capability | Recommended free option | Role | Main caveat |
|---|---|---|---|
| Compute | **Oracle Cloud Always Free** VM (Ampere A1 preferred) | Runs the whole Docker Compose stack | Capacity for A1 can be temporarily unavailable; account and idle-resource policies must be checked |
| Operating system | Ubuntu 24.04 LTS | Host OS | Use the ARM64 image for A1 shapes |
| DNS | **Cloudflare DNS Free** + a domain or DuckDNS subdomain | Points the hostname at the VM | A custom domain costs money; DuckDNS is free |
| TLS | **Let's Encrypt through Caddy** | Automatic HTTPS certificates | Ports 80 and 443 must be reachable |
| Runtime | **Docker Engine + Compose plugin** | Builds and runs all services | Free and open source |
| Database | **MySQL 8 in Docker on the same VM** | Durable application data | You own backup and upgrades |
| Off-host backup | **Cloudflare R2 Free** (or Backblaze B2 free allowance) | Encrypted database dumps outside the VM | Verify storage/egress quotas |
| CI | **GitHub Actions Free** | Build and test on push | Minutes depend on repository visibility/plan |
| Uptime monitoring | **UptimeRobot Free** | External HTTP check and alerts | Interval is limited on the free plan |
| Metrics/logs (optional) | **Grafana Cloud Free** | Dashboards and alerting | Requires Grafana Alloy or a scrape path |
| Private SSH (optional) | **Tailscale Free** | Admin access without exposing SSH broadly | Keep provider firewall access as a fallback |

This gives a realistic always-on deployment for **$0/month**, excluding an optional custom domain.

### 2.2 Why this option is recommended

DIS is not a single stateless web app. It needs:

- A long-running Spring Boot JVM.
- A long-running Node sidecar holding `Y.Doc` state in RAM.
- A persistent MySQL database.
- WebSocket connections to two different internal services.
- A shared filesystem/network where the sidecar can call Spring and Spring can call MySQL.

A single small VM preserves those requirements and the existing same-origin nginx proxy. Oracle Always Free is currently the strongest long-running free compute option for this shape. The Ampere A1 allowance is much more comfortable than a 512 MB serverless free tier.

### 2.3 Alternatives and trade-offs

| Option | Free position | Verdict for DIS |
|---|---|---|
| **Oracle Cloud Always Free VM** | Long-running ARM/AMD compute allowance | **Recommended**; one VM runs the complete stack |
| **Google Cloud e2-micro always-free** | One small VM in eligible regions | Fallback; 1 GB RAM is tight for MySQL + JVM + Node. Add 2–4 GB swap and expect slower performance |
| **Render free web service** | Free service with sleep/idle behavior and low RAM | Fine for a frontend or demo, not the full stack; no free managed MySQL |
| **Koyeb free** | Limited free web service | Useful for a demo service, not a multi-service Compose stack |
| **Railway** | Trial credit rather than a permanent free tier | Not suitable as an always-free target |
| **Fly.io** | Pay-as-you-go with allowances that change | Not a dependable zero-cost choice without checking current terms |
| **Vercel / Netlify / Cloudflare Pages** | Excellent free static hosting | The SPA expects same-origin `/api`, `/ws`, `/collab`; hosting it alone breaks those paths unless you add a separate proxy |
| **Neon / Supabase** | PostgreSQL-oriented free databases | DIS is MySQL-specific (Flyway SQL and generated columns), so they are not drop-in replacements |
| **AWS / Azure free offers** | Often 12-month or credit-based | Not recommended when a genuinely Always Free option exists |

If you already have a different VM, skip section 4 and keep the same firewall, Docker, DNS and Caddy steps.

## 3. Prerequisites

Before starting, prepare:

- An Oracle Cloud account (a payment card is normally required for identity verification, even for Always Free resources).
- A VM SSH key pair.
- A domain/subdomain or a free DuckDNS name.
- Access to the project Git repository.
- Local tools: `git`, `ssh`, and `openssl` (Git Bash/WSL works on Windows).
- Optional: `rclone` for off-host backups.

Generate an SSH key locally if needed:

```bash
ssh-keygen -t ed25519 -C "dis-deploy" -f ~/.ssh/dis_deploy
```

Upload the **public** key (`dis_deploy.pub`) when creating the VM. Never upload the private key.

## 4. Provision the VM on Oracle Cloud

1. Sign in to the Oracle Cloud console and select an Always Free eligible home region.
2. Open **Compute → Instances → Create instance**.
3. Name it `dis-prod`.
4. Choose an Ubuntu 24.04 image.
5. Choose a shape:
   - Preferred: `VM.Standard.A1.Flex` with **2 OCPU / 12 GB RAM** (or up to the Always Free allowance).
   - Fallback: `VM.Standard.E2.1.Micro` (1 GB RAM). Add swap in section 7.
6. Attach the public SSH key created above.
7. Keep a boot volume within the Always Free allowance (50 GB is sufficient to start).
8. Create the instance and wait until it is running.
9. Reserve its public IPv4 address so a stop/start does not change DNS.
10. Connect:

```bash
ssh -i ~/.ssh/dis_deploy ubuntu@YOUR_PUBLIC_IP
```

The default Oracle Ubuntu user is usually `ubuntu`. Use `opc` only if the selected image uses that default.

## 5. Firewall and security list

### 5.1 Oracle VCN ingress rules

In **Networking → VCN → Security Lists** (or the instance's NSG), allow:

| Source | Protocol | Destination port | Purpose |
|---|---:|---:|---|
| Your public IP | TCP | 22 | SSH |
| `0.0.0.0/0` | TCP | 80 | ACME HTTP challenge and HTTP redirect |
| `0.0.0.0/0` | TCP | 443 | HTTPS and secure WebSocket |

Do **not** open 3306, 4600, 8080 or 5173 to the internet. Keep the default egress rule (or allow all egress if the image requires it).

### 5.2 Host firewall

On Ubuntu:

```bash
sudo apt-get update
sudo apt-get install -y ufw
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
sudo ufw status verbose
```

If a port still appears blocked, check both layers: the Oracle security list/NSG **and** the host firewall (`sudo iptables -L -n`, `sudo nft list ruleset`). Oracle images may also ship persistent iptables rules.

## 6. DNS

### Option A: DuckDNS (free)

Create a subdomain at DuckDNS and point it to the VM public IPv4.

### Option B: Cloudflare with your own domain

1. Add the domain to Cloudflare and change the registrar nameservers.
2. Create an **A record**: `dis` → `YOUR_PUBLIC_IP`.
3. Set TTL to `Auto` or 300 seconds.
4. Keep the record **DNS only** (grey cloud) for the first deployment. Caddy will obtain a certificate directly. You can enable the Cloudflare proxy later with SSL mode **Full (strict)**.

Verify from your laptop:

```powershell
Resolve-DnsName dis.example.com
```

or on Linux:

```bash
dig +short dis.example.com
```

Wait until the address matches the VM before installing Caddy.
## 7. Prepare the host

SSH into the VM and update it:

```bash
sudo apt-get update
sudo apt-get upgrade -y
sudo apt-get install -y git curl ca-certificates
```

### 7.1 Add swap on small instances

Use swap if the VM has 1–4 GB RAM (mandatory for `VM.Standard.E2.1.Micro`):

```bash
sudo fallocate -l 4G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
free -h
```

Swap prevents OOM kills but is much slower than RAM. Use the A1 shape for a comfortable deployment.

### 7.2 Install Docker Engine and Compose

```bash
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc

echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo $VERSION_CODENAME) stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null

sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker "$USER"
newgrp docker
docker compose version
```

### 7.3 Limit Docker log growth

Small free VMs can fill their disk with container logs. Configure rotation before starting the stack:

```bash
sudo tee /etc/docker/daemon.json > /dev/null <<'EOF'
{
  "log-driver": "json-file",
  "log-opts": {
    "max-size": "10m",
    "max-file": "3"
  }
}
EOF
sudo systemctl restart docker
```

## 8. Clone the project and configure secrets

```bash
sudo mkdir -p /opt/dis
sudo chown "$USER":"$USER" /opt/dis
git clone REPOSITORY_URL /opt/dis/app
cd /opt/dis/app
cp .env.example .env
chmod 600 .env
```

Generate independent secrets:

```bash
openssl rand -base64 48   # JWT_SECRET
openssl rand -base64 32   # INTERNAL_SECRET
openssl rand -base64 24   # MYSQL_PASSWORD
openssl rand -base64 24   # MYSQL_ROOT_PASSWORD
```

Edit `/opt/dis/app/.env`:

```dotenv
MYSQL_DATABASE=dics
MYSQL_USER=dics
MYSQL_PASSWORD=REPLACE_WITH_GENERATED_VALUE
MYSQL_ROOT_PASSWORD=REPLACE_WITH_ANOTHER_GENERATED_VALUE

JWT_SECRET=REPLACE_WITH_GENERATED_VALUE
INTERNAL_SECRET=REPLACE_WITH_GENERATED_VALUE

BACKEND_PORT=127.0.0.1:8080
FRONTEND_PORT=127.0.0.1:5173
FLUSH_DEBOUNCE_MS=500
```

Notes:

- `JWT_SECRET` must be the same for Spring and the sidecar; Compose passes the same value to both.
- `INTERNAL_SECRET` authenticates Spring ↔ sidecar callbacks and must also match.
- Binding the published ports to `127.0.0.1` keeps them off the public interface while Caddy can still reach them.
- Changing `JWT_SECRET` invalidates all existing login tokens.
- Never commit `.env`; store a copy of the secrets in a password manager.

## 9. Build, start and verify the stack

Validate the Compose model first:

```bash
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Watch startup and Flyway migrations:

```bash
docker compose logs -f --tail=200 backend
```

Wait until `mysql` is healthy and `backend`, `collab-sidecar` and `frontend` are running. Then:

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
curl -fsS http://127.0.0.1:8080/api/health
curl -fsS http://127.0.0.1:5173/api/health
curl -I http://127.0.0.1:5173/
```

Expected: health JSON/`{"status":"OK"}` and HTTP 200 from the SPA.

Useful operational commands:

```bash
docker compose ps
docker compose logs -f --tail=200
docker stats
docker compose restart backend
docker compose down          # keeps the mysql_data volume
docker compose up -d
```

Do **not** run `docker compose down -v` on production: it deletes the MySQL volume.

## 10. Publish the site with HTTPS using Caddy

Install Caddy:

```bash
sudo apt-get install -y caddy
```

Create `/etc/caddy/Caddyfile`:

```bash
sudo tee /etc/caddy/Caddyfile > /dev/null <<'EOF'
dis.example.com {
    encode zstd gzip
    reverse_proxy 127.0.0.1:5173
}
EOF
```

Replace `dis.example.com` with your DuckDNS or custom hostname. Validate and reload:

```bash
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
sudo systemctl status caddy --no-pager
```

Caddy obtains and renews a Let's Encrypt certificate automatically and supports WebSocket upgrades without extra directives.

Verify from your laptop:

```bash
curl -I https://dis.example.com
curl -fsS https://dis.example.com/api/health
```

If the certificate request fails, confirm that DNS resolves to the VM and that inbound TCP 80 and 443 work from the internet.

## 11. Application smoke test

Run this once after every first deployment or major update:

1. Register two accounts in two separate browser profiles (or one normal and one private window).
2. With user A, create a Diagram and open the editor.
3. Grant user B access or redeem a share link.
4. Have both users join the same collaboration session.
5. Move the same object on different fields (for example `x` from A and text from B); confirm both changes converge.
6. Disconnect B's network briefly, make edits, reconnect, and confirm queued changes synchronize without a page reload.
7. Confirm cursor/ghost movement is smooth and does not rerender the whole canvas.
8. Create a manual version, edit the Diagram, restore the version, and confirm a new RESTORE version appears while old versions remain.
9. Leave the session from one user and confirm the other user remains connected.
10. Open browser DevTools → Network → WS and confirm connections to `/ws` and `/collab` are `101 Switching Protocols`.
## 12. Hardening checklist

### 12.1 SSH

Disable password login after confirming key login works:

```bash
sudo tee /etc/ssh/sshd_config.d/99-dis-hardening.conf > /dev/null <<'EOF'
PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin no
EOF
sudo sshd -t
sudo systemctl restart ssh
```

Keep your current SSH session open until a second key-based login succeeds.

Optional brute-force protection:

```bash
sudo apt-get install -y fail2ban
sudo systemctl enable --now fail2ban
sudo fail2ban-client status sshd
```

### 12.2 Automatic security updates

```bash
sudo apt-get install -y unattended-upgrades
sudo dpkg-reconfigure -plow unattended-upgrades
```

### 12.3 Application security

- `.env` must be mode `600` and owned by the deployment user.
- Only TCP 22, 80 and 443 are public.
- Use different secrets for JWT, internal callbacks, MySQL user and MySQL root.
- Keep `JWT_SECRET` stable and rotate it deliberately; rotation signs everyone out.
- The default JWT lifetime is 24 hours (`JWT_EXPIRATION_MS`). Shorten it when a refresh-token flow is implemented.
- Do not enable the Cloudflare proxy with SSL mode "Flexible"; use DNS-only or Full (strict).
- Add HTTP security headers to Caddy if desired:

```caddyfile
dis.example.com {
    encode zstd gzip
    header {
        Strict-Transport-Security "max-age=31536000;"
        X-Content-Type-Options "nosniff"
        Referrer-Policy "strict-origin-when-cross-origin"
        -Server
    }
    reverse_proxy 127.0.0.1:5173
}
```

Rate limiting is not built into the application. If abuse becomes a concern, place Cloudflare or another WAF/rate limiter in front of the site.

## 13. Backups and restore

A Docker volume is not a backup. Use logical MySQL dumps, keep copies off the VM, and test restores.

### 13.1 Create a backup script

Create `/opt/dis/backup-dis.sh`:

```bash
#!/usr/bin/env bash
set -euo pipefail

APP_DIR=/opt/dis/app
BACKUP_DIR=/opt/dis/backups
cd "$APP_DIR"

set -a
source .env
set +a

mkdir -p "$BACKUP_DIR"
STAMP=$(date +%F-%H%M)
OUT="$BACKUP_DIR/dis-$STAMP.sql.gz"

docker compose exec -T -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql \
  mysqldump -uroot --single-transaction --routines --triggers "$MYSQL_DATABASE" \
  | gzip > "$OUT"

find "$BACKUP_DIR" -name 'dis-*.sql.gz' -mtime +14 -delete
echo "Backup written: $OUT"
```

```bash
chmod 700 /opt/dis/backup-dis.sh
/opt/dis/backup-dis.sh
```

Schedule it daily:

```bash
( sudo crontab -u "$USER" -l 2>/dev/null; echo '0 2 * * * /opt/dis/backup-dis.sh >> /var/log/dis-backup.log 2>&1' ) | sudo crontab -u "$USER" -
```

### 13.2 Copy backups off-host

Install `rclone`, configure a remote in Cloudflare R2 or Backblaze B2, then run:

```bash
rclone copy /opt/dis/backups r2:dis-backups --include 'dis-*.sql.gz'
rclone delete r2:dis-backups --min-age 30d --include 'dis-*.sql.gz'
```

Add the `rclone` commands to the backup script or a second cron entry. Store a copy of `.env` in a password manager, never in the same cloud bucket as plaintext dumps.

### 13.4 Restore procedure

Restore into a maintenance window:

```bash
cd /opt/dis/app
set -a
source .env
set +a

docker compose stop backend collab-sidecar frontend
gunzip -c /opt/dis/backups/dis-YYYY-MM-DD-HHMM.sql.gz \
  | docker compose exec -T -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql \
      mysql -uroot "$MYSQL_DATABASE"
docker compose start backend collab-sidecar frontend
docker compose ps
```

Test a restore on a disposable database or VM before relying on the backup. Check that Flyway sees the expected schema version after restore.

## 14. Updates and rollback

### 14.1 Deploy a new revision

```bash
cd /opt/dis/app
/opt/dis/backup-dis.sh
git pull --ff-only
docker compose build --pull
docker compose up -d
docker compose ps
docker compose logs --tail=200 backend
curl -fsS http://127.0.0.1:5173/api/health
```

Flyway migrations run automatically when the backend starts. Read the backend log for migration success before declaring the deployment healthy.

### 14.2 Roll back

Application rollback:

```bash
cd /opt/dis/app
git fetch --all
git switch --detach PREVIOUS_COMMIT
docker compose up -d --build
```

Database migrations are not automatically reversible. If a new migration changed the schema, restore the pre-deploy backup. This is why the backup step comes before `git pull`.

Expect a short interruption: this is a single-instance deployment.

## 15. Monitoring and operations

Minimum monitoring:

- **UptimeRobot Free:** HTTPS monitor for `https://dis.example.com/api/health`, 5-minute interval, email/Discord/Slack alert.
- **Grafana Cloud Free (optional):** install Grafana Alloy on the VM, scrape `http://127.0.0.1:8080/actuator/prometheus` and the sidecar logs/metrics if exposed, then create alerts for service down, flush lag, sequence gaps and reconnect failures.
- **Provider console:** watch VM CPU, memory, disk and network.
- **Logs:** `docker compose logs`, `journalctl -u caddy`, `journalctl -u docker`.

Useful host checks:

```bash
df -h
free -h
docker stats --no-stream
docker compose ps
docker compose exec mysql mysqladmin ping -h localhost -uroot -p
```

Alert thresholds that work well on a small VM: disk > 80%, memory > 85%, container restarted, site down for two checks, backup older than 36 hours.

## 16. Capacity and free-tier limits

### 16.1 Memory expectations

A realistic small deployment needs roughly:

| Component | Approximate RAM |
|---|---:|
| MySQL 8 | 300–600 MB |
| Spring Boot JVM | 300–700 MB |
| Node sidecar | 80–250 MB |
| nginx frontend | 20–50 MB |
| Caddy, Docker and OS | 200–400 MB |
| **Total** | **~0.9–2.0 GB** |

Consequences:

- 1 GB + heavy swap is a demo, not a comfortable production host.
- The A1 12 GB shape is recommended and still free under the Always Free allowance.
- If the JVM is close to the limit, tune `JAVA_TOOL_OPTIONS` or `-XX:MaxRAMPercentage`; do not remove MySQL swap protection without measuring.

### 16.2 Disk

Docker images/build cache, MySQL data and backups grow over time. Keep at least 30% free disk. Safe cleanup:

```bash
docker system df
docker image prune -f
docker builder prune -f
```

Never use `docker volume prune` on this host: it can remove MySQL data.

### 16.3 Other limits

- Oracle free egress is generous for a normal DIS workload; very large diagram imports/exports still count.
- Always Free compute may be subject to provider idle-resource or account policies. Keep off-host backups and verify the current Oracle terms.
- One VM means one failure domain. Uptime and backups are best-effort; this is not a high-availability architecture.
- The application is intentionally single-instance until the scale-out gate is met (broker relay, shared sequence, LiveDocument ownership, shared membership).
## 17. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| Site cannot connect | Oracle security list or UFW blocks 80/443 | Open both layers; test with `curl` from outside |
| Certificate issuance fails | DNS wrong, port 80 blocked, or Cloudflare proxy misconfigured | Use DNS-only first; confirm `dig`; check `journalctl -u caddy` |
| HTTP 502 from Caddy | Frontend container down | `docker compose ps`, `docker compose logs frontend` |
| `/api` returns 502 | Backend down | `docker compose logs backend`; check MySQL health |
| Backend restarts repeatedly | Missing placeholder secret, DB not ready, OOM, Flyway failure | Inspect `.env`, `docker compose logs mysql backend`, `free -h` |
| MySQL unhealthy on first boot | Initialization still running | Wait ~30–60 s; check `docker compose logs mysql` |
| `Communications link failure` | MySQL not accepting connections yet | Wait for `(healthy)`, then restart backend |
| WebSocket `/ws` disconnects | Proxy not forwarding Upgrade | Caddy does this automatically; verify no other proxy strips headers |
| Collaboration `/collab` fails | Sidecar down, JWT/internal secrets mismatch, or WebSocket blocked | Check sidecar logs; ensure `JWT_SECRET`/`INTERNAL_SECRET` match |
| Users are logged out after deploy | `JWT_SECRET` changed or `.env` replaced | Expected; users sign in again |
| Disk full | Docker images, logs or backups | `df -h`, `docker system df`; prune images/build cache only |
| OOM killed | VM too small | Add swap, reduce JVM memory, or use the A1 shape |
| Changes visible in one browser but not another | Sidecar or WebSocket issue | Confirm both clients are on `/collab`; inspect sidecar logs and browser console |
| Login works but editing is rejected | Permission or membership cache issue | Check role in DB/UI, backend logs, and revoke/grant path |
| Share link fails | Wrong public origin or stale frontend build | Check `window.location.origin`, rebuild frontend, verify reverse proxy |
| Flyway validation error | Schema changed outside migrations or wrong DB restored | Restore the correct backup; never hand-edit `flyway_schema_history` casually |
| Time-related errors | VM clock drift | Ensure `systemd-timesyncd`/NTP is active |

Collect diagnostics before restarting:

```bash
docker compose ps
docker compose logs --tail=300 > /tmp/dis-compose.log
journalctl -u caddy --no-pager -n 200 > /tmp/dis-caddy.log
df -h > /tmp/dis-host.log
free -h >> /tmp/dis-host.log
```

## 18. Production checklist

- [ ] Oracle VM created and public IP reserved
- [ ] Security list opens only 22 (restricted), 80 and 443
- [ ] UFW enabled with the same policy
- [ ] DNS A record resolves to the VM
- [ ] Docker and Compose installed; log rotation configured
- [ ] Swap added on a small shape
- [ ] Repository cloned to `/opt/dis/app`
- [ ] `.env` has unique secrets and mode `600`
- [ ] `docker compose config --quiet` passes
- [ ] `docker compose up -d --build` succeeds
- [ ] MySQL healthy; backend health endpoint responds
- [ ] Caddy serves HTTPS with a valid certificate
- [ ] `/api/health` works through the public domain
- [ ] Two-user collaboration and reconnect tested
- [ ] Share, version, restore and leave tested
- [ ] Daily MySQL backup + off-host copy scheduled
- [ ] Restore tested
- [ ] Uptime monitor and alerts configured
- [ ] Update and rollback procedure documented for the team
- [ ] Secrets stored in a password manager

## 19. Cost summary

| Item | Recommended free option | Monthly cost |
|---|---|---:|
| Compute/VM | Oracle Cloud Always Free | $0 |
| OS | Ubuntu 24.04 LTS | $0 |
| Database | MySQL 8 container on the VM | $0 |
| TLS | Let's Encrypt via Caddy | $0 |
| DNS | Cloudflare Free + DuckDNS or owned domain | $0 |
| Backups | Cloudflare R2 free allowance | $0 |
| CI | GitHub Actions free allowance | $0 |
| Uptime monitoring | UptimeRobot Free | $0 |
| Metrics (optional) | Grafana Cloud Free | $0 |
| Custom domain (optional) | Registrar | Usually ~$10–15/year |
| **Total** |  | **$0/month without a custom domain** |

The trade-off is clear: the free stack is capable but single-instance. It has no managed database HA, no autoscaling and no provider-managed backups. The backup, monitoring and restore procedures in this guide are therefore mandatory, not optional.

## 20. References

- [Quick deployment reference](../DEPLOY.md)
- [Docker Compose stack](../docker-compose.yml)
- [Environment template](../.env.example)
- [Architecture and Detailed Design](04-architecture-design.md)
- [Deployment architecture view](04-architecture-design.md#43-deployment-view)
- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Diagrams and regeneration tools](../diagrams/README.md)