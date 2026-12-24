# Finventory

Finventory is a cross-platform personal finance application for a hobby competition. The project has a layered Spring Boot backend and shared Vue frontend in a single repository. Stage 3 decisions and the seven-day roadmap are approved. Business features remain unimplemented; see knowledge/PROGRESS.md for the next milestones.

## Monorepo

```text
backend/     Spring Boot (com.personalfinance)
frontend/    Vue 3, TypeScript, Vite, Bootstrap 5 and SCSS
knowledge/   Project specifications and sectioned knowledge
scripts/     Standard-library context tooling and tests
```

Backend and frontend are independently buildable. Add technical layers, feature directories and native-platform integration incrementally according to [ARCHITECTURE.md](knowledge/ARCHITECTURE.md).

## Project knowledge

Standard Markdown documents in `knowledge/` hold the project scope, architecture, business rules, design references, significant decisions, module requirements and progress. [AGENTS.md](AGENTS.md) describes the shared agent workflow. Section identifiers are stable and can be used by any developer or AI coding agent.

| Document | Contents |
| --- | --- |
| [PROJECT.md](knowledge/PROJECT.md) | Objectives, stack, constraints and release scope |
| [ARCHITECTURE.md](knowledge/ARCHITECTURE.md) | Architecture, folder structure, integrations and setup |
| [BUSINESS_RULES.md](knowledge/BUSINESS_RULES.md) | Shared financial and integrity rules |
| [DESIGN.md](knowledge/DESIGN.md) | Theme, navigation, screens and Google Stitch master prompt |
| [DECISIONS.md](knowledge/DECISIONS.md) | Decision register, including outstanding approvals |
| [PROGRESS.md](knowledge/PROGRESS.md) | Status, implementation order and acceptance gates |
| [WORKFLOW.md](knowledge/WORKFLOW.md) | GitHub Flow, issues, PRs, CI and branch protection |
| [features/](knowledge/features/) | Module-specific requirements and rules |

## GitHub development workflow

The central repository for this scaffold is [finventory-competition](https://github.com/delhiganeshv/finventory-competition). Fetch current `origin/main` and work on a task-specific branch. Verify the affected functionality, commit with Conventional Commits and prepare a pull request using the [PR template](.github/pull_request_template.md). The [CI workflow](.github/workflows/ci.yml) checks the backend, frontend and knowledge base on pull requests. Owner approval is required before merging, even after checks pass.

The repository is public following explicit owner approval. Consult [WORKFLOW.PROTECTION](knowledge/WORKFLOW.md#main-branch-protection-and-repository-policy) for the required protection settings and verify enforcement in GitHub before merging. Competition evidence is maintained in the external evidence pack rather than in the application repository.

## Selective context retrieval

The standard-library Python 3.9+ utility at `scripts/context.py` reads Markdown directly from the knowledge directory. Run these commands from the project root, or provide the script's absolute path when running from another working directory.

```bash
python scripts/context.py --help
python scripts/context.py list
python scripts/context.py search "budget"
python scripts/context.py get FEATURE.TRANSACTIONS.LOGIC
python scripts/context.py get CORE.FINANCE FEATURE.BUDGETS.LOGIC
python scripts/context.py get FEATURE.BUDGETS.LOGIC --deps
python scripts/context.py validate
```

List/search return identifiers, titles and source paths. Search matches identifiers, titles and keywords case-insensitively. Get returns only the requested sections, with source locations. `--deps` explicitly traverses dependencies, preserving requested and declared order and returning each section once, even if a cycle exists. Validation reports invalid markers, duplicate IDs, unresolved dependencies and cycles. Errors return a nonzero exit status.

Representative tasks

```bash
python scripts/context.py get FEATURE.TRANSACTIONS.OVERVIEW FEATURE.TRANSACTIONS.LOGIC
python scripts/context.py get FEATURE.BUDGETS.LOGIC --deps
python scripts/context.py get FEATURE.INVESTMENTS.CALCULATIONS
python scripts/context.py get DESIGN.THEME
```

## Maintaining knowledge

Use an opening `<!-- SECTION: IDENTIFIER -->` and matching `<!-- END_SECTION: IDENTIFIER -->` around each standalone Markdown section. Start with a heading and comma-separated `Keywords:` metadata. Optional `Dependencies:` contains comma-separated section IDs. Keep IDs globally unique and stable, with no nesting. Update relevant sections when behavior changes, and validate afterward. The tool reads current files on each run and has no search index or agent-specific memory.

Run the automated tests

```bash
python -B -m unittest discover -s scripts/tests -v
```

## Build and run locally

Use a JDK 21 or compatible newer JDK, Node.js 22.12+ and npm, and a running Docker Engine with Docker Compose. Python 3.9+ is needed for the knowledge utility. The Maven Wrapper supplies Maven and downloads dependencies on the first build.

### PostgreSQL and backend

From the repository root, set local database variables in the terminal that will run Compose and Spring Boot. Choose a strong local password when prompted. These PowerShell commands keep the password out of command history.

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/finventory'
$env:SPRING_DATASOURCE_USERNAME = 'finventory'
$password = Read-Host 'Local database password' -AsSecureString
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $password).Password
docker compose up -d --wait
docker compose ps
```

On Unix-like systems, use the following commands in Bash.

```bash
export SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/finventory
export SPRING_DATASOURCE_USERNAME=finventory
read -rsp 'Local database password: ' SPRING_DATASOURCE_PASSWORD; echo
export SPRING_DATASOURCE_PASSWORD
docker compose up -d --wait
docker compose ps
```

Compose runs PostgreSQL 17 alone, listening on `127.0.0.1:5432`, with a named data volume. If the host port is unavailable, set `POSTGRES_PORT` to an available port (for example, 55432) and update the port in `SPRING_DATASOURCE_URL` accordingly. Reuse the same credentials for an existing volume. PostgreSQL applies its initialization environment variables only when creating a new database directory.

Before starting the development backend for the first time, generate two distinct local passwords from the repository root. The file is ignored by Git and the command preserves an existing file.

```bash
python -c "from pathlib import Path; import secrets; p=Path('backend/.env.dev-auth.properties'); p.exists() or p.write_text('FINVENTORY_DEV_DEMO_ONE_PASSWORD='+secrets.token_urlsafe(32)+'\nFINVENTORY_DEV_DEMO_TWO_PASSWORD='+secrets.token_urlsafe(32)+'\n', encoding='utf-8')"
```

Backend (PowerShell)

```powershell
Set-Location backend
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

On Unix-like systems, use `sh ./mvnw clean verify` and `sh ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` from `backend/`. The verification build uses Testcontainers to start a separate disposable PostgreSQL 17 instance and requires a running Docker daemon. It runs independently of the Compose database and uses its own credentials and random host port, including in GitHub CI.

For local API documentation, activate the `dev` Spring profile with `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` on Unix-like systems or `.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'` on Windows. Open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html), [OpenAPI JSON](http://127.0.0.1:8080/v3/api-docs) or [OpenAPI YAML](http://127.0.0.1:8080/v3/api-docs.yaml). The default configuration disables documentation and Swagger UI. The generated API definition will populate as business controllers are implemented.

Spring Boot connects to PostgreSQL on startup, Flyway initializes its schema history and Hibernate validates the schema. Flyway applies `V1__create_users.sql` to create the identity table and `V2__create_user_preferences.sql` to create the preferences table and backfill preferences for existing identities. Additional versioned migrations will accompany financial modules.

To stop development, stop Spring Boot and Vite with Ctrl+C, then run `docker compose down` from the repository root with the same local environment variables. The volume survives shutdown and is reused by `docker compose up -d --wait`.

**Database reset deletes all local database data.** Stop the applications, back up any needed data, then run `docker compose down --volumes` followed by `docker compose up -d --wait`. Restart Spring Boot to reapply all available migrations to the new database.

For a future hosted PostgreSQL database such as Neon, set `SPRING_DATASOURCE_URL` to its provider-supplied JDBC URL (including TLS settings such as `sslmode=require`) and supply `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` via the deployment's environment or secret store. Use a database role with the privileges required by Flyway migrations. The same Spring configuration works without local Compose.

Frontend (from the repository root in a separate terminal)

```bash
cd frontend
npm ci
npm run build
npm run dev
```

The development backend runs at `http://127.0.0.1:8080`. Vite serves the frontend at `http://127.0.0.1:5173` and forwards API, OAuth and development API documentation paths to the backend. Open that frontend address to sign in and use the responsive application shell. Direct frontend navigation uses HTML5 history routing. Production packaging and history fallback configuration follow M07. Financial API routes and native-platform integration follow in their respective modules.

### Local authentication

Use the explicitly activated `dev` profile and the two synthetic accounts `demo-one` and `demo-two`. The development profile loads their separate passwords from the ignored `backend/.env.dev-auth.properties` file or the corresponding environment variables. Missing or identical passwords prevent startup, and the backend stores only in-memory password hashes. The backend is loopback-bound. The frontend sign-in page discovers the active server profile through `/api/v1/auth/method`; select Demo One or Demo Two and enter the corresponding configured password. For an API-only check, run the following in PowerShell from the repository root against the running backend:

```powershell
$localAuth = Get-Content backend/.env.dev-auth.properties -Raw | ConvertFrom-StringData
$base = 'http://127.0.0.1:8080/api/v1'
$csrf = Invoke-RestMethod "$base/auth/csrf" -SessionVariable session
Invoke-RestMethod "$base/auth/dev-login" -Method Post -WebSession $session -Headers @{$csrf.headerName=$csrf.token} -Body @{username='demo-one';password=$localAuth.FINVENTORY_DEV_DEMO_ONE_PASSWORD}
Invoke-RestMethod "$base/users/me" -WebSession $session
$csrf = Invoke-RestMethod "$base/auth/csrf" -WebSession $session
Invoke-RestMethod "$base/auth/logout" -Method Post -WebSession $session -Headers @{$csrf.headerName=$csrf.token}
```

Fetch a new CSRF token after login and logout. Each account has a separate persistent user ID. Google credentials are unnecessary in `dev`. Outside `dev`, configure `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` externally, use HTTPS, and initiate login at `/oauth2/authorization/google`. The configured OAuth redirect URI is `{baseUrl}/login/oauth2/code/google`. Production uses secure session cookies and rejects local authentication. Actual Google credential creation and Sign-In/deployment checks are scheduled for M07.

Root `.env.example` documents configuration environment variables. Docker Compose can read an ignored root `.env` file. Spring Boot reads the separate ignored development authentication properties file in `dev`; export database and production Google variables to its process environment. Keep credentials local.
