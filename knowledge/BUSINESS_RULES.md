<!-- SECTION: CORE.FINANCE -->
# Shared financial calculations and integrity

Keywords: money, precision, BigDecimal, NUMERIC, ledger, balance, net worth, cash flow

Required financial rules:

- Use Java BigDecimal and PostgreSQL NUMERIC for monetary calculations. Avoid floating-point arithmetic for money. Use database transactions for related financial writes and Flyway for schema changes.
- Account transfers and credit card repayments must avoid duplicate income or expenses. Savings contributions, investment principal and debt principal have distinct reporting classifications. Pending events are distinct from completed transactions.
- Preserve original transaction amounts/currencies and historical exchange-rate information. Round for settlement or display using the relevant currency.

Proposed shared model, pending approval under DECISION.FINANCIAL_MODEL:

- Account balances derive from posted signed account effects. Opening events are excluded from income and expenses. Transfers have two effects and may use distinct currencies.
- Net worth sums signed account positions, separately valued holdings and lent principal, less borrowed principal and other liabilities outside accounts. Credit card liabilities are counted through their account positions once.
- Use NUMERIC and BigDecimal for quantities and exchange rates as well, with higher precision where required. Send decimal amounts as strings in JSON and calculate authoritative financial totals on the backend.
- Recalculate affected historical periods after confirmed edits and preserve financial history when accounts and categories are archived.

Integrity examples: a ₹2,000 INR transfer leaves net worth and cash flow unchanged. A ₹500 credit card purchase and repayment count as ₹500 of ordinary expense. Investment purchase principal and debt principal settlements have their own classifications. A goal-linked transfer produces one cash movement. Retrying a ₹400 bill posting applies its effect once.
<!-- END_SECTION: CORE.FINANCE -->

<!-- SECTION: CORE.VALIDATION -->
# Shared validation, ownership and consistency

Keywords: security, validation, ownership, retries, concurrency, integrity, synchronization

Validate input and ownership server-side, including each linked resource. Restrict financial data to its authenticated owner. Keep credentials and secrets out of frontend code and version control. Validate currency codes and applicable amounts and relationships.

Proposed consistency approach: treat the backend as authoritative, group related financial writes in one database transaction, use optimistic version checks for edits and operation identifiers for safely retried writes, and refresh clients after writes. Reject operations that violate debt or holdings constraints and resolve dependent links within the same transaction. Provide a standard error format for invalid input, authorization and conflicting edits.

Use secure platform credential storage, minimize local financial-data caches, and determine retention and deletion policies before backup integration.
<!-- END_SECTION: CORE.VALIDATION -->

<!-- SECTION: CORE.DATES -->
# Date, time and period boundaries

Keywords: date, timezone, recurrence, period, due date, timestamp

Proposed default: use a user-local business date for transactions, budget boundaries and due dates. Save creation timestamps in UTC. Store the user's timezone and starting weekday. Distinguish occurrence dates, posting state and creation times. Confirm detailed period and recurrence edge cases during the relevant module design.
<!-- END_SECTION: CORE.DATES -->
