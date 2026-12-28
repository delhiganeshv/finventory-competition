<!-- SECTION: PROGRESS.CURRENT -->
# Current status and next priorities

Keywords: status, completed, pending, planning, progress, limitations

Completed before Stage 3: requirements review, planning proposals, screen inventory and Stitch master prompt, knowledge-base migration and selective retrieval, structural monorepo setup with layered backend and feature-based Vue frontend entry files and build configuration.

The previous backend Maven Wrapper build and context-start test passed with Java 25 targeting release 21. The frontend TypeScript check and Vite production build passed. Previous knowledge validation and tests passed (58 sections, 11 tests).

Version control: baseline 0bf4dad, workflow commit b4a8bb4 and merge b49e157 are on fetched origin/main. PR #2 merged on 2026-12-23 at 03:54:10 UTC, and issue #1 closed. GitHub reported successful backend, frontend, knowledge and GitGuardian checks for PR #2. The owner-approved public competition repository has main protection and required CI checks. See WORKFLOW.GIT and DECISION.VERSION_CONTROL.

Stage 3: the owner accepted D1–D10 and the seven-day roadmap. Documentation PR #4 merged on 2026-12-23 at 13:12:38 UTC (fb31df1).

M01-T01 (issue #5): local PostgreSQL Compose, environment-based datasource, JPA schema validation, Flyway discovery and disposable database integration test merged in PR #6 (`048bc8a`). PostgreSQL 17.12 startup, packaged backend connection, Flyway initialization, persistence across restart and container recreation, and the Testcontainers integration test were verified locally. Frontend build and knowledge checks passed. Business migrations will accompany their respective modules.

M01-T02 (issue #7): REST API conventions, Bean Validation, shared Problem Details exception handling and development-only code-first OpenAPI merged in PR #8 (`a8834f7`). Local verification passed all 10 backend tests, including generated OpenAPI and disabled default-profile endpoints, the frontend build and 59 knowledge sections with 11 utility tests. Financial routes and owner-scoped resource enforcement follow in their respective modules.

M01-T03: user identity, PostgreSQL users migration, Google OIDC configuration, profile-gated local authentication, sessions, CSRF and standardized API security errors implemented on `feature/m01-t03-user-identity-authentication`, merged in PR #10 (3d2dc2a). Separate local development passwords are supplied through an ignored configuration file and tests generate ephemeral values. Actual Google Sign-In and production deployment verification remain pending for M07.

M01-T04 (issue #11): reviewed Stitch archive preserved outside frontend sources, Bootstrap and SCSS theme/radius tokens, bundled fonts, appearance controller, runtime accents, Lucide, shared Vue patterns and Intl formatters merged in PR #12 (fba0aea). Frontend tests and the test-only responsive fixture cover the foundation.

M01-T05 (issue #13): responsive layouts, HTML5 history routing, navigation registry, login, Pinia session restoration/logout/expiry, centralized fetch and profile-aware sign-in method merged in PR #14. Local development authentication and responsive shell verification are recorded in the separate competition evidence pack. Financial widgets and actual Google Sign-In remain deferred.

M01-T06 (issue #15): owner-scoped PostgreSQL preferences, transactional onboarding, protected routing, theme synchronization and responsive regional/profile settings merged in PR #16 (`54f13bc`). Verification and captures are in TASK-012 of the external competition evidence pack.

M01-T07: integrated foundation verification passed on `54f13bc`. A fresh Compose PostgreSQL database applied Flyway V1 and V2 and passed Hibernate validation. Spring Boot and Vite ran independently. All 23 backend tests, 20 frontend tests and the type-checked frontend build passed.

Both demo identities completed onboarding independently. Their preferences survived sign-out, application restart and database restart. Protected reads returned 401 when signed out. Missing or invalid CSRF tokens returned 403 and left stored preferences intact. Automated checks covered production authentication restrictions and development-only OpenAPI. Google Sign-In and public deployment remain scheduled for M07.

Chromium checks at 390, 768 and 1440 CSS pixels covered sign-in, onboarding, Dashboard and Settings, keyboard focus, scrolling, navigation, direct access, refresh and light, dark and system themes. Offline saves retained the draft for retry. After idle expiry the next save returned 401 and redirected to sign-in. See TASK-013 in the external competition evidence pack.

M01-T07 merged in PR #18 (`134533c`). M01-T01 through M01-T07 are complete. The owner approved M02-D01 through M02-D06 (DECISION.M02) and the task sequence in PROGRESS.ORDER. The M02 handoff merged in PR #20 (`455b1f0`).

M02-T01 (issue #21) merged in PR #22 at ae3c06a. V3 and V4, JPA mappings and posted positions are available on main.

M02-T02 (issue #23) merged in PR #24 at 5ff590f.

M02-T03 (issue #25) merged in PR #26 at 462fdf0. See FEATURE.CATEGORIES.OVERVIEW and TASK-017.

M02-T04 (issue #29, feature/m02-t04-income-expense-management) merged in PR #30 and implements posted income and expenses, atomic effects, idempotent retries, history, details and the protected transaction UI. See FEATURE.TRANSACTIONS.OVERVIEW, ARCH.API and TASK-019 in the external evidence pack.

M02-T05 (issue #31, TASK-020) ran against the integration of PRs #22, #24, #26 and #30. The synthetic INR case returned bank 38,500, cash 1,500 and card −5,000 across account details, API and PostgreSQL. The 9,000 signed opening plus 30,000 income less 4,000 expenses gave a 35,000 position and 26,000 ordinary net flow. Seven posted events each had one effect. Restarting PostgreSQL and the packaged app preserved these records. ARCH.TESTING describes the repeatable checks.

Local verification passed 54 Maven tests, 33 frontend tests, the type check and production build, 60 knowledge sections and 11 utility tests. Backend, frontend, knowledge and GitGuardian checks passed on the verification changes in PR #32. The owner approved PR #32 and GitHub merged it at 9d35c89, closing issue #31 and M02.

M03-T01 (issue #33, TASK-021) merged in PR #34 at 2804772 and implements M03-D01 and M03-D02. One atomic write posts paired effects. Consolidated history counts the event once and retries include the ordered pair. See DECISION.M03 and FEATURE.TRANSACTIONS.LOGIC.

M03-T02 (issue #35, TASK-022) merged in PR #36 at 9e2d6e4. V7, lifecycle actions, unposted edits, overdue indicators and account projections implement M03-D03 through M03-D05.

M03-T03 (issue #37, TASK-023) merged in PR #38 at 619c620. Versioned edits implement M03-D06.

M03-T04 (issue #39, TASK-024) merged in PR #40. V8, confirmed voids and linked refunds support exact balance reversals and refund limits.

M03-T05 and M03-T06 (issue #41, TASK-025) merged in PR #42 at 5bf036e. V9, duplication, tags and filtered history implement M03-D09, D10 and D12. M03-D11 defers transaction suggestions.

M03-T07, M03-T08 and M03-T09 (issue #43, TASK-026) merged in PR #44 at bb4c72b. M03-D13 through D15 cover exact posted aggregation, the responsive dashboard and integrated reconciliation. The INR lifecycle reached 24,500 net worth and 6,500 Net Income. An upcoming expense reduced the savings projection from 23,500 to 22,000 until cancellation. See FEATURE.DASHBOARD.OVERVIEW and ARCH.TESTING.

M04-T01 (issue #45, TASK-027) merged in PR #46 at 8c8f136. Flyway V10, monthly budget management and virtual goal history implement DECISION.M04. See FEATURE.BUDGETS.LOGIC and FEATURE.GOALS.LOGIC.

M04-T02 (issue #47, TASK-028) merged in PR #48 at 5cccace. Posted income of INR 10,000 less 4,000 in purchases plus a 500 refund gave 6,500 net cash flow. January utilization was 4,000 and February expenses were negative 500. See FEATURE.REPORTS.OVERVIEW and ARCH.TESTING.

M05-T01 (issue #49, TASK-029) implements DECISION.M05 on feature/m05-t01-currency-investments. Flyway V11 adds dated rates, preserved conversion details and manual investment tracking. Verification passed 96 Maven tests, 61 Vitest tests, the frontend production build, 63 knowledge sections and 11 context tests. Reporting and ledger checks use synthetic PostgreSQL fixtures. Merged via PR #50 at 07fc65a. Issue #49 closed.

M05-T02 (issue #51, TASK-030) implements M05-D03 and M05-D04 on feature/m05-t02-debt-integration. Flyway V12, Debts, interest-aware reporting and consolidated valuation complete M05 implementation. PostgreSQL fixtures reconcile cash, debt principal, card balances, investment values, budgets and flows. See FEATURE.DEBTS.LOGIC and FEATURE.DASHBOARD.OVERVIEW. Local verification passed 103 Maven tests, 62 Vitest tests, the production Vue build, 63 knowledge sections and 11 context tests. Merged in PR #52 at 7aade64. Issue #51 closed.

M06-T01 (issue #53, TASK-031) implements M06-D01 and M06-D02 on feature/m06-t01-recurring-transactions-reminders. Flyway V13, scheduled payments, review and automatic posting, history and in-app reminders are implemented. See FEATURE.AUTOMATION.RECURRENCE. Local verification passed 111 Maven tests, 63 Vitest tests, the Vue production build, 64 knowledge sections and 11 context tests. Chrome checks covered the scheduler, lifecycle and notifications on synthetic accounts. PR #54 merged into main at 84c794a and closed #53.

M07-T01 (issue #56) advances production Docker packaging from #55. The Java 21 image bundles Vue, supports ARM64 and uses direct Neon PostgreSQL with verified TLS. See DEPLOYMENT.md and FEATURE.AUTHENTICATION.OVERVIEW. Java 21 verification passed 112 tests. Vitest passed 66 tests. Local AMD64 and emulated ARM64 checks covered PostgreSQL 17 TLS, Flyway V1 through V13, health, SPA refreshes and protected endpoints. Production Google sign-in is hidden temporarily. Public access covers the web shell, assets and authentication status/CSRF. Financial APIs still require an authenticated owner. Cloud deployment, Neon verification and actual Google sign-in remain pending.

M07-T01 amendment (#56, PR #57). OCI Ampere provisioning failed because of host capacity according to the owner. Activated the approved Render Web Service fallback on Free in Singapore, retaining Neon PostgreSQL 17, Flyway and single-image delivery. The owner confirmed a Singapore Neon project exists. Hosted connectivity still requires verification. Google is deferred. Private competition sign-in uses one isolated synthetic judge owner. Local verification passed 113 Java tests, 67 frontend tests and both image builds. At 512 MiB and 0.1 CPU, the AMD64 image reached healthy status, served judge HTTPS requests and reconciled an exact synthetic balance. Measured peak was about 363 MiB. The operator still needs to set Render secrets, verify the direct Neon connection and perform the public HTTPS and judge checks. Owner review and merge remain pending.

Remaining M06-T02 (#55) CSV import and export, report export and versioned JSON backup and restore are deferred and incomplete. Restore conflicts and the judging timeline remain open.
A public read-only Try Finventory view now presents fictional data in the browser. It is enabled by the VITE_PUBLIC_DEMO Docker build argument and can be disabled by setting it to false and rebuilding. Private judge sign-in remains available.

<!-- END_SECTION: PROGRESS.CURRENT -->

<!-- SECTION: PROGRESS.ORDER -->
# Approved seven-day implementation roadmap

Keywords: roadmap, phases, acceptance, implementation, module

M01 is complete. For subsequent milestones, confirm remaining contracts, review applicable Stitch references, implement and verify backend/frontend behavior, and reconcile financial effects before advancing.

| Day | Milestone | Planned work and acceptance gate |
| --- | --- | --- |
| 1 | M01 | Local PostgreSQL through Docker Compose, Flyway foundation, owner-scoped security and isolated development identity, API conventions, Stitch design review, preferences and responsive application shell. Verify local startup, ownership, fail-closed production configuration and theme/navigation states. |
| 2 | M02 | Accounts, categories, opening balances, income and expenses. Verify posted signed effects, exact decimal arithmetic and archive/history behavior. |
| 3 | M03 | Transfers, pending transactions, editing, refunds, filters and dashboard. Verify atomic edits, voids, duplicate posting prevention, balance and cash-flow reconciliation. |
| 4 | M04 | Budgets, financial goals and basic reports. Verify eligible spending/refunds, contributions and aggregate reconciliation. |
| 5 | M05 | Investments, debts and manual FX (P1). Verify weighted-average cost, fees, holdings, principal, historical rates and missing conversions. |
| 6 | M06 | Import/export, backup/restore, recurrence and reminders (P1), plus production Docker verification. Verify import preview/confirmation, atomic owner-assigned restore, occurrence uniqueness and single-container build including ARM64 compatibility. |
| 7 | M07 | Integration testing, cloud provisioning, deployment, actual OAuth verification and competition evidence submission. Verify production HTTPS, sessions/CSRF, user isolation, release demo and deployment on the selected host. |

Protect Day 7 for release preparation. If constrained, complete and verify P0 before optional P1 work. PWA installation is conditional on remaining time. Android, Electron and other deferred requirements remain in the feature knowledge.

## M02 implementation sequence

M02-T01 through M02-T05 merged. See PROGRESS.CURRENT and DESIGN.REVIEW.

| Task | Scope | Verification focus |
| --- | --- | --- |
| M02-T01 | Financial schema, domain models and transaction effects | Migrate from V2 and on a fresh database. Check ownership, precision, effect uniqueness and grouped balances. |
| M02-T02 | Account management and opening balances, backend and frontend | Check optional onboarding, atomic opening, signed positions, retries, corrections, archive and restore. |
| M02-T03 | Default and custom category management, backend and frontend | Check existing and new users, repeated initialization, hierarchy, uniqueness, archive rules and historical classification. |
| M02-T04 | Basic income and expense workflows, backend and frontend | Check posting, date boundaries, category compatibility, history pagination and simultaneous posting and archival. |
| M02-T05 | Integrated financial verification and milestone closure | Reconcile posted effects by currency including archived positions. Test owner isolation, rollback, concurrent retries, stale edits and responsive states before closure. |

## M03 implementation sequence

M03-T01 covers account transfers and card repayments. Verify that both effects reconcile, ordinary income and expenses stay unchanged, and each operation appears once per relevant history.

M03-T02 follows M03-T01 and covers lifecycle transitions, expected and actual dates, projections, posting, cancellation and concurrent requests.

M03-T03 extends that lifecycle with atomic edits. Verify signed replacements, metadata-only changes, account reassignment, rollback and competing writers. M03-T04 covers voiding and linked refunds. Verify paired reversals, refunds across periods, rollback and competing requests.

M03-T05 covers duplication and tags. Check cancellation, independent posting, eligibility, owner isolation and association changes without financial effects. M03-T06 covers searchable history. Check distinct counts, simultaneous filters, both account legs, retained statuses, stable ordering and pagination. Defer suggestions to post-competition work.

M03-T07 aggregates signed positions and posted reporting activity. M03-T08 exposes the consolidated API and responsive widgets. M03-T09 reconciles each mutation and reruns the financial regression suites.

## M05 implementation sequence

M05-T01 covers manual currency conversion, cross-currency account transfers and manual investments. M05-T02 implements debts and final reconciliation. See DECISION.M05.

## M06 implementation sequence

M06-T01 delivered recurrence and reminders. The owner accelerated M07-T01 before M06-T02. Only deployment packaging moved forward. CSV import and export, report export and versioned JSON backup and restore remain deferred under M06-T02. Owner-managed cloud setup and hosted verification follow local release preparation.
<!-- END_SECTION: PROGRESS.ORDER -->

<!-- SECTION: PROGRESS.DEMO -->
# Competition demo verification

Keywords: demo, acceptance, verification, sample data

Use reproducible synthetic financial data covering income, ordinary spending, pending payments, transfers, credit card purchases/repayments, a budget warning and savings contributions. If P1 ships, include an investment trade, partial debt repayment and manual FX. Check dashboard and report totals against underlying records and use a second user to verify isolation. Demonstrate responsive web flows at desktop and mobile sizes, private production judge sign-in and successful deployment under the M07 amendment. Include PWA installation only if delivered. Do not use personal financial data or sensitive identifiers in demonstrations or evidence (DECISION.PRIVACY).
<!-- END_SECTION: PROGRESS.DEMO -->
