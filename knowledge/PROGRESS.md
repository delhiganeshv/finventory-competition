<!-- SECTION: PROGRESS.CURRENT -->
# Current status and next priorities

Keywords: status, completed, pending, planning, progress, limitations

Completed: initial requirements review, planning proposals, screen inventory and Stitch master prompt, knowledge-base migration and selective context tooling, and structural monorepo setup with layered backend and shared Vue frontend entry files and build configuration.

The backend Maven Wrapper build and context-start test passed with Java 25 and release target 21. The frontend TypeScript check and Vite production build passed. The knowledge utility test suite and structure validation passed.

Structural conventions are approved. Business modules remain unimplemented. All feature files describe planned requirements and proposed behavior. Remaining planning decisions and design generation/review are pending. Upcoming priority is approval of the remaining decisions and review of initial Stitch designs, followed by the database, authentication and application navigation foundation.

Open items include competition deadline, real Google credentials, hosting, supported currencies, localization and Android test device. See DECISIONS.md.

Version control: the separate competition GitHub repository has the original scaffold baseline on `main`, and the owner explicitly approved public visibility to enable GitHub Free protection. Git workflow, PR template and CI are prepared on a maintenance branch for the owner's review. Branch protection configuration, actual CI outcomes and merge status are tracked by the associated pull request and competition evidence records.
<!-- END_SECTION: PROGRESS.CURRENT -->

<!-- SECTION: PROGRESS.ORDER -->
# Proposed module implementation order

Keywords: roadmap, phases, acceptance, implementation, module

Each phase includes business-rule confirmation, data/API contracts, relevant Stitch prompts and design review, backend implementation, frontend implementation, integration testing and fix-up before the next phase begins.

| Phase | Module and dependencies | Acceptance gate |
| --- | --- | --- |
| 0 | Planning and design approval | Approve the major decisions in DECISIONS.md, review the initial ten Stitch designs, confirm competition constraints and establish design tokens. |
| 1 | Foundation, identity, user preferences and navigation | Backend and Vue app run locally, Flyway works, Google authentication and user isolation pass, theme/layout routes render with real empty/loading states. |
| 2 | Accounts, categories and currency groundwork | Owner-scoped accounts and categories create/edit/archive correctly, opening positions and currency preferences persist. |
| 3 | Transaction engine and account transfers | Posted, pending and transfer transactions reconcile with account positions, filters and editing work, refunds and status transitions are consistent, concurrent/retried writes are safe. |
| 4 | Dashboard and basic analytics | Balance, net worth, cash flow, category breakdown, recent activity and filters reconcile with transaction data. Start dashboard widgets for later module metrics. |
| 5 | Budgets | Limit rules, recurring monthly and custom-length one-time periods, spending associations and utilization warnings reconcile with posted expense/refund data. |
| 6 | Goals | Manual and linked contributions, progress, adjustments and history work with no duplicate account effects. |
| 7 | Debts and investments | Principal settlements, trade events, holdings, manual prices and allocation integrate with account positions and net-worth calculations. Develop debt then investments with independent module gates. |
| 8 | Currency completion and reports | Historical and present FX reporting, account/date filters, expanded financial insights and dashboard totals reconcile with source modules. |
| 9 | Recurrence and reminders | Scheduled occurrences and in-app alerts are generated once, pending items can post, upcoming widgets reconcile and subscription-related records are represented. |
| 10 | Import, export and backup | CSV mapping/preview/duplicate handling, export and manual backup/restore are tested, ownership checks and validation protect imported data. |
| 11 | PWA and Android competition release | Shared responsive layouts, PWA installation/app shell, Android native sign-in, safe areas, connectivity feedback and an end-to-end demo are verified. Start platform compatibility checks during the foundation and repeat during each module. |
| 12 | Requested follow-on capabilities | Extended budget and transaction operations, advanced investment analytics, Sheets/Drive, biometric lock, notifications, deep links, customizable widgets and Electron. Order these according to the approved competition schedule. |
<!-- END_SECTION: PROGRESS.ORDER -->

<!-- SECTION: PROGRESS.DEMO -->
# Competition demo verification

Keywords: demo, acceptance, verification, sample data

Use a reproducible financial scenario covering income, ordinary spending, pending payments, account transfers, credit card purchases/repayments, a budget warning, savings contributions, an investment trade and a partial debt repayment. Check each dashboard and report against the underlying amounts and use a second user to verify isolation. Demonstrate responsive web and Android flows with the same account data.
<!-- END_SECTION: PROGRESS.DEMO -->
