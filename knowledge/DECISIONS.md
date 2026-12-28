<!-- SECTION: DECISION.RELEASE_SCOPE -->
# D1 — Competition release scope

Keywords: decision, competition, deadline, scope, priority

**Status:** Accepted by the owner in Stage 3. Implementation remains planned.

- Target a working competition MVP within seven days.
- P0: Authentication, preferences, accounts, categories, transactions, transfers, upcoming transactions, dashboard, basic analytics, budgets, goals and responsive themes.
- P1: Investments, debts, multi-currency reporting, recurrence, reminders, CSV import/export and manual backup/restore.
- Preserve all remaining requirements as deferred functionality rather than removing them.

Related knowledge: CORE.RELEASE_SCOPE, PROGRESS.ORDER.
<!-- END_SECTION: DECISION.RELEASE_SCOPE -->

<!-- SECTION: DECISION.FINANCIAL_MODEL -->
# D2 — Transaction financial model

Keywords: decision, financial model, account effects, transaction ledger, balance

**Status:** Accepted by the owner in Stage 3. M02-T01 implements the persistence foundation (ARCH.DATABASE). M02-T04 adds income and expense posting. Editing remains planned.

- Use transaction events with signed account effects and derived balances.
- Store opening balances as special transactions.
- Apply only posted account effects to balances.
- Allow negative balances.
- Support editing posted transactions through atomic updates.
- Void posted transactions rather than physically deleting them.
- Archive accounts and categories while preserving history.
- Prevent duplicate posting and financial effects.
- Use BigDecimal, PostgreSQL NUMERIC and transactional writes.
- Introduce schema and models incrementally.

Related knowledge: CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC.
<!-- END_SECTION: DECISION.FINANCIAL_MODEL -->

<!-- SECTION: DECISION.AUTHENTICATION -->
# D3 — Authentication and deployment

Keywords: decision, Google identity, deployment, sessions, hosting, monolith

**Status:** Accepted by the owner in Stage 3. M01-T03 implements the backend identity, session and profile-gated development authentication; actual Google Sign-In and hosting verification remain planned.

- Google OAuth2/OIDC remains the long-term production identity decision. Verification is deferred for the competition.
- Request only basic identity scopes.
- Identify users using the Google subject identifier.
- Use secure server-side web sessions and CSRF protection.
- Enforce authenticated owner-level data isolation.
- Local development may use an explicitly isolated development-only test identity.
- Production must disable development authentication and fail closed when required credentials are missing.
- M07-T01 amendment (issue #56). The owner requested secure judge access during Google deferral. Under prod alone, a valid private bcrypt hash enables a single competition identity in its own owner namespace. With all providers absent the shell is public and protected access fails closed. Invalid hashes, mixed providers or partial Google credentials reject startup. The Google backend is retained and the Google option stays hidden.
- Use local PostgreSQL through Docker Compose during development.
- The owner reported OCI Ampere host capacity prevented provisioning. Activate the approved Render fallback for the competition. The owner selected Singapore for both services after the initial Oregon plan. Use one Docker web service on Free in Singapore and the existing Neon PostgreSQL 17 direct endpoint. Retain OCI instructions and portable ARM64 builds.
- Render supplies the HTTP port, HTTPS termination and forwarded headers. The ephemeral instance uses in-memory sessions and PostgreSQL persistence. The owner retains cloud configuration and deployment. See DEPLOYMENT.md.
- Package the Vue production build and Spring Boot application into one Docker application container.
- Maintain ARM64 compatibility and hosting-independent configuration.
- Postpone cloud account creation and provisioning until the MVP is ready.
- The owner confirmed the Render deployment with Neon. Actual Google authentication remains deferred.

Related knowledge: ARCH.OVERVIEW, ARCH.LOCAL_DEVELOPMENT, FEATURE.AUTHENTICATION.OVERVIEW.
<!-- END_SECTION: DECISION.AUTHENTICATION -->

<!-- SECTION: DECISION.CURRENCY -->
# D4 — Currency and date policy

Keywords: decision, INR, FX, historical, reporting, timezone, rate provider

**Status:** Accepted by the owner in Stage 3. M05-T01 implements manual rates, applied amounts and reporting coverage. See DECISION.M05.

- INR as the default reporting currency.
- Support currency-aware accounts, transactions and account effects.
- Manual historical exchange rates for the initial release.
- Preserve original amounts, currencies and applied rates.
- Surface unavailable conversion data rather than inventing values.
- Prevent changing an account's currency after financial history exists.
- Use LocalDate for business dates, Instant for system timestamps and ZoneId for user timezone.
- Store timestamps in UTC and use the user's timezone for financial period boundaries.

Related knowledge: CORE.DATES, FEATURE.CURRENCY.LOGIC.
<!-- END_SECTION: DECISION.CURRENCY -->

<!-- SECTION: DECISION.INVESTMENT_DEBT -->
# D5 — Investment cost and debt classification

Keywords: decision, cost basis, FIFO, weighted average, investment, debt, principal

**Status:** Accepted by the owner in Stage 3. M05-T01 implements weighted-average costs, manual valuations and posted trades. M05-T02 implements debt classification and consolidated valuation.

- Use weighted-average acquisition cost for portfolio tracking.
- Support manual asset prices and valuations.
- Separate investment holdings from uninvested account cash.
- Include acquisition fees in cost and deduct selling fees from proceeds.
- Prevent selling beyond available holdings.
- Separate borrowed/lent principal from interest and fees.
- Prevent double counting debt liabilities and investment assets in net worth.
- No statutory tax calculation or investment recommendations in the MVP.

Related knowledge: FEATURE.INVESTMENTS.CALCULATIONS, FEATURE.DEBTS.LOGIC.
<!-- END_SECTION: DECISION.INVESTMENT_DEBT -->

<!-- SECTION: DECISION.DESIGN -->
# D6 — Design and navigation

Keywords: decision, design, Stitch, navigation, UI, theme

**Status:** Accepted by the owner in Stage 3. Implementation remains planned.

- Retain the existing Google Stitch master prompt.
- Use Material You-inspired, mobile-first adaptive design.
- Vue 3, TypeScript, Bootstrap 5, SCSS, Lucide and ECharts.
- Light, dark and system appearances with customizable accent colors.
- Deep teal and the owner-reviewed Stitch typography (Red Hat Text for headings/KPIs, Instrument Sans for body/forms/tables).
- M01-T04 implements the reviewed Stitch tokens and the approved component radii; see DESIGN.THEME and DESIGN.REVIEW.
- Use desktop sidebar navigation and mobile bottom navigation.
- Treat generated Stitch code as a visual reference.
- Include accessible loading, empty, validation and error states.

Related knowledge: DESIGN.THEME, DESIGN.NAVIGATION, DESIGN.REVIEW.
<!-- END_SECTION: DECISION.DESIGN -->

<!-- SECTION: DECISION.BACKUP_SYNC -->
# D7 — Backup and synchronization

Keywords: decision, sync, backup, restore, Drive, Sheets, offline

**Status:** Accepted by the owner in Stage 3. M06-T02 delivers manual portability under M06-D03 and M06-D04.

- Online-first synchronization through the shared backend.
- CSV import with mapping, validation, duplicate preview and confirmation.
- CSV transaction export.
- Versioned JSON financial backup and restore.
- Allow full restoration into accounts without existing financial records.
- Restore atomically and assign ownership from the authenticated session.
- Exclude credentials, tokens and application secrets from backups.
- Do not retain original uploaded files.
- Defer offline synchronization, Google Drive and Sheets integrations.

Related knowledge: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT, FEATURE.DATA_MANAGEMENT.BACKUP_SYNC.
<!-- END_SECTION: DECISION.BACKUP_SYNC -->

<!-- SECTION: DECISION.PLATFORMS -->
# D8 — Platform delivery order

Keywords: decision, web, PWA, Android, Electron, desktop, device

**Status:** Accepted by the owner in Stage 3. Implementation remains planned.

- Responsive web application first.
- PWA installation if time permits.
- Android and Electron deferred until after the competition.

Related knowledge: PLATFORM.WEB, PLATFORM.ANDROID, PLATFORM.DESKTOP.
<!-- END_SECTION: DECISION.PLATFORMS -->

<!-- SECTION: DECISION.LOCALIZATION -->
# D9 — Language and formatting

Keywords: decision, English, localization, Indian grouping, locale, currency

**Status:** Accepted by the owner in Stage 3. Implementation remains planned.

- English, en-IN locale, INR and Asia/Kolkata defaults.
- Indian number grouping and configurable timezone.
- Use Intl APIs for frontend formatting.
- Additional language translations deferred.

Related knowledge: FEATURE.SETTINGS.OVERVIEW, CORE.DATES.
<!-- END_SECTION: DECISION.LOCALIZATION -->

<!-- SECTION: DECISION.PRIVACY -->
# D10 — Data privacy and minimization

Keywords: decision, privacy, sensitive identifiers, minimization, synthetic data

**Status:** Accepted by the owner in Stage 3. Mandatory across all planned modules.

- This is a mandatory cross-cutting requirement.
- Do not collect government IDs, bank account numbers, card numbers, PINs, CVVs, OTPs, banking credentials, payment identifiers, demat identifiers or similar sensitive identifiers.
- Financial accounts are logical tracking records, not connected bank accounts.
- Use only necessary display names, account types, currencies, balances and financial records. M01-T03 stores the identity provider and validated subject, internal ID, display name, optional verified email, and creation/update timestamps. Provider tokens are session-only; API responses omit provider subjects and tokens. Development login passwords are externally supplied through an ignored local properties file or environment variables and stored as in-memory hashes; test credentials are generated.
- Exclude unsupported sensitive fields from data imports.
- Warn users against entering sensitive identifiers into free-text fields.
- Protect financial records, exports, logs and evidence.
- Use synthetic demonstration data.

Related knowledge: CORE.VALIDATION, FEATURE.ACCOUNTS.OVERVIEW, FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT.
<!-- END_SECTION: DECISION.PRIVACY -->

<!-- SECTION: DECISION.M02 -->
# M02 — Financial foundation

Keywords: M02, decisions, persistence, accounts, categories, transactions, integrity, Stitch, verification
Dependencies: DECISION.FINANCIAL_MODEL, DECISION.CURRENCY, DECISION.PRIVACY

**Status:** Owner-approved Stage 3 plan. M02-T01 merged in PR #22. M02-T02 merged in PR #24. M02-T03 merged in PR #26. M02-T04 merged in PR #30. M02-T05 merged in PR #32. These decisions refine D1–D10 for M02.

| Decision | Approved scope | Detailed rules |
| --- | --- | --- |
| M02-D01 | Financial persistence. Derive balances from posted effects across four core tables. | ARCH.DATABASE, CORE.FINANCE |
| M02-D02 | Account lifecycle. Create the opening position atomically and preserve archived positions. | FEATURE.ACCOUNTS.OVERVIEW |
| M02-D03 | Category lifecycle. Initialize defaults once per owner and support one level of subcategories. | FEATURE.CATEGORIES.OVERVIEW |
| M02-D04 | Basic transactions. Post income and expenses in account currency and expose history. | FEATURE.TRANSACTIONS.OVERVIEW, FEATURE.TRANSACTIONS.LOGIC, CORE.DATES |
| M02-D05 | Financial integrity. Protect concurrent writes, retries and owner boundaries. | CORE.VALIDATION, ARCH.API, ARCH.DATABASE |
| M02-D06 | UI and verification. Reuse approved references, group balances by currency and enforce D10. | DESIGN.REVIEW, PROGRESS.ORDER |
<!-- END_SECTION: DECISION.M02 -->

<!-- SECTION: DECISION.M03 -->
# M03 — Transfers, credit card repayments and transaction lifecycle

Keywords: M03, M03-D01, M03-D02, M03-D03, M03-D04, M03-D05, M03-D06, M03-D07, M03-D08, M03-D09, M03-D10, M03-D11, M03-D12, M03-D13, M03-D14, M03-D15, editing, lifecycle, transfer, repayment, overpayment
Dependencies: DECISION.M02, CORE.FINANCE

The owner approved both decisions in the M03-T01 handoff. Issue #33 tracks implementation. See FEATURE.TRANSACTIONS.LOGIC for posting and history.

- M03-D01 records a same-currency transfer between distinct asset accounts as one event with two equal and opposite effects. Record charges separately as expenses.
- M03-D02 specializes that posting for an asset payment to a credit card. Allow partial, full and excess payments. A positive card position is credit. Record interest and late fees separately as expenses.

Both kinds preserve the signed position and ordinary cash flow. Conversion, split transfers and card billing remain outside M03-T01.
The owner approved M03-D03 through M03-D05 for M03-T02 (issue #35).

- M03-D03 permits creation as UPCOMING, PENDING or POSTED. UPCOMING can become PENDING, POSTED or CANCELLED. PENDING can become POSTED or CANCELLED. Posted entries follow M03-D07. CANCELLED and VOIDED are terminal. Keep history and preserve status on later posted edits.
- M03-D04 distinguishes plans from initiated activity. Only the former require an expected date and can become overdue. Both contribute once to projections and remain editable after posting under M03-D06. Cancellation ends editing.
- M03-D05 requires an explicit actual date and fresh validation before atomic posting. Cancellation removes the projection and retains the entry. Competing actions must have a single winner.
- M03-D06 (owner approved, issue #37) permits atomic edits of UPCOMING, PENDING and POSTED income, expenses, transfers and card repayments. Preserve identity, creation time, kind and state. Validate the final combined account effects and keep metadata-only changes on the event. Require the current version and roll back every change together on failure.

The owner specified M03-D07 and M03-D08 in M03-T04 (issue #39).

- M03-D07 allows a single POSTED to VOIDED transition for ordinary transactions and refunds. Preserve identity, dates and signed effects. Exclude all sides from actual and projected balances at commit. An expense with posted refunds must have those refunds voided first. Opening corrections use the account workflow.
- M03-D08 posts each partial or full refund as a separate linked expense reversal on its own date, inheriting account, currency and category. Serialize the cap check and write on the expense row. Only title and notes remain editable while posted refunds exist. Correct a refund by voiding and re-entering it. A void releases capacity and retains the link.

The owner specified M03-D09 through M03-D12 in M03-T05 and M03-T06 (issue #41).

- M03-D09 opens a new creation draft for income, expense, transfer or card repayment. Copy editable content, accounts, category and tags. Use today in the owner's timezone, the ordinary initial status and a fresh submission key. The source, dates, lifecycle, effects and refund links stay independent.
- M03-D10 uses reusable, case-insensitively unique owner tags. Apply transaction associations atomically on eligible saves. Global rename and deletion take effect immediately across the owner's history. Deletion removes only the tag and links.
- M03-D11 defers transaction suggestions, historical prediction and AI recommendations until after the competition.
- M03-D12 consolidates activity by event before pagination. Search title and notes. Intersect filter groups and accept any selected option within each. Use actual dates first, then expected dates. Posted reporting uses actual dates exclusively.

The owner supplied M03-D13 through M03-D15 for issue #43.

- M03-D13 derives Net Income from posted income less signed net expenses. Recognize refunds on their own dates. Keep current balances and outstanding projections independent of the period. See CORE.FINANCE.
- M03-D14 provides one authenticated dashboard snapshot. Use reporting periods and separate original currencies, signed charts, account previews and logical activity. See FEATURE.DASHBOARD.OVERVIEW.
- M03-D15 verifies reconciliation with repeatable tests over real writes and read models. Corrections use existing versioned actions. No automated adjustments or reconciliation UI.
<!-- END_SECTION: DECISION.M03 -->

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

**Status:** approved GitHub workflow, separate repository choice and public visibility. Initial main protection is enabled and verified. Required status checks are configured after the successful initial CI run. PR #2 merged into main at b49e157 on 2026-12-23 and issue #1 closed.

- **Context** — the local scaffold had no Git metadata while the existing same-named private GitHub repository contained a different application history and implementation.
- **Selected approach** — preserve the existing repository, initialize a baseline for the local scaffold in `delhiganeshv/finventory-competition`, and use short-lived task branches and owner-reviewed PRs to main. The owner initially selected private visibility and then explicitly approved public visibility to enable branch protection on the current plan. Establish lightweight CI checks and traceable issue, commit and PR references under WORKFLOW.GIT, WORKFLOW.PULL_REQUESTS and WORKFLOW.CI.
- **Reasoning and trade-offs** — keeping histories independent prevents unintended overwrites. Public visibility permits protection under GitHub Free and makes the competition repository source, issue and PR contents public. The evidence pack remains external. Required checks depend on successful CI execution and verified GitHub configuration.
<!-- END_SECTION: DECISION.VERSION_CONTROL -->

<!-- SECTION: DECISION.M04 -->
# M04 — Monthly budgets and virtual financial goals

Keywords: M04-T01, budget, category, refund, goal, contribution, withdrawal, archive
Dependencies: DECISION.CURRENCY, DECISION.M03, CORE.FINANCE

The owner approved M04-D01 and M04-D02 in the M04-T01 request for issue #45.

- M04-D01 permits one overall and one per expense category each calendar month. Derive usage from eligible posted spending less applicable refunds. Allow overspending and amounts above 100%. Budget changes affect only the monthly plan. See FEATURE.BUDGETS.LOGIC.
- M04-D02 derives virtual savings from immutable contributions and withdrawals. Require positive amounts, reject excess withdrawals under concurrent use and retain history on archive. Reevaluate completion against the current target. All account and ledger aggregates exclude these allocations. See FEATURE.GOALS.LOGIC.

Implementation follows the original-currency dashboard policy. Capture the reporting currency at creation and match exact category IDs.

The owner approved M04-D03 and M04-D04 in the M04-T02 request for issue #47.

- M04-D03 covers posted income and net expenses, net cash flow, chronological monthly trends, category shares and full-month budget comparisons. Preserve signed refunds and archived history. See FEATURE.REPORTS.OVERVIEW.
- M04-D04 derives reports on demand from the owner's existing financial events and limits. Share dashboard period resolution, event aggregation and budget usage calculations. Keep a consistent snapshot and reuse signed charts, accessible tables and plan cards. No reporting storage or background jobs are needed.
<!-- END_SECTION: DECISION.M04 -->

<!-- SECTION: DECISION.M05 -->
# M05 - Currency, investments, debts and consolidated valuation

Keywords: M05-T01, M05-T02, M05-D01, M05-D02, M05-D03, M05-D04, principal, interest, net worth, manual rates, FX, holdings, fees, trades
Dependencies: DECISION.CURRENCY, DECISION.INVESTMENT_DEBT, CORE.FINANCE

Approved in the owner's M05-T01 request (issue #49).

- M05-D01 preserves original money, effective dates, execution rates and both sides of a transfer. Use positive manual observations, exact decimals and explicit unavailable conversions. See FEATURE.CURRENCY.LOGIC for direct lookup, settlement rounding, posting and valuation behavior.
- M05-D02 uses weighted-average cost and atomic investment cash effects. Recognize purchase charges in cost and deduct selling charges from proceeds. Separate realized and unrealized gains from ordinary activity. See FEATURE.INVESTMENTS.CALCULATIONS.

Approved in the owner's M05-T02 request (issue #51).

- M05-D03 records borrowed liabilities and lent receivables with signed account postings. Interest is manual. Principal changes the outstanding balance, while interest is ordinary expense or income. A single settlement may include both. Use versioned voids for corrections. See FEATURE.DEBTS.LOGIC.
- M05-D04 consolidates signed posted accounts, open holdings at market and outstanding principal in the reporting currency. Show incomplete valuations when a required price or direct rate is absent. Preserve movement-date reporting for period totals. See CORE.FINANCE and FEATURE.DASHBOARD.OVERVIEW.
<!-- END_SECTION: DECISION.M05 -->

<!-- SECTION: DECISION.M06 -->
# M06 - Recurring transactions and financial reminders

Keywords: M06-T01, M06-T02, M06-D01, M06-D02, M06-D03, M06-D04, M06-D05, schedule, posting, reminder, notification, catch-up
Dependencies: DECISION.M03, DECISION.M05, CORE.DATES

Approved in the owner's M06-T01 request (issue #53).

- M06-D01 separates recurring income, expenses and transfers from their generated M03 events. Use owner-local scheduled days, a durable cursor, anchored calendar intervals, bounded chronological recovery, a unique occurrence key and atomic generation. Default to pending review. Automatic posting is explicit and must observe available funds, ownership, currency and existing financial checks. Preserve a recoverable entry on posting failure. Schedule edits and completion preserve generated history.
- M06-D02 provides in-app payment, debt, savings deadline and monthly budget reminders. Reuse the approved financial calculations. Keep date and utilization options per owner, deduplicate occurrences and preserve read and dismissal state. Reminder actions are informational. Delivery and verification details are in FEATURE.AUTOMATION.RECURRENCE.

Approved for M06-T02 (#55). The owner explicitly retained D7 and accelerated M07-T01.

- M06-D03 uses a UTF-8 header template, duplicate review and atomic selected income and expense posting. Reuse filtered history and report snapshots for CSV downloads. See FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT.
- M06-D04 restores a versioned financial snapshot into an empty workspace after preview and explicit confirmation. Bind ownership to the current authenticated identity. Only pristine starter categories and saved preferences can be replaced. Remap all relationships and verify historical effects before commit. See FEATURE.DATA_MANAGEMENT.BACKUP_SYNC.
- M06-D05 reuses the M07-T01 single Vue and Java 21 image from PR #57. The owner reports an existing Render deployment with Neon PostgreSQL in Singapore. Continue the direct TLS connection, Flyway migrations, private judge login, manual release workflow and existing health and SPA routes. Production Google verification remains deferred.
<!-- END_SECTION: DECISION.M06 -->
