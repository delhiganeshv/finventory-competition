<!-- SECTION: FEATURE.DEBTS.LOGIC -->
# Borrowing, lending and settlement

Keywords: debts, borrowed, lent, principal, interest, fees, repayments, collection, receivable, liability
Dependencies: CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC

M05-T02 implements M05-D03 and M05-D04. Use Debts under More on a phone. Filter by direction or status. The overview shows outstanding principal by original currency. History shows the account, signed cash, principal, interest, date, applied rate and void status. Counterparty is an optional short display label. Omit identifiers, account numbers and credentials.

## Posting and correction

- Enter title, borrowed or lent direction, original principal, currency, start date, active non-card account and optional counterparty and due date. A due date can be the start date or later. Edit the title, optional display name and due date using the current metadata version. The transaction title is a posting snapshot.
- Borrowing credits cash and creates a liability. Lending debits cash and creates a receivable. Repaying borrowed principal debits cash and reduces the liability. Collecting lent principal credits cash and reduces the receivable. Use the existing card payment flow for credit cards.
- Enter principal and manual interest separately in the debt currency. Both are nonnegative and at least one is positive. Interest alone is allowed while principal is open. Interest paid requires an active expense category and counts toward overall and matching category limits. Interest received requires an active income category. Principal never uses budget capacity. One combined posting creates exactly one signed account effect. Loan interest has no automatic accrual or schedule.
- Serialize settlements and reversals on the owned debt. Require owned, unarchived funding, sufficient posted cash for outflows, and a date from the later of loan start and account opening through owner-local today. Currency precision follows the original denomination. Convert debt units to account units using the applied direct rate for that date. Settle total cash once, round the principal leg, and allocate the residual to interest. Reject rates that erase a positive component. Keep original components, cash interest, rate, signed effect and reporting snapshot.
- Outstanding = original principal less principal from posted settlements. Progress = settled principal divided by original principal times 100. Interest totals sum posted interest only. A positive remainder is ACTIVE, or OVERDUE when the optional due date is before owner-local today. Zero means SETTLED. Reject principal above the locked outstanding balance and any further settlement after payoff.
- Correct financial fields by voiding and reposting. Voiding one settlement removes its cash, principal and interest together. Void all dependent postings before voiding the opening. The ledger preserves voided history. Ordinary edit, duplicate, refund and hard delete are unavailable. Record replacements as new postings.

## Owner-scoped API

GET /api/v1/debts returns items with status and history plus totals per debt currency. POST the same path with details, type (BORROWED or LENT), currency and payment to open. PUT /api/v1/debts/{id} accepts only title, counterparty, dueDate and version. POST /api/v1/debts/{id}/settlements accepts a payment with accountId, date, decimal strings principal and interest, optional interest categoryId and optional execution rate. The opening has zero interest. Both POST routes use a UUID Idempotency-Key. Identical retries return the same debt and transaction IDs. Financial corrections use POST /api/v1/transactions/{transactionId}/void with the posting version.
<!-- END_SECTION: FEATURE.DEBTS.LOGIC -->
