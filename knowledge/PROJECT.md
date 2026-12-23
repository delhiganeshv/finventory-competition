<!-- SECTION: CORE.PROJECT -->
# Project objectives and scope

Keywords: product, scope, competition, priorities, overview

Finventory is a cross-platform personal finance application for a hobby competition. Its requested capabilities include accounts, income and expenses, transfers, budgets, financial goals, investments, debts, multi-currency reporting, analytics, Google authentication, synchronization, backup, import/export and automation.

Prioritize a working end-to-end application, visually polished responsive screens, accurate calculations, usable insights, smooth demonstrations, maintainable code, easy local setup, realistic sample data and free-tier/open-source dependencies. Deliver incrementally by module. Web and Android are the platform priorities, with desktop through Electron and a single shared frontend.

The original project requirements establish scope. Structural and development conventions are approved under DECISION.APPLICATION_STRUCTURE. Detailed delivery priorities and remaining technical defaults are planning proposals awaiting approval (see DECISION.RELEASE_SCOPE and the other decision records). The backend and frontend foundations are scaffolded. Business features are currently unimplemented. Feature files preserve planned requirements and scope-specific proposed priorities.
<!-- END_SECTION: CORE.PROJECT -->

<!-- SECTION: CORE.STACK -->
# Technology stack and constraints

Keywords: stack, Java, Spring Boot, PostgreSQL, Vue, TypeScript, Bootstrap, platforms

Requested backend technologies are Java, Spring Boot, Spring MVC, Spring Data JPA, Spring Security, PostgreSQL, Flyway and REST APIs. Java 21 is the proposed initial runtime.

Requested frontend technologies are Vue 3, TypeScript, Vite, Bootstrap 5, SCSS, Pinia, Vue Router, Lucide icons and Apache ECharts. Use Google Stitch designs as visual references for the Vue implementation. Use one codebase with responsive web/PWA, Capacitor for Android and Electron for desktop.

Keep the architecture a simple layered monolith. Avoid microservices, Kubernetes, event sourcing, CQRS, hexagonal architecture, message brokers, unnecessary caching infrastructure, separate platform-specific frontend applications and excessive abstractions or design patterns without demonstrated need. Use additional infrastructure only for a genuine requirement.
<!-- END_SECTION: CORE.STACK -->

<!-- SECTION: CORE.RELEASE_SCOPE -->
# Proposed release priorities

Keywords: MVP, core, follow-on, optional, release, deadline

The proposed competition core delivers Google sign-in, preferences and themes, accounts, categories, transactions, dashboard, basic reports, budgets, goals, manual investments, debts, manual FX, CSV import/export, manual backup/restore, basic recurrence, in-app alerts, web/PWA and Android. Feature files contain the detailed priority boundaries.

Requested follow-on capabilities include extended transaction and budget operations, advanced investment reports, dashboard customization, extended analytics, automatic FX, Google Sheets/Drive, biometric locking, OS reminders, Android App Links and Electron packaging. These remain requested functionality and their scheduling depends on competition needs.

External market data integration and full offline synchronization are explicitly optional. Offline PWA app-shell support is proposed for the initial release, with financial writes requiring backend connectivity. Competition deadline and mandatory demo features are unresolved.
<!-- END_SECTION: CORE.RELEASE_SCOPE -->
