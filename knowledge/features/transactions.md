<!-- SECTION: FEATURE.TRANSACTIONS.OVERVIEW -->
# Transaction functionality and workflow

Keywords: transaction, income, expense, transfer, tags, suggestions, search, bulk, upcoming, subscriptions
Dependencies: FEATURE.TRANSACTIONS.LOGIC

Status: M02-D04 approved and planned. To post income or an expense, enter type, title, amount, account, category, transaction date and optional notes. See FEATURE.TRANSACTIONS.LOGIC for validation. Provide paginated history across accounts and within one account, plus transaction details (ARCH.API).

M03 adds transfers, pending transactions, ordinary edits, voiding, refunds, duplication, tags and advanced filtering. The broader backlog includes recurring transactions, subscriptions, borrowed and lent money and repayments.

Later workflows support optional budget/goal links, cancellation of unposted entries, previously used title and category suggestions, search and filtering by date, account, category, amount, type and tags. Mark upcoming transactions paid and lent transactions collected. Support bulk selection, edit/void or cancellation and mobile swipe/long-press with accessible ordinary actions.

P0 includes posted/upcoming income/expense, transfers, notes/tags, suggestions, search/filter, atomic edits, duplicate entry, void/cancel, refunds, manual budget/goal links and marking paid. Recurrence is P1. Subscription design, bulk operations, mobile gestures and repayment shortcuts are deferred refinements. Recurring generation and debt workflows have their own modules.
<!-- END_SECTION: FEATURE.TRANSACTIONS.OVERVIEW -->

<!-- SECTION: FEATURE.TRANSACTIONS.LOGIC -->
# Transaction model and posting rules

Keywords: transaction, ledger, posting, pending, transfer, refund, balance, deletion
Dependencies: CORE.FINANCE, CORE.VALIDATION, CORE.DATES

M02-T01 implements transaction events and signed account effects under D2 (ARCH.DATABASE). Events store kind, status, amount, currency, business date, optional title and notes, and the applicable category. Each signed effect records its account currency and exact amount. The schema supports multiple accounts per event. Transfers, conversion data, tags and optional links follow later modules.

M02-D04: the server derives owner, account currency, posted status and signed effect. Never trust client-calculated effects. Require an active account and active category of the matching income/expense type, both owned by the authenticated user. Apply CORE.FINANCE precision and CORE.DATES date checks. Event amounts are non-negative. Income and expense amounts must be positive. Income increases the account position and expenses decrease it. For an opening, record the magnitude (including zero) on the event and the signed opening position on the effect.

Pending and scheduled entries appear in upcoming activity. Posting applies their account effects once. Canceling an unposted event has no effect on balances. Voiding a posted event excludes its financial effects while preserving history. Never physically delete posted events. Editing posted events must atomically update effects and related records. Prevent duplicate posting and effects even on retries. Recalculate affected reporting periods and resolve linked contributions or settlements within the same database transaction. Reject changes that violate remaining holdings or debt constraints.

Use separate cash-flow classifications for opening balances, transfers, investment principal, debt principal and goal allocations. A refund linked to its original expense where available is a reversing expense on the refund date, including partial refunds. An INR transfer of ₹2,000 between accounts changes each balance once and leaves income/expense unchanged.

M02-T01 validates the effect currency and signed amount against the event in the JPA model. M02-T02 posts openings and exposes account-specific read-only history through AccountService and AccountEffectRepository.history. The signed amount belongs to the requested account. Reuse this query for account filtering in M02-T04. Ordinary posting, overall history and event details remain planned.

M02-T03 supplies CategoryWriteGuard.lockActive(id, type). Future posting must call it after account locks as the first category read in the same write transaction and hold the row through commit. It checks owner, active status and matching type for both roots and children. Historical reads keep the category ID even after archival or reassignment (FEATURE.CATEGORIES.OVERVIEW).
<!-- END_SECTION: FEATURE.TRANSACTIONS.LOGIC -->
