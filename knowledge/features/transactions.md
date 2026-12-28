<!-- SECTION: FEATURE.TRANSACTIONS.OVERVIEW -->
# Transaction functionality and workflow

Keywords: transaction, income, expense, transfer, tags, suggestions, search, bulk, upcoming, subscriptions
Dependencies: FEATURE.TRANSACTIONS.LOGIC

M02-T04 implements M02-D04 in the protected /transactions view. The Add transaction dialog selects expense or income, an active account, an active matching category or subcategory, amount, title, business date and optional notes. Currency and precision follow the selected account. Changing type clears the classification. Initial dates use the user's timezone. Missing choices link to Accounts or Categories. Keep sensitive identifiers out of titles and notes.

History shows all statuses for owned accounts, including archived records, with a distinct opening label and signed currency amounts. Select a row for details and eligible actions. Accounts retains its own paginated history. A confirmed save reloads page one and the affected position. Browser retries require explicit submission. The open draft retains a UUID per normalized payload through uncertain responses. Closing the draft or leaving the session ends this retry window. See ARCH.API and FEATURE.TRANSACTIONS.LOGIC.

M03-T01 extends Add transaction with Transfer and Card repayment using the reviewed transaction controls. Choose a source asset and an eligible destination in the same currency. The later opening sets the earliest date. The form omits categories and refreshes both balances after save. Activity shows one unsigned amount and the direction. Details show the two signed effects and Accounts shows its own signed entry.

M03-T02 adds a status selector and expected date for unposted activity. Details offer Edit, Post transaction and Cancel transaction for upcoming and pending events. Mark pending is available only for upcoming events. Confirm the actual date before posting. Confirm cancellation to keep the history row while removing its projection. Overdue labels follow CORE.DATES. Accounts displays projected positions when they differ from actual balances.

M03-T03 uses the reviewed edit dialog for posted entries too. Details offer Edit for eligible transactions. The form displays the fixed type and status and loads the actual date for posted entries. A failed save keeps the draft open. Reopen details for the current version after a conflict. Saving refreshes history and the distinct old and new accounts.

M03-T04 uses transaction details to confirm a permanent void and display voided history. Posted expenses display original, refunded and remaining amounts. Add refund accepts amount, actual date and optional notes. Open the original from a refund. A linked expense permits descriptive edits while any posted refund exists.

The broader backlog includes recurring transactions and subscriptions. See FEATURE.DEBTS.LOGIC for manual repayments.

Later workflows support optional budget/goal links and amount ranges. Mark upcoming transactions paid and lent transactions collected. Support bulk selection, edit/void or cancellation and mobile swipe/long-press with accessible ordinary actions.

P0 includes posted/upcoming income/expense, transfers, notes/tags, search/filter, atomic edits, duplicate entry, void/cancel, refunds, manual budget/goal links and marking paid. Recurrence is P1. Subscription design, bulk operations, mobile gestures and repayment shortcuts are deferred refinements. Recurring generation and debt workflows have their own modules.

M03-T05 adds Duplicate transaction to the details of ordinary entries, including historical entries. M03-D09 reuses Add transaction. It preselects eligible accounts, the matching category, amount, title, notes, type and tags. Re-select archived choices before saving. A new draft starts Posted on the owner's local today. Cancelling closes the draft. Only an explicit save invokes normal creation. Opening balances and linked refunds retain their dedicated workflows.

Use tag chips in Add or Edit to attach or detach labels on save. Add or manage tags creates, renames and confirms deletion immediately. Removing a shared tag clears its links across history. M03-D11 defers title, category and other transaction suggestions to post-competition development.

M03-T06 adds literal search with a 300 ms delay and expandable date, account, category, type, status and tag filters. Include archived choices. Sort by date, amount or creation time, change direction or clear all controls to start again on page one. Search stays in view memory. See ARCH.API for request parameters.
<!-- END_SECTION: FEATURE.TRANSACTIONS.OVERVIEW -->

<!-- SECTION: FEATURE.TRANSACTIONS.LOGIC -->
# Transaction model and posting rules

Keywords: transaction, ledger, posting, pending, transfer, refund, balance, deletion
Dependencies: CORE.FINANCE, CORE.VALIDATION, CORE.DATES

M02-T01 implements transaction events and signed account effects under D2 (ARCH.DATABASE). Events store kind, status, amount, currency, business date, optional title and notes, and the applicable category. Each signed effect records its account currency and exact amount. The schema supports multiple accounts per event. Conversion data and optional links follow later modules.

M02-T04 implements M02-D04. The server derives owner, account currency and signed effect. Never trust client-calculated effects. Require an active account and active category of the matching income/expense type, both owned by the authenticated user. Apply CORE.FINANCE precision and CORE.DATES date checks. Event amounts are non-negative. Income and expense amounts must be positive. Income increases the account position and expenses decrease it. For an opening, record the magnitude (including zero) on the event and the signed opening position on the effect.

M03-T02 applies DECISION.M03 to all four ordinary types. Save one event with its signed effects. Only POSTED contributes to actual positions, per-account history and ordinary posted flow. Projected positions sum POSTED, UPCOMING and PENDING once per effect. CANCELLED and VOIDED contribute to neither. Keep both in consolidated history.

M03-T03 implements M03-D06 with the lifecycle event lock and version. Read the old signed endpoints, lock old and proposed owned accounts by ascending ID and recheck active accounts, category, precision, pair and date rules. Archived history stays readable. A posted edit retains any earlier expected date. Date, category, title and notes changes update the event while keeping effect IDs. A different amount or ordered pair replaces the full signed set in the same database transaction. Failure on either side rolls back the event, version and effects.

Actual and projected positions derive from the committed rows. Each affected account loses its old signed contribution and gains the new one according to status. With negative assets and card credit allowed, pair eligibility and exact amounts govern the final positions. Transfers and repayments still sum to zero. A change of category or business date moves the reporting attribution on the same event. M03-T07 applies CORE.FINANCE to the resulting positions and activity.

Lock the owned event before checking version and eligibility. Each edit advances the version, including an account-only change. Marking pending and cancellation retain effects. Posting locks active accounts in ID order then the applicable active category. Recheck ownership, pair, currency, precision and opening dates. Commit the actual date and POSTED state together to activate both sides without inserting effects again. Rollback preserves the prior state and projections. A second writer with the old version conflicts. Creation retries use the original request and source currency even after edits and return current details.

M03-T04 applies M03-D07 and M03-D08. The owner-scoped versioned event lock protects void, edit and refund creation. Void retains the signed rows and business date. Actual and projected queries skip every leg at commit. Negative assets and card credit remain valid.

Lock the expense before summing posted refunds. Require a posted expense, positive amount within currency precision and remaining capacity, and an actual date from the expense date through owner-local today. Lock the original active account and expense category. Save the linked REFUND and positive effect together. Its date determines the period of the expense reduction, including on cards. Count income only for INCOME. Both posting and voiding a refund update the expense version under its lock. A matching creation retry returns current details even after a void. Active refunds block changes to the account, amount, category, type or dates and block expense voids. Void all refunds to restore the full capacity and edit eligibility.

Never physically delete posted events. Editing posted events must atomically update effects and related records. Prevent duplicate posting and effects even on retries. Recalculate affected reporting periods and resolve linked contributions or settlements within the same database transaction. Reject changes that violate remaining holdings or debt constraints.

Use separate cash-flow classifications for opening balances, transfers, investment principal, debt principal and goal allocations. A refund linked to its original expense is a reversing expense on the refund date, including partial refunds. An INR transfer of ₹2,000 between accounts changes each balance once and leaves income/expense unchanged.

M02-T01 validates the effect currency and signed amount against the event in the JPA model. M02-T02 posts openings and exposes account-specific read-only history through AccountService and AccountEffectRepository.history. The signed amount belongs to the requested account. M03-T02 uses AccountEffectRepository.activity and detail for consolidated reads. Openings, income and expenses retain one effect. M03-T01 pages one row per event using the negative effect for transfers, joining its positive partner by event. The count includes all owned statuses. Detail and replay use the same projection.

M02-T03 supplies CategoryWriteGuard.lockActive(id, type). TransactionService calls it after account locks as the first category read in the same write transaction and holds the row through commit. It checks owner, active status and matching type for both roots and children. Historical reads keep the category ID even after archival or reassignment (FEATURE.CATEGORIES.OVERVIEW).
M02-T04 locks the owned active account before the category. Under these locks, check the opening and business date, validate the positive decimal against the currency and insert one POSTED event and one effect atomically. An expense reduces the position even below zero. A card purchase increases debt through the same negative effect. Only INCOME and EXPENSE classify ordinary cash flow. Opening entries remain distinct even when their effect is positive or negative.

An owner and operation UUID identify a single event. Use the existing V4 uniqueness and immutable request fingerprint. Normalize the type, decimal value, source account ID and either category ID or destination account ID, ISO date, stripped title and stripped optional notes (blank and absent are equivalent). Length-prefix the two free-text values before hashing. Append initial status and expected date for outstanding creations. Preserve the posted encoding for pre-V7 retries. Resolve a matching retry before checking live resources. On a concurrent uniqueness or lifecycle conflict, finish rollback and check for a committed winner in a new transaction. A failed write reserves no key. See ARCH.API.

M03-T01 (DECISION.M03) locks both active, owned accounts in ascending ID order through commit. Bank, cash, wallet and uninvested cash in investment accounts qualify as assets. Require distinct IDs, matching currency for card repayments and a date from the later opening through today in the owner's timezone. Apply ordinary positive amount and precision rules. Insert a single uncategorized POSTED event and two effects atomically. Debit the source and credit the destination by the exact amount for same-currency pairs. M05-T01 stores the converted credit on FX transfers. A negative asset position is allowed. A payment adds to the signed card position even beyond zero.

The type and ordered endpoints participate in the existing retry fingerprint. A replay returns the one event with both effects. A changed destination or reversed direction conflicts. Failed writes roll back both effects and leave the operation key available.


M03-T05 associates tags under the existing owner and version checks. Preserve associations when omitted. Supply the complete selection to replace them. Sorted IDs participate in creation retries, with legacy fingerprints retained for empty selections. Edit eligibility follows M03-D06 and M03-D08, including title/notes-only edits on expenses with active refunds. Tag changes never alter signed effects, projections, ordinary flow or refund limits.

M03-T06 uses the same owner and repeatable-read snapshot for the filtered count, ordered event IDs, effect projection and tag batch. Either leg matches a movement. Multiple matching legs and tags still yield one event. Sorting undated pending entries uses the local creation day. A date range excludes entries with neither actual nor expected date. Cancelled, voided, opening and refund rows remain available by status or type.

M05-T01 extends the asset transfer pair to different currencies. Apply FEATURE.CURRENCY.LOGIC to both signed effects. BUY and SELL are posted only through trade execution. Preserve ledger versions, retry identity and void history. Validate holdings on reversal per FEATURE.INVESTMENTS.CALCULATIONS.

M05-T02 adds posted BORROW, LEND, REPAY and COLLECT events through FEATURE.DEBTS.LOGIC. Each event has one signed effect and a frozen debt-to-account rate. The category on a mixed settlement classifies only its cash interest. The ordinary lifecycle permits confirmed versioned voids with debt dependency checks.

M06-T01 generates ordinary pending or explicitly auto-posted events. Preserve ruleId and scheduledDate on later edits and state changes. The expected date is editable separately. Rule history includes cancellations and voids. Unpriced pending transfers require a valid conversion before posting. See FEATURE.AUTOMATION.RECURRENCE and DECISION.M06.
<!-- END_SECTION: FEATURE.TRANSACTIONS.LOGIC -->
