# Finventory on OCI Ampere

This release serves the Vue shell over HTTPS. **Production sign-in is temporarily unavailable.** The two demos require the local `dev` profile. A public authenticated demonstration still needs Google activation and owner verification.

## Prepare the host and database

Use an Ubuntu ARM64 VM with Git, Docker Engine with BuildKit, curl and host Caddy installed. Run these Bash commands from the reviewed checkout as a Docker-enabled operator. Point a DNS A record at the public IP. Allow TCP 80 and 443 in the OCI network and host firewall, SSH only from the operator network, and outbound DNS, HTTPS and PostgreSQL 5432. Keep 8080 private.

Use a dedicated Neon database and its direct endpoint (omit the `-pooler` suffix). Before upgrading, record the previous image tag, retain the previous environment securely and create a Neon recovery branch. Flyway migrates on startup using the same direct connection as the application. Hibernate validates the resulting schema. Rehearse on a disposable Neon branch before serving real data.

```bash
sudo systemctl enable --now docker
sudo install -d -m 700 /etc/finventory
sudo install -m 600 .env.prod.example /etc/finventory/prod.env
sudoedit /etc/finventory/prod.env
```

Run the template copy only on first install. Replace all placeholders with raw single-line values, without quotes.

| Variable | Value |
| --- | --- |
| `NEON_HOST` | Direct Neon hostname only, without protocol, port, path or query |
| `NEON_DATABASE` | Target database name |
| `SPRING_DATASOURCE_USERNAME` | Dedicated role owning the database schema with migration privileges |
| `SPRING_DATASOURCE_PASSWORD` | Password for that role |

The image selects `prod`, listens on 8080 and constructs the JDBC URL with port 5432, `sslmode=verify-full` and the JVM trust store. Use only the four entries above. Keep development settings and local JDBC URL overrides out of the file. Omit `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`. These optional values supply the OAuth client ID and secret for the existing Google backend. A single value fails startup. The UI hides Google even when configured. The future callback is `https://YOUR_DOMAIN/login/oauth2/code/google`.

## Build and start

```bash
set -eu
test "$(uname -m)" = aarch64
IMAGE=finventory:$(git rev-parse --short=12 HEAD)
docker build --platform linux/arm64 -t "$IMAGE" .
docker image inspect "$IMAGE" --format '{{.Architecture}} {{.Config.User}}'
sudo grep -q '=<.*>$' /etc/finventory/prod.env && { echo 'Replace placeholders first'; exit 1; }
run_app() {
  sudo docker run -d --name finventory --restart unless-stopped \
    --env-file /etc/finventory/prod.env -p 127.0.0.1:8080:8080 "$1"
}
run_app "$IMAGE"
docker logs --tail 60 finventory
curl -fsS --retry 36 --retry-delay 5 --retry-connrefused http://127.0.0.1:8080/api/v1/auth/method
```

Expect `{"method":"unavailable"}`. Confirm Flyway reaches V13 and Java starts. The Docker health check polls this same public API for liveness. Restart policy covers process exits and host reboots. Investigate an unhealthy running process using the logs.

## HTTPS and verification

On a dedicated host, configure Caddy with the DNS name. Caddy terminates TLS and forwards the original scheme. Keep the backend reachable only through loopback. This command replaces the default site on a fresh host.

```bash
read -rp 'Public DNS hostname: ' DOMAIN
printf '%s {\n    reverse_proxy 127.0.0.1:8080\n}\n' "$DOMAIN" | sudo tee /etc/caddy/Caddyfile >/dev/null
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl enable --now caddy
sudo systemctl reload caddy
curl -fsS --retry 8 --retry-delay 5 "https://$DOMAIN/api/v1/auth/method"
curl -fsS "https://$DOMAIN/accounts/42" | grep -F 'id="app"'
curl -fsS -D - -o /dev/null "https://$DOMAIN/api/v1/auth/csrf" | grep -i '^set-cookie:' | sed 's/=[^;]*/=<redacted>/'
test "$(curl -sS -o /dev/null -w '%{http_code}' "https://$DOMAIN/api/v1/users/me")" = 401
docker inspect --format '{{.State.Health.Status}}' finventory
docker logs --tail 100 finventory
sudo journalctl -u caddy -n 30 --no-pager
```

Expect a Secure, HttpOnly, SameSite=Lax cookie and a healthy container after startup. Open and refresh /reports in a browser. Verify the sign-in message and bundled assets. Keep logs private. In Neon's SQL editor verify the migration history with `SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;`.

## Upgrade and rollback

Build the new commit as above before stopping the old container. Keep the previous image locally. Use the same shell with `run_app` defined.

```bash
PREVIOUS=$(docker inspect --format '{{.Image}}' finventory)
echo "$PREVIOUS" | sudo tee /etc/finventory/previous-image >/dev/null
docker stop -t 45 finventory
docker rm finventory
run_app "$IMAGE"
```

Repeat health and HTTPS checks. For a schema-compatible rollback, restore any changed environment values and run the following in the same shell.

```bash
PREVIOUS=$(sudo cat /etc/finventory/previous-image)
docker image inspect "$PREVIOUS" >/dev/null
docker stop -t 45 finventory
docker rm finventory
run_app "$PREVIOUS"
docker logs --tail 60 finventory
```

An image rollback leaves Flyway history intact. If schemas are incompatible, stop writes and validate a recovery branch with the previous image before switching endpoints. Reconcile subsequent writes before reopening access. On first installation, stop the failed container and inspect logs before retrying.
