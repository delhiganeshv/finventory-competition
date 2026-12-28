# Finventory

Finventory is a personal finance web app for tracking accounts and organizing income and expenses. Try the [local demo](#local-development-setup) with two independent profiles.

See the [Render, OCI and Neon deployment guide](DEPLOYMENT.md) for the Java 21 production image, HTTPS, health checks and rollback. The competition deployment uses a private judge password. Google sign-in remains deferred.

## Feature highlights

1. **Personalize the app.** Sign in, complete onboarding and save reporting currency and appearance preferences.
2. **Manage accounts.** Set opening balances, view balances by currency, and archive or restore accounts.
3. **Organize categories.** Start with default income and expense categories, add subcategories and restore archived entries.
4. **Review your finances.** Compare posted income and spending, explore monthly trends and category shares, and check budget usage in Reports.
5. **Manage currencies.** Open Investments > Exchange rates to enter a dated pair. Transfer between two accounts and inspect the amount received.
6. **Track investments.** Add an asset, record a buy or sale against cash, then update its manual price to review cost, gains and allocation.
7. **Track debts.** In Debts, choose borrowed or lent, post principal to a cash account, then record a payment or collection. Choose a category when adding interest. Review net worth on Dashboard and Reports.
8. **Schedule payments.** In Transactions, open Upcoming & recurring to repeat income, expenses or transfers. Review pending entries before posting or enable automatic posting. Use the header bell to set due-date and budget reminders.
9. **Try a second profile.** Switch demo users to see separate accounts, categories and settings.

## Technology stack

| Component | Tools |
| --- | --- |
| Backend | Java 21, Spring Boot, Spring Security, Spring Data JPA |
| Database | PostgreSQL 17, Flyway, Docker Compose |
| Frontend | Vue 3, TypeScript, Pinia, Vite, Bootstrap 5, SCSS |
| Tests | JUnit, Testcontainers, Vitest |

## Prerequisites

Use Git, JDK 21, Node.js 24 with npm, and Docker with Compose v2 with `--wait` support. The wrapper supplies Maven. Python 3.9+ is optional for knowledge checks.

## Local development setup

1. **Clone the repository** in terminal A.

   ```sh
   git clone https://github.com/delhiganeshv/finventory-competition.git
   cd finventory-competition
   ```

2. **Start Docker and check your tools.** In PowerShell, use `npm.cmd` if script execution is restricted.

   ```sh
   javac -version
   node -v
   npm -v
   docker compose version
   ```

3. **Configure local sign-in and PostgreSQL.** Create the Git-ignored file `backend/.env.dev-auth.properties`. Replace the placeholders with two different random alphanumeric passwords. These demo accounts work only in `dev`.

   ```properties
   FINVENTORY_DEV_DEMO_ONE_PASSWORD=<first-local-password>
   FINVENTORY_DEV_DEMO_TWO_PASSWORD=<second-local-password>
   ```

   In terminal A, set the [database variables](.env.example) for Compose and Spring Boot. Enter the same password each time you reuse the volume.

   **Windows PowerShell**

   ```powershell
   $env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/finventory'
   $env:SPRING_DATASOURCE_USERNAME = 'finventory'
   $password = Read-Host 'Local database password' -AsSecureString
   $env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $password).Password
   ```

   **macOS/Linux (Bash)**

   ```bash
   export SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/finventory
   export SPRING_DATASOURCE_USERNAME=finventory
   read -rsp 'Local database password: ' SPRING_DATASOURCE_PASSWORD
   echo
   export SPRING_DATASOURCE_PASSWORD
   ```

4. **Start PostgreSQL** from the repository root. Wait for the health check. If port 5432 is busy, set `POSTGRES_PORT` and change the JDBC URL to match before starting.

   ```sh
   docker compose up -d --wait
   docker compose ps
   ```

5. **Start Spring Boot** in terminal A. The backend applies Flyway migrations and listens on `127.0.0.1:8080`. Leave it running.

   **Windows PowerShell**

   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
   ```

   **macOS/Linux**

   ```sh
   cd backend
   sh ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```

6. **Install frontend dependencies** from `package-lock.json` in terminal B at the repository root.

   ```sh
   cd frontend
   npm ci
   ```

7. **Start Vite** in terminal B. It proxies API requests to Spring Boot.

   ```sh
   npm run dev
   ```

8. **Open [Finventory](http://127.0.0.1:5173/)** or the local URL Vite prints. Choose **Demo One** or **Demo Two**, enter the matching password from step 3 and complete first-time setup. Use synthetic data and keep banking credentials and identifiers private. [Swagger UI](http://127.0.0.1:8080/swagger-ui/index.html) is available in `dev`.

9. **Stop the services.** Press Ctrl+C in both terminals. In terminal A, return to the root with the database variables still set. The named volume retains your data.

   ```sh
   cd ..
   docker compose down
   ```

## Dependencies and storage

| Scope | Default location | Contents |
| --- | --- | --- |
| User | `~/.m2/wrapper/dists/` | Maven distribution downloaded by the wrapper |
| User | Windows `%USERPROFILE%\.m2\repository`, macOS/Linux `~/.m2/repository` | Maven dependencies shared across projects, separate from system libraries |
| Project | `frontend/node_modules/` | Local packages installed by `npm ci` |
| Generated | `backend/target/` | Compiled classes, test results and packaged backend |
| Generated | `frontend/dist/` | Production frontend build |
| Docker | `postgres_data` in [compose.yaml](compose.yaml) | Persistent PostgreSQL data for this Compose project |

## IDE setup and dependency troubleshooting

Import [backend/pom.xml](backend/pom.xml) as a Maven project in your editor. Run npm commands separately in `frontend/`.

**IntelliJ IDEA**

1. Open the POM as a project or link it in the Maven tool window. Under **File → Project Structure**, select JDK 21 as the project SDK.
2. In **Settings → Build Tools → Maven**, choose the Maven Wrapper for Maven home. Keep the default local repository or match `~/.m2/settings.xml` if you override it.
3. Set **Importing → JDK for importer** and **Runner → JRE** to JDK 21. Choose **Reload All Maven Projects** in the Maven tool window.

**VS Code**

Install the [Extension Pack for Java](https://marketplace.visualstudio.com/items?itemName=vscjava.vscode-java-pack) and open the repository root. Run **Java: Import Java projects in workspace** to import the backend. Use **Java: Configure Java Runtime** to check the project JDK and map Java 21 to your installed JDK if needed.

**Check outside the IDE**

From `backend/`, check the active JDK and compile without starting PostgreSQL.

| PowerShell | macOS/Linux |
| --- | --- |
| `.\mvnw.cmd -v` | `sh ./mvnw -v` |
| `.\mvnw.cmd compile` | `sh ./mvnw compile` |

If downloads fail, check connectivity, proxy and mirror settings in `~/.m2/settings.xml`. If compilation succeeds but imports stay red, match the IDE's JDK, Maven settings and repository to the shell, then reload the POM. Let Maven manage all JARs. Keep machine-specific paths and IDE settings local.

## Move financial data

1. Open **Data management** in the sidebar or under **More** on mobile. Use the CSV template for posted income and expenses. Review validation errors and select any duplicates you intend to include.
2. Export transactions from **Transactions** or choose a date range and currency in **Reports**.
3. Download a private JSON backup. To restore, sign in to an empty workspace, preview a trusted file and confirm the counts and settings. Existing financial data blocks restoration.

See the [CSV example and JSON field reference](knowledge/features/data-management.md). Use synthetic records in the shared judge account.

## Tests and verification

Run each row from the directory shown. Backend integration tests use Docker to start a disposable PostgreSQL instance independently of Compose.

| Directory | Check | PowerShell | macOS/Linux |
| --- | --- | --- | --- |
| `backend/` | Compile, test and package | `.\mvnw.cmd clean verify` | `sh ./mvnw clean verify` |
| `frontend/` | Unit tests | `npm.cmd test` | `npm test` |
| `frontend/` | Type-check and build | `npm.cmd run build` | `npm run build` |
| Root | Validate knowledge | `python scripts/context.py validate` | `python3 scripts/context.py validate` |
| Root | Test knowledge tools | `python -B -m unittest discover -s scripts/tests -v` | `python3 -B -m unittest discover -s scripts/tests -v` |

## Project structure and documentation

| Path | Purpose |
| --- | --- |
| [backend/](backend/) | Spring Boot API, migrations and integration tests |
| [frontend/](frontend/) | Vue application and frontend tests |
| [knowledge/](knowledge/) | [Architecture](knowledge/ARCHITECTURE.md), [financial rules](knowledge/BUSINESS_RULES.md), [privacy](knowledge/DECISIONS.md#d10--data-privacy-and-minimization) and [feature specifications](knowledge/features/) |
| [scripts/](scripts/) | Search and validate the knowledge base |

From the root, use `python scripts/context.py list` to find section IDs and `python scripts/context.py get ARCH.LOCAL_DEVELOPMENT` for setup details. Contributors should follow the [GitHub workflow](knowledge/WORKFLOW.md) and [agent instructions](AGENTS.md).

## Roadmap

M01 through M05 are complete. M06 covers [recurring payments and reminders](knowledge/features/automation.md) and [data management](knowledge/features/data-management.md). See the [implementation roadmap](knowledge/PROGRESS.md#approved-seven-day-implementation-roadmap) and [demo checks](knowledge/PROGRESS.md#competition-demo-verification).
