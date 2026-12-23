<!-- SECTION: CORE.PROJECT -->
# Project objectives and scope

Keywords: product, scope, competition, priorities, overview

Finventory is a responsive-web-first personal finance application for a hobby competition. Requested capabilities include accounts, income and expenses, transfers, budgets, financial goals, investments, debts, multi-currency reporting, analytics, Google authentication, synchronization, backup, import/export and automation.

Prioritize a working seven-day MVP, accurate calculations, polished responsive screens, usable insights, reproducible synthetic demo data, maintainable code and free-tier/open-source dependencies. Deliver incrementally by module with owner-reviewed Stitch references for UI work. PWA installation is conditional on time. Android and Electron remain deferred requirements.

The owner accepted D1–D10 in Stage 3 (DECISIONS.md). Structural conventions and the initial scaffold and GitHub workflow are complete. Business features remain unimplemented. CORE.RELEASE_SCOPE and PROGRESS.ORDER define the approved delivery priorities. Mandatory privacy and minimization apply throughout (DECISION.PRIVACY).
<!-- END_SECTION: CORE.PROJECT -->

<!-- SECTION: CORE.STACK -->
# Technology stack and constraints

Keywords: stack, Java, Spring Boot, PostgreSQL, Vue, TypeScript, Bootstrap, platforms

Requested backend technologies are Java, Spring Boot, Spring MVC, Spring Data JPA, Spring Security, PostgreSQL, Flyway and REST APIs. Java 21 is the proposed initial runtime.

Requested frontend technologies are Vue 3, TypeScript, Vite, Bootstrap 5, SCSS, Pinia, Vue Router, Lucide icons and Apache ECharts. Use Google Stitch designs as visual references for the Vue implementation. Use one responsive web codebase, with conditional PWA installation and deferred Capacitor for Android and Electron for desktop. Package the Vue production build and Spring Boot application into one Docker application container.

Keep the architecture a simple layered monolith. Avoid microservices, Kubernetes, event sourcing, CQRS, hexagonal architecture, message brokers, unnecessary caching infrastructure, separate platform-specific frontend applications and excessive abstractions or design patterns without demonstrated need. Use additional infrastructure only for a genuine requirement.
<!-- END_SECTION: CORE.STACK -->

<!-- SECTION: CORE.RELEASE_SCOPE -->
# Approved release priorities

Keywords: MVP, core, follow-on, optional, release, deadline

The approved competition target is a working MVP within seven days (DECISION.RELEASE_SCOPE, PROGRESS.ORDER).

- P0: Google authentication, preferences, accounts, categories, transactions, transfers, upcoming transactions, dashboard, basic analytics, budgets, goals and responsive themes.
- P1: Investments, debts, multi-currency reporting, recurrence, reminders, CSV import/export and manual backup/restore.
- Conditional: PWA installation if time permits.
- Deferred: Android and Electron, extended transaction and budget operations, advanced investment reports, dashboard customization, extended analytics, automatic FX, Google Sheets/Drive, biometric locking, OS reminders, Android App Links, offline synchronization and additional language translations. External market-data integration remains optional. Preserve remaining requirements in feature specifications.

Prioritize completed P0 workflows if time is constrained and protect Day 7 for release preparation. Exact calendar deadline and judging requirements are not established here.
<!-- END_SECTION: CORE.RELEASE_SCOPE -->
