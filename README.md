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

Use a JDK 21 or compatible newer JDK, Node.js 22.12+ and npm. Python 3.9+ is needed for the knowledge utility. The Maven Wrapper supplies Maven and downloads dependencies on the first build.

Backend (PowerShell)

```powershell
Set-Location backend
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

On Unix-like systems, use `sh ./mvnw clean verify` and `sh ./mvnw spring-boot:run` from `backend/`.

Frontend (from the repository root in a separate terminal)

```bash
cd frontend
npm ci
npm run build
npm run dev
```

The backend defaults to `http://localhost:8080`. Vite serves the frontend on `http://localhost:5173` and forwards `/api` requests to the backend. The scaffold contains no business API routes yet. Database, authentication and native-platform integration follow as their modules are implemented.

Root `.env.example` documents configuration environment variables. Set them in the shell or deployment environment as needed, keeping actual credentials local.
