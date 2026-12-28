<!-- SECTION: ARCH.OVERVIEW -->
# Application architecture

Keywords: architecture, monolith, API, database, integration
Dependencies: CORE.STACK

The approved structure is a simple layered Spring Boot monolith and PostgreSQL database plus one feature-based Vue frontend. The server owns validation and authoritative financial calculations. Client applications use the shared REST API. Production uses same-origin web deployment, serving the Vue production build and Spring Boot application in one Docker application container. Use Render Free Singapore and existing Neon PostgreSQL 17 for the competition after OCI Ampere capacity failure. Keep the image architecture selectable for AMD64 and ARM64. Cloud provisioning and actual deployment/OAuth verification occur in M07. Deferred Android and Electron clients will use the same HTTPS API with explicitly permitted origins and focused platform utilities.

The project is a monorepo with independently buildable backend and frontend. Its root structure is:

```text
Finventory/
├── backend/
├── frontend/
├── knowledge/
├── scripts/
├── AGENTS.md
├── README.md
├── .gitignore
└── .env.example
```

The detailed trees below are incremental conventions. Create directories and classes when needed by an actual responsibility. Avoid empty packages, placeholder classes, unnecessary frameworks, microservices, hexagonal architecture and CQRS. The structural setup is approved. Stage 3 decisions are accepted. Implement modules incrementally after the documentation review and applicable Stitch design review.
<!-- END_SECTION: ARCH.OVERVIEW -->

<!-- SECTION: ARCH.BACKEND -->
# Backend conventions and project layout

Keywords: backend, Java, Spring, service, controller, repository, DTO, configuration
Dependencies: ARCH.OVERVIEW

Use a package-by-layer structure under `backend/src/main/java/com/personalfinance/`. Technical layers start flat, with meaningful business-specific class names. The target package layout is:

```text
com/personalfinance/
├── PersonalFinanceApplication.java
├── config/
├── controller/
├── service/
├── repository/
├── model/
├── pojo/
│   ├── request/
│   ├── response/
│   └── common/
├── enums/
├── security/
├── exception/
├── util/
└── scheduler/
```

| Package | Responsibility |
| --- | --- |
| controller | REST endpoints, HTTP handling and request validation |
| service | Business rules, financial calculations, workflow coordination and transaction management |
| repository | Spring Data JPA persistence |
| model | Persistent domain entities and relationships |
| pojo | Request, response and other non-persistent objects |
| enums | Shared enumeration types |
| config | Application and framework configuration |
| security | Authentication, authorization and security components |
| exception | Custom exceptions and centralized exception handling |
| util | Stateless genuinely reusable helpers |
| scheduler | Scheduled jobs, reminders and recurring transactions |

Use constructor-based dependency injection. Keep controllers focused on HTTP handling and Bean Validation, business logic in services or appropriate domain models, and repositories focused on persistence. Define API contracts with request/response POJOs, using Java records for immutable objects where appropriate. Keep JPA entities internal to the backend. Use centralized exception handling, Spring transactions for related writes, BigDecimal for money and Flyway for schema changes.

Avoid unnecessary service interfaces/implementation pairs, generic base controllers/services/repositories, mapper layers without repetitive or complex mapping, business logic in utilities/controllers, and circular service dependencies. Introduce feature-specific subpackages inside a technical layer only when it grows enough to benefit. For example, keep `service/TransactionService.java` and `service/BudgetService.java` alongside a later `service/investment/` containing investment, portfolio and return services.

The foundation contains `backend/pom.xml`, `PersonalFinanceApplication.java`, environment and profile configuration, Flyway setup, REST exception handling in `exception/`, the shared field validation error record in `pojo/common/`, OpenAPI and security configuration in `config/`, identity services/repository/model, security components, user/auth controllers and response records. Add remaining technical packages only with actual implementation. Feature-specific rules and implementation references belong in `knowledge/features/`.
<!-- END_SECTION: ARCH.BACKEND -->

<!-- SECTION: ARCH.DATABASE -->
# Database and persistence

Keywords: PostgreSQL, Flyway, migrations, JPA, data model, persistence
Dependencies: CORE.FINANCE, CORE.VALIDATION

PostgreSQL is the shared persistent store. Use Flyway exclusively for schema changes, with migrations in `backend/src/main/resources/db/migration/`. Persistent entities belong in `com.personalfinance.model`, database interaction in `com.personalfinance.repository`, and related transactional business operations in `com.personalfinance.service`. Use Spring Data JPA and BigDecimal/NUMERIC as specified in CORE.FINANCE. Keep JPA entities out of API responses.

The approved incremental financial model includes owner-scoped users, preferences, accounts and categories, transaction events and account effects, budget rules, goal contributions, investments/trades/prices, debts/settlements, recurrence schedules/occurrences, FX observations and import/sync metadata. Feature sections contain domain details. Introduce entities, constraints, indexes and migrations incrementally with the modules. Build transaction events and signed account effects as the financial foundation. Apply only posted effects, prevent duplicate posting and perform edits/voids atomically.

M01-T01 introduces Spring Data JPA, PostgreSQL JDBC, Flyway with PostgreSQL support and Hibernate schema validation. The Flyway migration directory is reserved for versioned migrations accompanying the relevant business modules. M01-T03 introduces `V1__create_users.sql`, with a unique provider/subject identity, minimal profile fields and UTC timestamps. The transactional native upsert handles concurrent provisioning without duplicate users. M01-T06 adds V2__create_user_preferences.sql, keyed by the users foreign key. The migration backfills existing identities and transactional login provisioning inserts missing defaults while retaining prior settings. Local development uses SPRING_DATASOURCE_URL. Production builds the direct JDBC URL from NEON_HOST and NEON_DATABASE with verify-full and the Java trust store. Flyway and Hikari use the same direct endpoint and SPRING_DATASOURCE_USERNAME and SPRING_DATASOURCE_PASSWORD. The application initializes the JVM default timezone to UTC before connecting to PostgreSQL, avoiding host-specific timezone aliases in JDBC. Use explicit user timezones for business dates and period calculations per CORE.DATES.

**M02-T01 (M02-D01 and M02-D05).** Flyway applies `V3__create_accounts_and_categories.sql` and `V4__create_transaction_events_and_account_effects.sql` in `backend/src/main/resources/db/migration/`. The corresponding JPA classes in `com.personalfinance.model` are `Account`, `Category`, `TransactionEvent` and `AccountEffect`. Their Spring Data repositories in `com.personalfinance.repository` scope reads by user. Accounts, categories and events carry optimistic versions and UTC audit timestamps. Accounts and events each enforce a unique operation UUID per owner. Database triggers preserve the original owner, operation ID and request fingerprint. Retry handling follows ARCH.API.

V3 limits optional credit limits to credit cards and enforces case-insensitive category name uniqueness by owner, type and parent, including roots. Composite foreign keys enforce parent and event category ownership and type. V4 initially required positive categorized income/expenses and uncategorized non-negative openings. Effects reference a same-owner event and a same-owner account in its currency. Each event/account pair is unique. Financial foreign keys restrict deletion. History uses owner, descending business date and descending ID. The effect index supports account history and balance queries. See CORE.FINANCE for aggregation.

Creation services must persist request metadata and related financial records in one transaction (ARCH.API). Use the existing Spring/PostgreSQL stack without Redis, distributed locks, a separate idempotency service or event sourcing.

M02-T03 adds V5__initialize_categories.sql. The SQL function initialize_categories atomically claims user_preferences.categories_initialized and inserts the sixteen roots in the same statement. Backfill and transactional provisioning call the same function. V3 uniqueness resolves existing names without changing custom rows. The marker stays internal. CategoryService locks the owner's preferences before checking hierarchy changes, then locks the edited category and compares its version. The V3 index arbitrates competing names.

M03-T01 uses Flyway V6 to extend the event kind and classification checks for positive, uncategorized transfers and card repayments. The existing owner-scoped foreign keys, effect uniqueness and balance queries continue to apply.
M03-T02 uses Flyway V7 to separate expected_date and transaction_date. It maps reserved SCHEDULED to UPCOMING and moves unposted dates to expected_date. It preserves posted dates and every signed effect. Date checks enforce actual dates for posted and voided rows and expected dates for upcoming rows. See FEATURE.TRANSACTIONS.LOGIC.

M03-T04 Flyway V8 adds REFUND, an owner-scoped original_expense_id foreign key and a partial index for posted refunds. The generated category_type maps refunds to EXPENSE for the existing typed category constraint. Existing events keep their signed rows. The expense lock protects the cumulative limit in FEATURE.TRANSACTIONS.LOGIC.


M03-T05 Flyway V9 adds tags and transaction_tags with composite owner foreign keys. The association primary key prevents duplicate links. Deleting a tag cascades only to its links. A unique index on owner and lower(name) resolves concurrent name collisions. M03-T06 indexes reverse tag lookups, amount and creation ordering. The query binds values and selects ordering from fixed columns.

M04-T01 Flyway V10 adds budgets, savings_goals and goal_entries. PostgreSQL UNIQUE NULLS NOT DISTINCT enforces one limit per owner, month and nullable category. Composite foreign keys constrain category ownership and expense type and preserve entry ownership. NUMERIC(19,4) holds positive inputs. A goal row lock serializes changes, including append-only allocations. Balances and usage are derived. The history index orders by owner, goal, date and ID.

M05-T01 introduces Flyway V11 with owner-scoped dated exchange rates, assets, investment prices, optional event conversion snapshots and linked trade fields. Each asset trade uses the ledger's existing UUID, optimistic version and signed account effect. Portfolio reads use a repeatable-read snapshot. See DECISION.M05.

M05-T02 adds Flyway V12. Debts store owner, immutable direction, currency, original principal and start date, plus versioned display metadata and due date. Linked transactions retain principal, interest, rounded cash interest and the execution rate. An owner-scoped foreign key and unique origination index preserve identity. The generated category type enforces the appropriate income or expense category. Use the posted history under a row lock for settlement limits.

M06-T01 adds Flyway V13. recurring_rules stores the local anchor, next and last dates, owner, operation identity, version and posting preference. Owner-qualified foreign keys guard both accounts, currency and category. transaction_events retains the immutable schedule and rule pair. A unique occurrence constraint and row-locked cursor prevent duplicate effects. Preferences hold reminder settings and the last scan timestamp. notifications has an owner-scoped period/occurrence key and a partial inbox index. See FEATURE.AUTOMATION.RECURRENCE.
<!-- END_SECTION: ARCH.DATABASE -->

<!-- SECTION: ARCH.API -->
# REST API conventions

Keywords: REST, endpoints, API, resources, pagination, filtering, errors
Dependencies: CORE.VALIDATION

M01-T02 establishes `/api/v1` as the business API namespace. Use plural resource names, kebab-case paths and camelCase JSON properties. Use standard HTTP methods and meaningful status codes: 200 for successful reads or operations returning a resource, 201 (with Location) for creation, 204 for operations returning no body, and the appropriate error status. Return resource POJOs directly, without a generic success wrapper. Use explicit domain action endpoints such as `POST /api/v1/transactions/{id}/post` and `POST /api/v1/accounts/{id}/archive`. Use ISO 8601 dates (`YYYY-MM-DD`) and date-times with an offset (UTC for system timestamps). Represent monetary amounts as JSON decimal strings, validate their syntax and permitted precision, and convert to BigDecimal for calculations. Keep JPA entities internal.

Resource list endpoints use zero-based `page` (default 0) and `size` (default 20, maximum 100). Each module defines its allowed sort fields and filters, rejects unsupported fields and values with 400, and defines a deterministic default order. Add a unique identifier as the final sorting tie-breaker. Document the list response shape and supported parameters alongside each module. Dashboard and reports return server-calculated aggregates in one original currency per request.

The shared MVC infrastructure integrates Bean Validation and `GlobalExceptionHandler` (`@RestControllerAdvice`) using Spring `ProblemDetail` (RFC 9457, `application/problem+json`). The response includes `title`, `status`, `detail`, `instance` and stable `code`. The problem `type` defaults to `about:blank` when omitted. Validation responses also include `errors`, an array of field/code objects (such as `{"field":"displayName","code":"INVALID_VALUE"}`). Responses use fixed safe details and omit rejected values and internal exception information. Object-level failures may use an empty errors array. The shared exceptions `ResourceNotFoundException` and `BusinessConflictException` represent the following conditions. Use the not-found exception for missing and inaccessible owner-scoped resources alike. Validate ownership in each business module.

| Status | Code | Condition |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Malformed JSON, missing or invalid request parameters |
| 400 | `VALIDATION_FAILED` | Bean Validation failure |
| 401 | `AUTHENTICATION_REQUIRED` | Authentication missing or failed |
| 403 | `ACCESS_DENIED` | Insufficient role or invalid/missing CSRF token |
| 404 | `RESOURCE_NOT_FOUND` | Missing resource or resource inaccessible to current owner |
| 405 | `METHOD_NOT_ALLOWED` | Unsupported HTTP method |
| 406 | `NOT_ACCEPTABLE` | Unsupported requested response format |
| 409 | `BUSINESS_CONFLICT` | Operation conflicts with current business state |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Unsupported request body type |
| 5xx | `INTERNAL_ERROR` | Unexpected server failure |

Other framework client errors use `REQUEST_FAILED` with their HTTP status. Invalid or missing request parameters also receive field entries with `INVALID_VALUE` or `REQUIRED` as applicable. M01-T03 Spring Security authentication, access-denied and CSRF handlers use the same Problem Details contract. Authenticate using Spring Security OAuth2/OIDC and secure server-side sessions with CSRF protection. Enforce owner scope on every financial resource and linked identifier.

Code-first OpenAPI uses springdoc-openapi-starter-webmvc-ui 3.2.1 with Spring Boot 4.1.3. The [springdoc compatibility matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot) confirms 3.2.1 runs on Spring Boot 4.1. API metadata identifies Finventory API version `v1`. The `dev` profile enables `/swagger-ui.html`, `/v3/api-docs` and `/v3/api-docs.yaml`; documentation and UI are disabled by default. The API-only backend disables automatic static resource mappings to prevent direct Swagger WebJar access outside development; springdoc registers its own UI resources in `dev`. The generated definition includes only `/api/v1/**` endpoints. Keep the schema aligned with actual JSON serialization and document non-obvious operations, constraints and applicable problem responses alongside each implemented feature. The authenticated `GET /api/v1/users/me` returns `id`, `displayName` and optional `email`; `GET /api/v1/auth/csrf` is public and returns `headerName` and `token`. M01-T05 adds public `GET /api/v1/auth/method` returning `{"method":"local"}` for the explicit dev profile or `{"method":"google"}` otherwise. The client uses that value to present the appropriate sign-in flow. The centralized fetch client uses relative /api/v1 URLs and same-origin credentials, requests a fresh CSRF header before unsafe methods, supports JSON and form login, handles empty responses, preserves Problem Details, reports network failures, preserves abort signals and notifies the session store of current-session 401 responses. Mutations are never automatically retried. The framework handles `GET /oauth2/authorization/google`, `GET /login/oauth2/code/google` and CSRF-protected `POST /api/v1/auth/logout` (204). The dev-only form login endpoint returns 204 on success. These framework-owned routes are documented here. M01-T06 adds GET and PUT /api/v1/users/me/preferences and POST /api/v1/users/me/onboarding/complete. See FEATURE.SETTINGS.OVERVIEW for the owner-scoped payload, state transition and conflict behavior. M02-T02 adds the authenticated account contract in FEATURE.ACCOUNTS.OVERVIEW.

**M02-T02.** POST /api/v1/accounts requires a UUID in Idempotency-Key. The owner/account operation constraint and immutable SHA-256 fingerprint protect creation. Normalize trimmed name, type, currency, icon, uppercase color, canonical decimal credit limit and signed opening, and ISO date. Creation returns 201 with Location. An explicit identical replay returns 200 with the current resource. Changed inputs, stale versions and ineligible actions return 409 BUSINESS_CONFLICT. Read a concurrent winner after the losing insert rolls back. Failed operations are retryable. Future transaction creation will use the same retry policy.

GET the collection or /{id}. PUT /{id} accepts version and display metadata. PUT /{id}/opening-balance requires version, openingBalance and openingDate. POST /{id}/archive and /{id}/restore require version. Each returns the updated resource. GET /{id}/transactions reads account history using AccountEffectRepository.history. Both collection endpoints reject unknown and repeated parameters. See FEATURE.ACCOUNTS.OVERVIEW for filters and response shapes. See M02-T04 below for general history and transaction details.

**M02-T03.** GET /api/v1/categories returns {items, page, size, totalElements} by lower(name), then ID. Pages start at 0 and default to 20 records with a maximum size of 100. Optional type is INCOME or EXPENSE. archived defaults to false and true lists archived records only. rootOnly=true excludes parentId. A positive parentId selects immediate children of an owned root compatible with type. Reject blank, repeated, unknown and incompatible filters. Each item includes id, name, type, parentId, parentName, icon, color, archived, version and hasChildren (including archived children).

POST the collection with type, name, nullable parentId and optional icon and color (#RRGGBB). Return 201 with Location. Use the Lucide keys in CreateCategoryRequest. PUT /{id} replaces the display fields and parent using version, omitting type. POST /{id}/archive and /{id}/restore accept only version. Successful changes return the resource (200). Use 400 for invalid input, 404 for inaccessible IDs and 409 BUSINESS_CONFLICT for sibling collisions, stale versions and incompatible states or moves. Category creation uses name uniqueness and explicit refresh after uncertain results. See FEATURE.CATEGORIES.OVERVIEW.
**M02-T04.** Authenticated GET /api/v1/transactions lists the owner's events across statuses, including opening balances, by descending actual date, falling back to expected date then creation day, with descending ID as tie-breaker. M03-T06 extends this list with the controls below. Return {items, page, size, totalElements}. GET /api/v1/transactions/{id} returns one such item. GET /api/v1/accounts/{id}/transactions retains its existing account-specific contract.

POST /api/v1/transactions requires CSRF and a UUID Idempotency-Key. Supply type (INCOME, EXPENSE, TRANSFER or CREDIT_CARD_REPAYMENT), title (nonblank, up to 120 characters), amount (positive decimal string, 1–15 integer digits, optional fraction up to the lesser of four places and the account currency precision), accountId, the applicable date fields below (YYYY-MM-DD) and optional notes (up to 1000 characters). Income and expenses require categoryId and omit destinationAccountId. Transfers and card repayments require destinationAccountId and omit categoryId. accountId is the source. See DECISION.M03 and DECISION.M05 for eligible pairs. Reject extra properties. First creation returns 201 with Location. An identical normalized retry returns 200 even after archive. A changed retry, archived selection, mismatched category, incompatible account type or missing execution rate returns 409 BUSINESS_CONFLICT. Invalid input returns 400 and inaccessible records return 404. See FEATURE.TRANSACTIONS.LOGIC for atomicity and retry normalization.

The resource includes id, type, status, title, amount, currency, signedAmount, accountId, accountName, categoryId, categoryName, date, notes, createdAt and updatedAt. M03-T01 adds destinationAccountId, destinationAccountName and destinationSignedAmount for two-account events. M05-T01 adds destinationCurrency and rate. The credit is in the destination currency. accountId, accountName and signedAmount describe the source. All amounts are decimal strings. Consolidated history counts one event, and each account history returns the local signed effect. Names reflect current metadata. OPENING_BALANCE has a nullable title and no category. No advanced filters or mutations of existing postings ship in M02-T04.

M02-T05 checks the development contract in OpenApiDevelopmentTest. Transaction creation documents the 201 Location header and 200 replay. OpenApiConfig describes error bodies as application/problem+json with title, status, detail, instance, code and optional field errors. PostgreSQL driver detail is suppressed on pooled application connections to prevent rejected financial rows and duplicate keys from appearing in exception logs.

**M03-T02.** POST /api/v1/transactions defaults status to POSTED and requires date for this status. UPCOMING requires expectedDate and PENDING permits it. Omit date for both. Creation omits version. Responses include version, nullable expectedDate, nullable actual date (date) and derived overdue.

**M03-T03.** PUT /api/v1/transactions/{id} replaces editable details using version, the original type and the applicable creation fields. Omit status and creation metadata. Event ID, creation timestamp, type and status stay fixed. POSTED requires date and omits expectedDate. UPCOMING and PENDING omit date and follow creation rules for expectedDate. Opening balances use account correction. Terminal events and stale versions return 409. Resolve a conflict against a fresh GET. See FEATURE.TRANSACTIONS.LOGIC for effect replacement.

POST /api/v1/transactions/{id}/mark-pending accepts version for UPCOMING. POST /api/v1/transactions/{id}/cancel accepts version for either outstanding state. POST /api/v1/transactions/{id}/post requires version and date for either. All writes require CSRF. Changes return 200 with the updated resource, 400 for invalid fields, 404 for inaccessible IDs or 409 for stale versions, ineligible transitions and business conflicts. Reload after an uncertain action.

**M03-T04.** POST /api/v1/transactions/{id}/void takes version only and returns the VOIDED event (200). The original date and effects stay in history. Void linked posted refunds before their expense. Use a void and new creation to correct a refund. Only title and notes are editable on expenses with active refunds.

POST /api/v1/transactions/{id}/refunds requires the current expense version, positive decimal string amount, ISO date and optional notes (up to 1000 characters). Supply a UUID Idempotency-Key. The request inherits the original account, currency and category. Use the expense date through today in the owner timezone. Return 201 with Location or 200 for identical retries. Invalid fields return 400, inaccessible events 404 and stale versions, excess amounts, changed retries or ineligible states 409. Both actions require CSRF. Read originalExpenseId on refunds and refundedAmount, refundableAmount and canRefund on posted expenses. Refresh the expense version after posting or voiding a refund.

**M03-T05.** Authenticated GET /api/v1/tags lists the owner's {id, name} records by case-insensitive name then ID. POST with {name} returns 201 and Location. PUT /api/v1/tags/{id} with {name} returns 200. DELETE there returns 204 and removes links only. Trim names, require 1–60 characters and reject controls. Duplicate names ignoring case return 409. All writes require CSRF. Absent and inaccessible IDs return 404.

Transaction create and edit accept optional tagIds (distinct positive IDs). Omission preserves links on edit and defaults to none on create. An empty list clears links on eligible edits. Unavailable tag IDs roll back the whole write. Responses include tags as an array of {id, name}. Duplicate uses the existing detail and create operations.

**M03-T06.** GET /api/v1/transactions accepts page (zero-based, default 0), size (default 20, 1–100), search (case-insensitive literal substring of title or notes up to 1000 characters, blank ignored), from and to (inclusive ISO business dates). Use actual date when present, otherwise expected date. Undated entries sort by owner-local creation day and fall outside explicit ranges.

Repeat accountId (either side), categoryId or tagId with positive IDs, type with a transaction kind or status with a lifecycle status. Match any value per group and all supplied groups together. Foreign IDs match no owned rows. sort accepts date, amount or createdAt. direction accepts asc or desc. Defaults are date and desc. Break ties by ID in the same direction. Amount compares stored decimal magnitudes in original currencies. Unknown parameters, unsupported values, inverted ranges and repeated scalar keys return 400. Return {items, page, size, totalElements} counting each logical event once.

**M03-T07 and M03-T08.** Authenticated GET /api/v1/dashboard returns DashboardResponse. Optional period is CURRENT_MONTH (default), PREVIOUS_MONTH, CURRENT_YEAR or CUSTOM. Only CUSTOM accepts and requires both from and to (inclusive ISO dates, years 0001–9999, from ≤ to). Optional currency is the reporting currency or an original account currency. Reject unknown, empty, repeated or incompatible fields with 400. The server resolves owner and timezone. See FEATURE.DASHBOARD.OVERVIEW for response semantics. OpenApiDevelopmentTest checks the four parameters and generated 200 schema.

**M04-T02.** Authenticated GET /api/v1/reports returns ReportResponse. Reuse the dashboard period, date, currency and query validation contract. An owned budget currency in the selected months is also eligible. Return exact decimal strings and monthly buckets, signed category shares for positive net expenses and individual BudgetResponse rows. A read-only repeatable-read snapshot uses grouped flows and a range query with categories and parents. Partial ranges with limits require one additional grouped read for complete months. See FEATURE.REPORTS.OVERVIEW.

**M04-T01.** Use authenticated /api/v1 routes, CSRF on writes and positive decimal strings in amount. A plan retains its creation currency. Creation omits version. Supply the current version on subsequent writes. Invalid fields return 400, inaccessible resources 404 and duplicate scopes, stale versions, archived writes, insufficient savings and changed retries 409. See DECISION.M04.

- GET /budgets requires month (YYYY-MM), ordered by overall first, then category ID and budget ID. GET /budgets/{id} reads one. POST /budgets and PUT /budgets/{id} accept month, nullable categoryId and amount. DELETE /budgets/{id}?version=N returns 204. Read allocated amount, signed usage, remaining, overspending and percentage.
- GET /goals accepts archived=false (default) or true, ordered by lowercase name and ID. GET /goals/{id} includes computed savings and completion. POST /goals and PUT /goals/{id} take name, optional description, amount and optional targetDate. POST /goals/{id}/archive takes version.
- GET /goals/{id}/entries returns retained history by descending date then ID. POST there accepts kind (CONTRIBUTION or WITHDRAWAL), amount, date and version. Supply a UUID Idempotency-Key for goal creation and entry creation. An identical retry returns 200. A successful new creation returns 201.
- Lists return {items, page, size, totalElements} with page default 0, size default 20, maximum 100. The monthly view gathers all budget pages. Use decimal strings for uncapped ratios and monetary values.

M05-T01 adds the investment overview, market observations and explicit trade execution in FEATURE.INVESTMENTS.OVERVIEW. See FEATURE.CURRENCY.LOGIC for exchange-rates, conversion coverage and transfer fields. Small owner-scoped quote collections and the portfolio snapshot include all observations or position histories. The consolidated transaction list remains paged. Decimal strings are required for rates, prices, fees and quantities.

M05-T02 exposes /api/v1/debts for opening, listing, metadata changes and explicit settlements. See FEATURE.DEBTS.LOGIC for contracts. Dashboard and Reports extend converted with nullable position, return and interest totals and missing valuation reasons.

M06-T01 uses /api/v1/recurring. GET returns today, rule forecasts and outstanding dated entries. POST requires a UUID Idempotency-Key and a nested transaction draft using expectedDate for the anchor. Supply frequency, optional endDate and explicit automatic posting preference. PUT /{id} and POST /{id}/state require the current version. GET /{id}/history pages generated events. GET /api/v1/notifications returns items, settings and unread count. Use POST /refresh, /{id}/read and /read-all, DELETE /{id} for dismissal and PUT /settings for leadDays and budgetPercent. Writes require CSRF. The worker derives owner identity from locked rows, never an HTTP request.
<!-- END_SECTION: ARCH.API -->

<!-- SECTION: ARCH.FRONTEND -->
# Shared frontend conventions and project layout

Keywords: frontend, Vue, Pinia, Vite, SCSS, Bootstrap, views, router, components
Dependencies: ARCH.OVERVIEW

Use the following feature-based conventions for the shared Vue application:

```text
frontend/
├── public/
├── src/
│   ├── main.ts
│   ├── App.vue
│   ├── api/client.ts
│   ├── assets/
│   ├── components/{ui,charts,shared}/
│   ├── composables/
│   ├── layouts/{AuthLayout.vue,AppLayout.vue}
│   ├── features/
│   │   ├── auth/
│   │   ├── dashboard/
│   │   ├── accounts/
│   │   ├── transactions/
│   │   ├── categories/
│   │   ├── budgets/
│   │   ├── goals/
│   │   ├── investments/
│   │   ├── liabilities/
│   │   ├── reports/
│   │   └── settings/
│   ├── router/
│   ├── stores/
│   ├── styles/
│   ├── platform/
│   ├── types/
│   └── utils/
├── electron/
├── android/
├── tests/
├── capacitor.config.ts
├── vite.config.ts
├── tsconfig.json
└── package.json
```

`liabilities/` is the frontend feature directory for the debts module. Grow additional feature directories as required. For example, `features/transactions/` can contain `views/TransactionsView.vue`, `views/TransactionDetailsView.vue`, `components/TransactionForm.vue`, `components/TransactionList.vue`, `components/TransactionFilters.vue`, `transaction.api.ts`, `transaction.store.ts`, `transaction.types.ts` and `transaction.utils.ts`. Create only files used by the feature.

Use Vue Composition API with TypeScript and `script setup` when components have script logic. Keep feature views, components, API calls, types and state local to their features. Promote genuinely reused components or utilities to shared directories. Use Pinia for shared/persistent state and local state for temporary UI interactions. Use Vue Router for navigation and a centralized HTTP client in `src/api/client.ts` for shared request configuration and error handling. Use Bootstrap/SCSS, Lucide and ECharts, avoid unnecessary `any` and wrappers, and keep complex financial calculations authoritative on the backend.

Keep the shared UI responsive across platforms. Follow reviewed Stitch references and verify accessibility, loading, empty, error and validation states. M01-T04 adds reviewed Stitch tokens, local fonts, the appearance composable, shared UI patterns, and Intl formatting utilities to the Vue entry files, Vite/TypeScript configuration and centralized SCSS. M01-T05 adds Vue Router with HTML5 history, public /sign-in and authenticated AppLayout routes, a Pinia session store, a feature-based login and dashboard, and a native fetch client. Route metadata carries the screen title and authentication requirement. The navigation registry reserves approved destinations; register a real route and enable its navigation entry when its feature is ready. Unknown paths use an authenticated not-found view. Route guards restore the session and manage presentation; Spring Security remains authoritative. The separate AuthLayout accommodates session loading and recoverable errors, and AppLayout renders protected content only with a confirmed session. M01-T06 loads the Pinia preferences store before exposing the authenticated session. Pending users enter /onboarding in AuthLayout and returning users can reach /settings in AppLayout. M02-T02 enables Accounts in both navigation layouts. AccountsView, AccountDetails and AccountDialog use the existing session guard and centralized client. Native integration follows later modules.
<!-- END_SECTION: ARCH.FRONTEND -->

<!-- SECTION: PLATFORM.WEB -->
# Web and PWA

Keywords: web, PWA, install, responsive, app shell, offline
Dependencies: ARCH.FRONTEND

Provide responsive web navigation as the competition priority. PWA installation and app-shell caching are conditional on available time, with online financial writes and explicit connectivity/sync feedback. Full offline financial synchronization is deferred. Use the same frontend and backend as installed platforms. Keep platform-specific behavior behind capability checks and provide appropriate web fallbacks. PWA installation and caching remain planned.
<!-- END_SECTION: PLATFORM.WEB -->

<!-- SECTION: PLATFORM.ANDROID -->
# Android integration

Keywords: Android, Capacitor, app links, biometric, native, device
Dependencies: ARCH.FRONTEND

Capacitor wraps the shared frontend in `frontend/android/`, configured through `frontend/capacitor.config.ts`. Isolate native functionality in `frontend/src/platform/` with files such as `platform.ts`, `biometric.ts`, `storage.ts` and `notifications.ts` introduced only when used. Detect platform capabilities before calling native APIs and provide suitable fallbacks. Integrate platform sign-in, secure credential storage, safe areas, connectivity feedback, biometric locking and Android App Links with required confirmation. Android is deferred until after the competition. Android scaffolding, target/testing device and native sign-in details remain pending.
<!-- END_SECTION: PLATFORM.ANDROID -->

<!-- SECTION: PLATFORM.DESKTOP -->
# Electron desktop integration

Keywords: Electron, desktop, renderer, native, packaging
Dependencies: ARCH.FRONTEND

Electron wraps the shared frontend in `frontend/electron/` with `main.ts` and `preload.ts`. Keep renderer access restricted. Use context isolation, narrowly scoped preload APIs and platform capability checks. Frontend components must have no unrestricted Node.js access. Reuse platform utilities only as required. Desktop packaging and polish are requested follow-on work. Electron scaffolding is deferred until after the competition.
<!-- END_SECTION: PLATFORM.DESKTOP -->

<!-- SECTION: ARCH.LOCAL_DEVELOPMENT -->
# Local development and demonstration setup

Keywords: setup, Maven Wrapper, npm, Docker Compose, development, configuration, demo

The backend uses Maven Wrapper with Maven 3.10.3, Spring Boot 4.1.3 and Java release target 21. The frontend uses npm with a generated lockfile for reproducible installs. The root `.env.example` lists safe configuration names to set in the shell or deployment environment. It does not load itself. Vite proxies /api, /oauth2, /login/oauth2, development Swagger and WebJar paths to the loopback backend on port 8080 in development and local preview, ahead of its scoped HTML history fallback. Vite serves existing assets first and returns a resource error for missing files and reserved static paths; only HTML page requests on frontend paths receive the app entry point. M07-T01 bundles the Vite build in the Java 21 JAR. The prod profile serves the known Vue history routes, /assets and /licenses. Keep SpaConfig.PAGES synchronized with the Vue router. API, OAuth, documentation and missing asset requests retain their own responses.

Build the backend independently with `mvnw.cmd clean verify` on Windows or `sh ./mvnw clean verify` on Unix-like systems from `backend/`. Build the frontend with `npm ci` and `npm run build` from `frontend/`. See README.md for local run commands. M01-T01 configures only PostgreSQL 17 in Docker Compose with a named data volume, health check and localhost-only port binding. Spring Boot and Vite run independently. Backend verification requires a Docker daemon for a disposable Testcontainers database and does not require the Compose service. The explicit `dev` profile supplies two fixed synthetic identities, local HTTP sessions and loopback-only backend binding. Their separate passwords are supplied through the ignored `backend/.env.dev-auth.properties` file or environment variables; tests generate temporary credentials. The default profile requires Google credentials. Production can start with sign-in unavailable. Both require secure session cookies. Mixing dev and prod is rejected. Vite binds to 127.0.0.1 and proxies the backend path namespaces. Open the frontend URL to select one of the configured demo identities and sign in with its local password. See FEATURE.AUTHENTICATION.OVERVIEW and README.md. Actual Google credentials, cloud provisioning and OAuth/deployment verification are scheduled for M07.

The prod image runs without root and binds 0.0.0.0 on PORT (8080 fallback). Render supplies HTTPS and the forwarded scheme. On OCI publish only on loopback behind Caddy. GET /api/v1/auth/method checks HTTP liveness in both environments. The 512 MB deployment uses a capped heap, one JVM processor, Serial GC, 12 request threads and a maximum of three database connections. No durable state depends on local storage. A restart or Free sleep loses sessions. Background recurrence and reminder work runs only while awake. See DEPLOYMENT.md and render.yaml.

Use reproducible isolated synthetic demo data with realistic INR values and no sensitive identifiers. Verify a second user cannot access the demo user's data.
<!-- END_SECTION: ARCH.LOCAL_DEVELOPMENT -->

<!-- SECTION: ARCH.TESTING -->
# Application testing conventions

Keywords: testing, unit test, integration test, frontend, component, end-to-end, finance, workflow

Maintain Spring Boot unit tests for financial calculations and business rules and integration tests for important API/database operations under `backend/src/test/`. Maintain frontend component tests for important interactions, tests for complex composables/utilities and practical end-to-end tests for critical financial workflows, with `frontend/tests/` used as needed.

Prioritize transactions, account balances, transfers, budgets and investment calculations. Introduce tests when the corresponding code exists and keep the test setup lightweight. The M01-T01 backend context-start test uses a disposable PostgreSQL 17 Testcontainers instance, overrides only test datasource settings, checks JDBC connectivity and verifies Flyway initialization and validation. M01-T02 uses a test-only controller in focused Spring MVC tests for valid POJO serialization, request validation, malformed input and sanitized exception responses. Full application tests check Swagger UI and generated JSON/YAML in the `dev` profile and disabled documentation by default. M01-T03 tests identity provisioning from mocked OIDC, uniqueness/email changes, API authentication and authorization responses, local CSRF/session rotation/logout and isolated synthetic identities, plus profile configuration. M01-T04 uses Vitest with jsdom and native Vue mounting for appearance persistence, theme changes, accent contrast, localized formatting and shared component interactions. The test-only visual fixture exercises the browser styling and keyboard dialog behavior. M01-T05 adds frontend API client and auth/router tests for session discovery, protected routes, unknown routes, credential/session transitions, CSRF, Problem Details, transport failures, cancellation and 204 responses. Verify the responsive shell in a browser against a local backend; actual Google OAuth remains a deployment milestone.

M02-T01 uses `backend/src/test/java/com/personalfinance/FinancialPersistenceTest.java` with PostgreSQL 17 Testcontainers to validate the fresh schema, upgrade populated V2, check stale writes and ownership constraints, and reconcile posted balances.

M02-T02 adds AccountManagementTest with PostgreSQL 17 for atomic creation, replay, correction, scoped queries, archive, restore and concurrency. frontend/tests/accounts.test.ts covers key reuse, validation, card labels and versioned requests.

M02-T03 uses FinancialPersistenceTest to compare V5 upgrade and provisioning results. CategoryManagementTest covers PostgreSQL hierarchy conflicts, lifecycle, access and races. frontend/tests/categories.test.ts covers page assembly, grouping, dialogs, errors and versioned requests.
M02-T04 adds TransactionManagementTest against disposable PostgreSQL and frontend/tests/transactions.test.ts for posting, keys, session boundaries, selection, recovery and pagination. External TASK-019 records synthetic browser verification.

M02-T05 extends TransactionManagementTest to post the INR example from PROGRESS.CURRENT, replay each ordinary write, compare account and currency balances with an independent SQL check of posted effects and exclude openings from ordinary flow. Keep the separate USD position isolated. FinancialPersistenceTest covers V2 upgrade and fresh installation. AccountManagementTest, CategoryManagementTest and TransactionManagementTest cover ownership, archive rules, rollback and concurrent changes. See TASK-020 in the external evidence pack for restart checks, two dev identities, lost-response recovery and Chrome captures at 390, 768 and 1440 CSS pixels.

M03-T01 extends TransactionManagementTest with INR reconciliation, signed account histories, event pagination, ownership, opposite-direction races and forced failure on the second effect. The Vue transaction suite checks eligibility, date limits, retry identity and signed details. TASK-021 records verification.

M03-T03 adds TransactionEventTest for edit eligibility and date retention. TransactionManagementTest exercises all ordinary kinds, actual and projected positions, effect identity, rollback on a failed credit and concurrent lifecycle writes. The transaction view tests check immutable fields, conflict drafts and refresh of both old and new accounts.


M03-T05 and M03-T06 extend TransactionManagementTest and the Vue transaction suite. Check literal search, both movement legs, tag ownership, rollback and balance neutrality, stable paging, lifecycle dates and fresh duplicate drafts. See TASK-025 for synthetic captures.
M03-T09 exercises real Spring Security, controllers, services, Flyway and PostgreSQL in TransactionManagementTest. The INR acceptance run reconciles 27,500 assets less 3,000 liabilities against 18,000 opening net worth plus 10,000 income less 3,500 net expenses. Check cross-period negative refunds, both card signs, archived cash, separate USD, cancellation, one-time posting, account reassignment, stale requests, voids, restored refund capacity and a second identity. DashboardServiceTest checks leap and year boundaries. OpenApiDevelopmentTest verifies the generated route. The Vue dashboard test checks retry, custom ranges, aborted responses, currencies, links and negative categories.

M04-T02 extends TransactionManagementTest with authenticated report reads across posting, cancellation, edits, voids, refunds, transfers, card payments, allocations and archive. Check monthly series, signed shares, original currencies, independent limits, owner isolation and exact decimal reconciliation. OpenApiDevelopmentTest verifies the report schema. Vue tests cover shared period controls, retries, cancelled requests, labels and budget performance. See TASK-028 for browser fixture checks.

M04-T01 extends PostgreSQL transaction integration checks with monthly usage, cross-month refunds, owner isolation, immutable history, concurrent withdrawals and ledger reconciliation. The development OpenAPI test checks planning schemas. Vue planning tests cover month changes, over-limit amounts, confirmation, precision, retry identity and read-only history.

M05-T02 tests owner isolation, replay, rollback, FX, partial and concurrent final payments, category usage, valuation gaps and reversals on PostgreSQL. Check the consolidated position after each cash, liability and price change. The Vue test covers filtering, interest classification and preserving retry keys.

M06-T01 tests V13 upgrade, leap and short-month anchors, a 51-date backlog across two invocations, concurrent workers, active ownership, archived-account recovery, post/cancel reconciliation, missing transfer FX and reminder identity. Compare posted and projected positions separately. Use independent owners to verify rule history and notice access. The Vue test checks the review-first editor and stable retry identity.
<!-- END_SECTION: ARCH.TESTING -->
