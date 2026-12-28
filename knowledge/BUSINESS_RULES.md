<!-- SECTION: CORE.FINANCE -->
# Shared financial calculations and integrity

Keywords: money, precision, BigDecimal, NUMERIC, ledger, balance, net worth, cash flow

Required financial rules:

- Use Java BigDecimal and PostgreSQL NUMERIC for monetary calculations. Avoid floating-point arithmetic for money. Use database transactions for related financial writes and Flyway for schema changes.
- Account transfers and credit card repayments must avoid duplicate income or expenses. Savings contributions, investment principal and debt principal have distinct reporting classifications. Pending events are distinct from completed transactions.
- Preserve original transaction amounts/currencies and historical exchange-rate information. Round for settlement or display using the relevant currency.

Approved shared model under DECISION.FINANCIAL_MODEL and DECISION.INVESTMENT_DEBT:

- Account balances derive from posted signed account effects. Opening balances are special transactions excluded from income and expenses. M03-T01 transfers and card repayments have two equal and opposite effects in a single currency. See DECISION.M03. Negative balances are allowed. Edit posted events atomically, void posted events to preserve history, and prevent duplicate posting or financial effects.
- Net worth sums signed account positions, separately valued holdings and lent principal, less borrowed principal and other liabilities outside accounts. Credit card liabilities are counted through their account positions once.
- Use NUMERIC and BigDecimal for quantities and exchange rates as well, with higher precision where required. Send decimal amounts as strings in JSON and calculate authoritative financial totals on the backend.
- Recalculate affected historical periods after confirmed edits and preserve financial history when accounts and categories are archived.

Integrity examples: a ₹2,000 INR transfer leaves net worth and cash flow unchanged. A ₹500 credit card purchase and repayment count as ₹500 of ordinary expense. Investment purchase principal and debt principal settlements have their own classifications. A goal-linked transfer produces one cash movement. Retrying a ₹400 bill posting applies its effect once.

M02-T01 stores amounts as NUMERIC(19,4) and BigDecimal. The model validates new values against the Java currency fraction digits, four storage decimals and 15 integer digits before insertion. PostgreSQL enforces amount ranges. AccountEffectRepository sums signed effects only for POSTED events. The grouped query returns one position per owned account with its currency, including archived accounts and zero for missing posted effects. M02-T02 groups signed totals by currency across all owner accounts including archived records. The UI displays separate positions without conversion.
M02-T04 posts an exact positive event amount with a single signed effect in account currency. Income adds and expense subtracts. Credit card purchases follow the expense rule. A posting may move the account below zero. Per-account history and derived positions include openings, which never qualify as ordinary income or expenses. See FEATURE.TRANSACTIONS.LOGIC.

M03-T02 adds per-account projectedBalance. Add each UPCOMING and PENDING signed amount to the posted balance once. Posting moves the amount into actuals without changing the projection. Cancellation drops it from projections. Currency totals and ordinary income and expense calculations remain posted-only.


**M03-T07 / M03-D13.** Current assets sum positive posted positions, including credit card overpayments. Liabilities sum the magnitudes of negative positions. Account net worth = assets − liabilities = sum of signed posted balances. Include archived accounts. A paired movement contributes equal and opposite amounts. Each projection adds only outstanding effects to that account's actual balance. Report each currency separately.

For the inclusive period, aggregate POSTED events by actual date once per event. Income = INCOME. Gross expenses = EXPENSE. Refunds = REFUND on the refund date in the linked category. Net expenses = gross expenses − refunds. Net Income = income − net expenses. Opening balances, transfers, repayments and all other statuses contribute zero to these flows. Apply the same classification to each chart bucket and expense category. Retain negative and zero totals. A refund exceeding period expenses raises Net Income without increasing income.

**M03-T09 / M03-D15.** Reconcile signed opening plus effective ordinary effects per account against the posted position. Verify the consolidated identity above independently of period activity. After edits, posting, cancellation, voids, failed operations and retries, check both stored positions and reporting results. Refund capacity equals the original amount less still-posted linked refunds. These are test assertions.

M04-T01 uses posted net expenses for monthly limits in one original currency. Overall and category views can overlap. Never sum their usage to calculate spending. Savings goals allocate virtual amounts independently of every account, transaction and aggregate. See DECISION.M04.
M04-T02 net cash flow equals dashboard Net Income for the same dates and currency. Category shares use signed net expenses and require a positive total. Period figures respect both inclusive endpoints. Compare monthly budgets against full calendar months per FEATURE.REPORTS.OVERVIEW.

M05-T02 / M05-D03 and M05-D04. The consolidated balance sheet is current even when viewing a past activity period. Convert signed positions at the most recent direct observation through owner-local today, then classify positive accounts as assets and negative accounts by magnitude as liabilities. Retain archived balances and credit card credits. Add open market value and lent principal to assets, and borrowed principal to liabilities. Net worth = assets minus liabilities. Cash already reflects buys, sales, originations, settlements, transfers and card payments. Count each account once. Returns, allocations, virtual goals and original investment cost add no separate position. Derive debt principal from posted history per FEATURE.DEBTS.LOGIC. Reversed postings drop out of positions and flows. Current price and rate changes revalue open positions independently of frozen cash effects.
<!-- END_SECTION: CORE.FINANCE -->

<!-- SECTION: CORE.VALIDATION -->
# Shared validation, ownership and consistency

Keywords: security, validation, ownership, retries, concurrency, integrity, synchronization, privacy
Dependencies: DECISION.PRIVACY

Validate input and ownership server-side, including each linked resource. Restrict financial data to its authenticated owner. M01-T03 provides `AuthenticatedUser.id()` for the trusted internal user ID; business services must derive owner scope from it and validate every linked resource. Keep credentials and secrets out of frontend code and version control. Validate currency codes and applicable amounts and relationships.

Approved consistency approach (exact retry and concurrency mechanisms to be finalized with each module): treat the backend as authoritative, group related financial writes in one database transaction, use optimistic version checks for edits and operation identifiers for safely retried writes, and refresh clients after writes. Reject operations that violate debt or holdings constraints and resolve dependent links within the same transaction. Provide a standard error format for invalid input, authorization and conflicting edits.

Use secure server-side web sessions and CSRF protection. Minimize local financial-data caches and determine retention and deletion policies before backup integration.

Mandatory privacy (DECISION.PRIVACY): collect only necessary display names, types, currencies, balances and financial records. Never collect government IDs, bank account or card numbers, PINs, CVVs, OTPs, banking credentials, payment identifiers, demat identifiers or similar sensitive identifiers. Accounts are logical manual tracking records. Exclude unsupported sensitive fields from imports, warn against entering sensitive identifiers in free-text fields, protect financial records, exports, logs and evidence, and use synthetic demo data.

M02-T01 enforces owner-scoped foreign keys and immutable creation metadata. M02-T02 takes an owner-scoped account row lock before checking versions, archive state or history. M02-T04 calls AccountWriteGuard.lockActive as the first account read inside a Spring write transaction. Hold the lock through effect insertion and commit. For multiple accounts, acquire locks in ascending ID order. A posting that wins the race remains in history. If archival wins, the guard rejects posting. Opening corrections use the same lock and check ordinary history after acquisition. See ARCH.API for creation retries.
<!-- END_SECTION: CORE.VALIDATION -->

<!-- SECTION: CORE.DATES -->
# Date, time and period boundaries

Keywords: date, timezone, recurrence, period, due date, timestamp

Approved date policy: use Java LocalDate for user-local business dates, Instant for system timestamps stored in UTC, and ZoneId for the user's configurable timezone. Default to Asia/Kolkata. Use the user's timezone for financial period boundaries. Store the user's timezone and starting weekday. Distinguish occurrence dates, posting state and creation times. Confirm detailed period and recurrence edge cases during the relevant module design.

M02-D04 (implemented in M02-T04): accept posted income and expenses from the account opening date through today, inclusive. Determine today in the user's timezone. Reject earlier and future dates.
M03-T01 applies the same inclusive window to both accounts using the later opening date.
M03-T02 requires expectedDate for UPCOMING and permits it for PENDING. When present it starts at the latest applicable opening and can be in the future. Only UPCOMING with expectedDate before the owner's local today is overdue. Time alone never changes status. Posting requires a separate actual date in the posted window and retains the expected date.


M03-T07 resolves calendar months and years in the owner's timezone. Include the first and last dates in each preset and custom range. CURRENT_YEAR spans January through December. Use transaction dates for posted events, including refunds. Expected dates only order outstanding work.

M06-T01 uses an immutable scheduled day per recurring occurrence. Preserve M03-D04 for the transaction lifecycle. The payment schedule separately flags an elapsed generated due date so owners can review overdue payments without promoting a pending entry to UPCOMING. See FEATURE.AUTOMATION.RECURRENCE.
<!-- END_SECTION: CORE.DATES -->
