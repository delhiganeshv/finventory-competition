<!-- SECTION: FEATURE.AUTOMATION.RECURRENCE -->
# Recurring transactions and subscription reminders

Keywords: recurrence, subscriptions, automation, notification, reminders, upcoming, deep links, suggestions
Dependencies: FEATURE.TRANSACTIONS.LOGIC, CORE.DATES

Status: planned. Transaction suggestions are deferred until after the competition under M03-D11. Support upcoming payment reminders, budget-limit warnings, subscription renewals, goal reminders, recurring transaction creation, and deep links/Android App Links for prefilled transactions. Require user confirmation before saving externally prefilled transactions.

P0 includes upcoming transactions. Basic recurring generation and reminders are P1; budget warnings are part of P0 budgets. Subscription/goal reminders, OS notifications and App Links are requested follow-on work.

Proposed recurrence model separates schedules from generated occurrences. Use a unique schedule/occurrence key to prevent duplicate creation or posting. Upcoming entries default to pending unless the user opts into automatic posting for a schedule. Define missed-run and schedule-edit policy during module design. Preserve confirmation and validation for external links. No recurrence, notification or link code exists yet.
<!-- END_SECTION: FEATURE.AUTOMATION.RECURRENCE -->
