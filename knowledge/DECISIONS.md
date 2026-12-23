<!-- SECTION: DECISION.RELEASE_SCOPE -->
# D1 — Competition release scope

Keywords: decision, competition, deadline, scope, priority

**Status:** Proposed, awaiting approval. Competition deadline and mandatory demonstration flows are unknown.

- **Context** — The modules differ in effort and depend on the transaction foundation.
- **Proposed approach** — Deliver the competition core first and schedule remaining requested work (CORE.RELEASE_SCOPE).
- **Reasoning and trade-offs** — Prioritizes complete demo workflows and accuracy, with advanced functionality arriving later. Confirm schedule and mandatory demo features.
<!-- END_SECTION: DECISION.RELEASE_SCOPE -->

<!-- SECTION: DECISION.FINANCIAL_MODEL -->
# D2 — Transaction financial model

Keywords: decision, financial model, account effects, transaction ledger, balance

**Status:** Proposed, awaiting approval.

- **Context** — Transfers, card repayments, goals, investments and debts can create duplicate cash-flow effects.
- **Proposed approach** — Event-based transactions with signed account effects, derived balances and explicit classifications (CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC).
- **Reasoning and trade-offs** — Supports consistent cross-module reporting with coordinated writes and reconciliations for edits and settlements.
<!-- END_SECTION: DECISION.FINANCIAL_MODEL -->

<!-- SECTION: DECISION.AUTHENTICATION -->
# D3 — Authentication and deployment

Keywords: decision, Google identity, deployment, sessions, hosting, monolith

**Status:** Proposed, awaiting approval. Google Sign-In and Spring Security are requested. Google Cloud project and hosting availability are unresolved.

- **Context** — Web, Android and eventual Electron share owner-scoped financial data.
- **Proposed approach** — Google-only identity, one Spring API and PostgreSQL database, browser sessions, native secure credentials and isolated demo data (FEATURE.AUTHENTICATION.OVERVIEW, ARCH.OVERVIEW).
- **Reasoning and trade-offs** — One identity and server simplify cross-device behavior. Native credential lifecycle and provider configuration require integration effort.
<!-- END_SECTION: DECISION.AUTHENTICATION -->

<!-- SECTION: DECISION.CURRENCY -->
# D4 — Currency and date policy

Keywords: decision, INR, FX, historical, reporting, timezone, rate provider

**Status:** Proposed, awaiting approval. INR is the requested default. Other priority currencies and desired rate provider are unresolved.

- **Context** — Converted summaries must reconcile while preserving original amounts and dates.
- **Proposed approach** — User timezone, manual historical FX first, source/as-of dates and missing-rate coverage (FEATURE.CURRENCY.LOGIC, CORE.DATES).
- **Reasoning and trade-offs** — Reproducible manual values are suitable for the initial release and require user-maintained rates until provider integration.
<!-- END_SECTION: DECISION.CURRENCY -->

<!-- SECTION: DECISION.INVESTMENT_DEBT -->
# D5 — Investment cost and debt classification

Keywords: decision, cost basis, FIFO, weighted average, investment, debt, principal

**Status:** Proposed, awaiting approval. Confirm if FIFO or another method is required.

- **Context** — Holdings, cash and liabilities must reconcile, and cost method affects realized gain.
- **Proposed approach** — Weighted-average acquisition cost, investment cash separate from holdings and principal separate from interest/fees (FEATURE.INVESTMENTS.CALCULATIONS, FEATURE.DEBTS.LOGIC).
- **Reasoning and trade-offs** — Weighted average simplifies manual portfolio tracking. Cost choice affects realized gains and needs confirmation.
<!-- END_SECTION: DECISION.INVESTMENT_DEBT -->

<!-- SECTION: DECISION.DESIGN -->
# D6 — Design and navigation

Keywords: decision, design, Stitch, navigation, UI, theme

**Status:** Proposed, awaiting approval and generated design review.

- **Context** — The requested visual system must support one responsive frontend.
- **Proposed approach** — Review Stitch references, then use the proposed mobile tabs and desktop sidebar (DESIGN.THEME, DESIGN.NAVIGATION, DESIGN.STITCH).
- **Reasoning and trade-offs** — Shared components enable consistency and efficient development. Additional destinations use nested navigation on smaller screens.
<!-- END_SECTION: DECISION.DESIGN -->

<!-- SECTION: DECISION.BACKUP_SYNC -->
# D7 — Backup and synchronization

Keywords: decision, sync, backup, restore, Drive, Sheets, offline

**Status:** Proposed, awaiting approval. Confirm whether cloud backup/import or offline entry is mandatory for the competition.

- **Context** — One backend supports cross-device data access, with backup and integrations requested.
- **Proposed approach** — Online-first shared backend, manual export/restore core, Drive and Sheets follow-on (FEATURE.DATA_MANAGEMENT.BACKUP_SYNC).
- **Reasoning and trade-offs** — Avoids offline merge complexity and lets core flows ship first. Initial writes require connectivity, and cloud integration arrives later.
<!-- END_SECTION: DECISION.BACKUP_SYNC -->

<!-- SECTION: DECISION.PLATFORMS -->
# D8 — Platform delivery order

Keywords: decision, web, PWA, Android, Electron, desktop, device

**Status:** Proposed, awaiting approval. Android target/testing device and desktop judging needs are unresolved.

- **Context** — One shared frontend is required, with web and Android as platform priorities.
- **Proposed approach** — Web/PWA and Android first, Electron follow-on (PLATFORM.WEB, PLATFORM.ANDROID, PLATFORM.DESKTOP).
- **Reasoning and trade-offs** — Concentrates demo/testing effort on priority platforms while keeping the codebase portable. Desktop packaging follows.
<!-- END_SECTION: DECISION.PLATFORMS -->

<!-- SECTION: DECISION.LOCALIZATION -->
# D9 — Language and formatting

Keywords: decision, English, localization, Indian grouping, locale, currency

**Status:** Proposed, awaiting approval. Confirm localization needs.

- **Context** — INR is the required default, with selectable reporting currencies.
- **Proposed approach** — English initially, INR and Indian number grouping where appropriate, configurable currency/locale/timezone.
- **Reasoning and trade-offs** — Supports the initial audience with limited translation effort. Additional languages require later work.
<!-- END_SECTION: DECISION.LOCALIZATION -->

<!-- SECTION: DECISION.KNOWLEDGE_BASE -->
# Project knowledge and selective retrieval

Keywords: decision, knowledge base, documentation, agent, Markdown, context, Python

**Status:** accepted and implemented as requested for the knowledge tooling.

- **Context** — project context must persist across sessions and different coding agents with simple maintenance and limited context usage.
- **Selected approach** — canonical sectioned Markdown under `knowledge/`, standard-library Python retrieval/validation, and shared root instructions.
- **Reasoning and trade-offs** — direct file reads keep the knowledge current without extra runtime services or synchronization. Literal discovery depends on maintained titles and keywords. Agents choose the appropriate sections and explicit dependencies.
<!-- END_SECTION: DECISION.KNOWLEDGE_BASE -->

<!-- SECTION: DECISION.APPLICATION_STRUCTURE -->
# Monorepo and layer conventions

Keywords: decision, monorepo, backend, layered, package, frontend, Vue, structure

**Status:** approved by the user's structural conventions.

- **Context** — the backend and shared frontend need independent builds and an understandable structure within a single competition project.
- **Selected approach** — use `com.personalfinance` with package-by-layer Spring Boot responsibilities and feature-specific Vue directories. Add centralized Bootstrap/SCSS theme files, small platform adapters when needed, and lightweight application tests. See ARCH.BACKEND, ARCH.FRONTEND, DESIGN.THEME and ARCH.TESTING.
- **Reasoning and trade-offs** — flat technical layers are easy to navigate during initial development. Feature-specific subpackages can be introduced within a layer as it grows. The shared frontend groups feature responsibilities together and keeps shared components reusable. The earlier proposed backend package-by-feature layout is superseded by this decision.
<!-- END_SECTION: DECISION.APPLICATION_STRUCTURE -->

<!-- SECTION: DECISION.VERSION_CONTROL -->
# GitHub Flow and independent repository

Keywords: decision, GitHub, version control, repository, branch protection, CI, PR, private

**Status:** approved GitHub workflow, separate repository choice and public visibility. Initial main protection is enabled and verified. Required status checks are configured after the initial CI run.

- **Context** — the local scaffold had no Git metadata while the existing same-named private GitHub repository contained a different application history and implementation.
- **Selected approach** — preserve the existing repository, initialize a baseline for the local scaffold in `delhiganeshv/finventory-competition`, and use short-lived task branches and owner-reviewed PRs to main. The owner initially selected private visibility and then explicitly approved public visibility to enable branch protection on the current plan. Establish lightweight CI checks and traceable issue, commit and PR references under WORKFLOW.GIT, WORKFLOW.PULL_REQUESTS and WORKFLOW.CI.
- **Reasoning and trade-offs** — keeping histories independent prevents unintended overwrites. Public visibility permits protection under GitHub Free and makes the competition repository source, issue and PR contents public. The evidence pack remains external. Required checks depend on successful CI execution and verified GitHub configuration.
<!-- END_SECTION: DECISION.VERSION_CONTROL -->
