<!-- SECTION: FEATURE.AUTOMATION.RECURRENCE -->
# Recurring transactions and subscription reminders

Keywords: recurrence, subscriptions, automation, notification, reminders, upcoming, deep links, suggestions
Dependencies: FEATURE.TRANSACTIONS.LOGIC, CORE.DATES

Status: implemented in M06-T01, issue #53. See DECISION.M06, ARCH.API and ARCH.DATABASE. Use Transactions > Upcoming & recurring or Payment schedule on Dashboard. The header bell opens in-app notifications.

## Rules and scheduled payments

The owner chooses an active source, amount in the source currency, name, income/expense category or asset transfer destination, start date, optional inclusive end, interval and posting option. Validate using the same owner locks, opening dates, category types, currency precision and transfer restrictions as transactions. A rule can be ACTIVE, PAUSED or COMPLETED. Generation revalidates selections every time. The request uses the source currency and direct transfer rates from the accounts and market history; future rates are never copied from a form.

Each rule has one persisted next date. The payment schedule combines that next date for active rules with dated outstanding UPCOMING and PENDING events in a consistent database snapshot. Amounts and due indicators use the owner's local date. Once generated, the next date advances and the entry replaces that forecast. Only signed event effects contribute to projected balances. The dashboard preview continues to show actual outstanding entries and links to the schedule. Undated pending entries stay in History.

Pause preserves the cursor. Resume catches up, including dates that elapsed while paused. End permanently stops generation, including any ungenerated backlog. Ending the rule leaves all generated payments available. Amount, title, account, category, end and posting changes preserve the cursor if start and frequency stay the same. Changing the anchor or interval after generation requires a start after the last generated date. Edits never revise the historical event, even if its expected date was changed manually. History links to each transaction by its immutable occurrence date.

## Calendar and safe generation

The first date is the anchor. For index n starting at zero, add n days, weeks, months or years to the original local date. Clip to the last valid day only for that occurrence. A 31 January monthly rule returns to 31 March after February. A 29 February annual rule returns to the 29th in leap years. The end date is inclusive. The rule completes when its following date exceeds the end or supported four-digit year range.

Spring runs after an initial 60 seconds and then with a 60-second fixed delay (automation.delay in milliseconds). Each pass attempts at most 50 payments in scheduled date and rule ID order. PostgreSQL uses the preference timezone to select due work. Lock the rule and owner preference row with SKIP LOCKED in a transaction per occurrence. Other workers can serve unrelated owners. The rule cursor, event, signed effects and snapshots commit together. V13 enforces unique (user_id, rule_id, scheduled_date). Downtime and rollback leave the earliest uncommitted date eligible after restart. Cancelled, voided and manually revised occurrences retain their identity.

No automatic posting is enabled on a new rule without opt-in. The default PENDING entry has an expected date but no actual date. Automatic posting uses the scheduled day. Under lock, a debit must fit the posted balance plus any configured credit limit. Incoming receipts require no debit funding. Automatic posting uses the M03 validation, signed effects and M05 snapshots. Existing manual posting rules still apply during owner review.

A shortfall creates one pending entry with an explanation. A transfer uses the latest direct observation on or before the scheduled day and M05 rounding. With no usable rate the sender has a pending debit and the destination has a zero placeholder for editing, with no displayed credit or fabricated rate. Save a valid dated rate then post, or edit with validated terms, or cancel. Resolving the rate replaces both legs atomically. Only POSTED effects contribute to actual balances, budgets and reports. An archived or invalid required reference can prevent even a pending draft. The rule shows the unresolved date and a repair message, retries after 15 minutes and does not advance until repaired or explicitly changed. Review blocked rules before resuming catch-up.

## In-app reminders

Each pass checks at most 20 onboarded owners, selecting those unchecked for 15 minutes first. Open the bell to refresh the signed-in owner's reminders immediately. Choose a 0–90 day lead (default 3) and a monthly utilization percentage from 1 to 100 (default 80). Reminder types include active next dates, expected outstanding transactions, debts with positive outstanding principal, unfinished active goals and current-month budget use. Budget limits use exact net posted expenses after linked refunds, including overall and category limits independently. Debt reminders use posted principal. Goals use contributions minus withdrawals.

The inbox keeps one notice per owner, kind, reference and date. Forecast and actual generation share the original rule/date key. Budget identity includes the limit and month start, so repeated scans and later crossings in the same month do not alert twice. Dismissal retains the key. Read one, read all or dismiss without changing a financial record. Opening a notice marks it read and links to its rule, generated transaction, payment, goal, debt or month and budget. Notifications are historical in-app records. No external delivery.

Transaction suggestions stay deferred under M03-D11. OS notifications, external transaction links and dedicated subscription workflows remain planned. Confirm externally prefilled details before saving.
<!-- END_SECTION: FEATURE.AUTOMATION.RECURRENCE -->
