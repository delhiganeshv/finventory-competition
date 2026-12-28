# Finventory competition deployment

The public Try Finventory button opens a read-only browser-only sample workspace at /sign-in#try. It uses fictional data and makes no database requests. To disable it, set the Docker build argument VITE_PUBLIC_DEMO to false and rebuild. Render can pass this as an environment variable during Docker builds. The private judge sign-in remains available.

## Render Web Service · Free · Singapore

The owner encountered OCI Ampere host capacity restrictions. Use **one** Render service with the existing Neon PostgreSQL 17 database. OCI remains an alternative. Stop the previous application before switching hosts to avoid overlapping schedulers. Keep the last working commit and a Neon recovery point before deploying. Flyway validates migration checksums and applies pending migrations through V14 before Hibernate validation. Never baseline, clean or reset the existing database to resolve a startup error.

### Prepare private judge access

One competition account owns a synthetic workspace. All recipients share that workspace. Use synthetic examples only. Supply the judge with the HTTPS URL and password using a private competition channel. Replacing the hash and redeploying invalidates sessions and retains the same judge's data. Remove the variable and restart after judging to disable the form. The two local demos and API documentation require the loopback dev profile. Leave both Google variables unset.

Generate a unique password in a password manager (32 random alphanumeric characters). On a trusted workstation, run this interactive command and enter it twice. Copy only the bcrypt value following `judge:` into Render. Keep the raw password private. Paste the hash directly in the dashboard to preserve the literal dollar signs. The example command produces a cost-10 hash. Costs 10 through 12 are accepted.

```bash
docker run --rm -it httpd:2.4-alpine htpasswd -nB -C 10 judge
```

### Connect the existing Neon project

Open the Singapore project in Neon and choose **Connect**. Select your intended branch, read-write compute, database and migration role. Turn **Connection pooling** off. Use the direct connection details for both Flyway and the app. Check the endpoint ends in `.ap-southeast-1.aws.neon.tech`. Copy the exact hostname from the Singapore project. If the hostname looks different, verify the project region in Neon settings before continuing.

For a URL shaped like `postgresql://ROLE:PASSWORD@ep-example-123.ap-southeast-1.aws.neon.tech/DBNAME?sslmode=require`, enter `ep-example-123.ap-southeast-1.aws.neon.tech` as the host and `DBNAME` as the database. Use the raw role and password from the Neon panel. URI-encoded characters in the URL can differ from the password. The app adds the port and TLS settings. Enter the four database values and the separate judge hash below in Render's environment form. Keep the full connection string and credentials out of Git, screenshots and chat.

### Configure and deploy

If the service already exists in Singapore, use **Environment → Edit** to enter the five values, save and deploy the reviewed commit. Confirm the branch, health path and instance settings below. Render fixes a service's region at creation. For an existing service in another region create a Singapore replacement and avoid running both schedulers against the same database.

1. In Render Dashboard choose **New → Blueprint**, connect the competition GitHub repository, select `feature/m07-t01-production-release` while PR #57 is open or `main` after the approved merge, and use the root [render.yaml](render.yaml). Review the single web service and enter the five private values below. The Blueprint has no database resource. If using **New → Web Service** instead, select the same repository and branch with the following settings.
2. Set **Name** to `finventory` (or a unique available name), **Region** to Singapore, **Instance Type** to Free, **Runtime** to Docker, **Root Directory** blank, **Dockerfile Path** to `./Dockerfile`, **Docker Build Context** to `.`, **Health Check Path** to `/api/v1/auth/method` and **Auto-Deploy** to Off. Leave Docker Command and pre-deploy command blank. Attach no disk. Render handles TLS, forwards the public scheme and manages the service lifecycle. Use the assigned onrender.com address.
3. Set each variable individually using the existing Neon connection details. For Blueprint updates, edit existing service secrets directly. Enter values without shell quotes or interpolation. The hash must remain a literal string including its dollar signs. See the [placeholder template](.env.prod.example).

| Environment variable | Required value |
| --- | --- |
| `NEON_HOST` | Existing **direct** Neon host, e.g. the hostname without `-pooler`, protocol, path, port or query |
| `NEON_DATABASE` | Existing PostgreSQL 17 database name |
| `SPRING_DATASOURCE_USERNAME` | Role owning the target schema and authorized to migrate it |
| `SPRING_DATASOURCE_PASSWORD` | Raw password of that role |
| `FINVENTORY_JUDGE_PASSWORD_HASH` | Full 60-character bcrypt value including the leading dollar sign. Supply for judging only |

Render supplies `PORT` (normally 10000). Spring listens on `0.0.0.0` at that port and falls back to 8080 on OCI. The image selects prod. Leave `SPRING_PROFILES_ACTIVE`, `SPRING_DATASOURCE_URL`, developer passwords, `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` unset. Use the original Neon host for certificate verification. The application enforces `sslmode=verify-full` and shares the direct connection between Flyway and a Hikari pool of up to three with zero minimum idle connections.

4. Select **Apply** or **Create Web Service**. For updates use **Manual Deploy → Deploy a specific commit**. Verify Java 21, the prod profile, Flyway V14 and startup in **Logs**. Verify **Live** and RAM under **Metrics**. The health URL checks HTTP liveness. Verify authenticated database access separately. On Free, an idle service can sleep after 15 minutes. Open it before judging and allow time for a cold start. Recurring tasks pause during sleep. Sessions are in memory and a restart requires sign-in. PostgreSQL holds durable records. No local files are required across restarts.
5. Verify using the actual host. Expect judge mode, a Vue shell, 401 for an anonymous API request and a Secure, HttpOnly, SameSite=Lax cookie.

```bash
read -rp 'Render hostname without https://: ' DOMAIN
curl -fsS --retry 12 --retry-all-errors --retry-delay 10 "https://$DOMAIN/api/v1/auth/method"
curl -fsS "https://$DOMAIN/accounts/42" | grep -F 'id="app"'
test "$(curl -sS -o /dev/null -w '%{http_code}' "https://$DOMAIN/api/v1/users/me")" = 401
curl -fsS -D - -o /dev/null "https://$DOMAIN/api/v1/auth/csrf" | grep -i '^set-cookie:' | cut -d';' -f2-
```

Open /sign-in in a private window. Check rejection of an incorrect password, then use the private password, complete onboarding and refresh /reports. Verify a synthetic entry survives logout and sign-in. Confirm logout returns protected pages to sign-in. Confirm V14 in Neon with the SQL below. Keep credentials, tokens and unredacted logs out of screenshots.

```sql
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;
```

For rollback, choose the last healthy, schema-compatible deploy in **Events → Rollback** and verify its environment and authentication settings. The database retains migrated data. For incompatible schema changes stop writes, validate a recovery branch, reconcile writes and verify before switching. Avoid concurrent application services pointing at the same Neon database.

### Local resource verification

Docker Desktop enforced 512 MiB, zero extra swap and 0.1 CPU on Linux AMD64. With a 224 MiB heap ceiling, Serial GC, one active processor, 12 Tomcat workers and three database connections, the measured cgroup peak was about 363 MiB after startup, repeated HTTPS login checks, 100 reads across five workers and a synthetic cash reconciliation. The run had zero OOM kills. Startup took about three minutes, so Docker allows four minutes for startup. The Render health check uses the same liveness URL. These measurements cover the local rehearsal. Check actual service metrics and allow for Neon wake-up on Render.

### Optional local image check

The root Dockerfile uses the native build platform for Node and Java and a multi-architecture runtime. Render targets Linux AMD64. To reproduce the resource cap locally with a private env file, use the following commands. Running the application applies migrations and runs scheduled work. Use a disposable database during rehearsal.

```bash
docker build --platform linux/amd64 -t finventory:render .
docker run -d --name finventory-test --memory=512m --memory-swap=512m --cpus=0.1 \
  -e PORT=10000 --env-file .env.prod -p 127.0.0.1:10000:10000 finventory:render
docker logs --tail 60 finventory-test
docker stats --no-stream finventory-test
docker exec finventory-test cat /sys/fs/cgroup/memory.peak
docker inspect --format '{{.State.Health.Status}} {{.State.OOMKilled}}' finventory-test
```

## OCI Ampere alternative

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

The image selects `prod`, listens on 8080 and constructs the JDBC URL with port 5432, `sslmode=verify-full` and the JVM trust store. For competition access, add FINVENTORY_JUDGE_PASSWORD_HASH as described above. Omit the complete hash line for a locked shell. Keep development settings and local JDBC URL overrides out of the file. Omit `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`. These optional values supply the OAuth client ID and secret for the existing Google backend. A single value fails startup. The UI hides Google even when configured. The future callback is `https://YOUR_DOMAIN/login/oauth2/code/google`.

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

Expect `{"method":"judge"}` with judge access enabled or `{"method":"unavailable"}` with all providers omitted. Confirm Flyway reaches V14 and Java starts. The Docker health check polls this same public API for liveness. Restart policy covers process exits and host reboots. Investigate an unhealthy running process using the logs.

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

Expect a Secure, HttpOnly, SameSite=Lax cookie and a healthy container after startup. Open and refresh /reports in a browser. Verify the configured sign-in mode and bundled assets. Keep logs private. In Neon's SQL editor verify the migration history with `SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;`.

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


## M06-T02 release check

The owner reports an existing Render service and Neon database. Keep the Singapore service and the direct Neon connection. The manual deployment procedure above applies to the reviewed feature commit. Flyway V14 adds CSV import receipts and the starter-category view. The app uses the existing protected settings, reports and transaction routes.

For local verification use a disposable PostgreSQL 17 database and the production image. The Render rehearsal above describes the port and memory settings. After health succeeds, refresh /settings and /reports. Check that an unauthenticated /api/v1/data/backup.json returns 401. Sign in with a synthetic identity, create a cash account, import two expenses and verify the exact report sum. Download history and JSON. Preview the backup in a fresh synthetic workspace, confirm once, reconcile balances and verify that another restore is blocked. Local loopback checks can use an isolated Docker network with a temporary SPRING_DATASOURCE_URL pointing to the disposable database. Keep Render on its verified Neon TLS configuration.
