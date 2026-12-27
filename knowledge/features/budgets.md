<!-- SECTION: FEATURE.BUDGETS.OVERVIEW -->
# Budget management and periods

Keywords: budget, limits, category, recurring, weekly, monthly, yearly, history
Dependencies: FEATURE.BUDGETS.LOGIC

Status: implemented in M04-T01. Under Plan → Budgets select a calendar month and create an overall limit or a limit for one active expense category. Each owner may set one of each scope per month. Change the month, scope or allocation with the current version. Confirm deletion to remove only the limit. Limits can be exceeded. Archived categories remain visible in historical usage.

New limits use the reporting currency at creation and retain it through edits. Match only original amounts in that currency. The selector starts in the user's local month. Each month stands alone. Recurrence, rollover, custom periods, manual links and threshold alerts are outside M04-T01.
<!-- END_SECTION: FEATURE.BUDGETS.OVERVIEW -->

<!-- SECTION: FEATURE.BUDGETS.LOGIC -->
# Budget calculations and matching

Keywords: budget, calculation, spending, utilization, overlap, refunds, remaining
Dependencies: CORE.FINANCE, CORE.DATES, FEATURE.TRANSACTIONS.LOGIC

M04-D01 implemented. Reuse the dashboard's posted event grouping and exact net expense calculation. Include each posted expense once and deduct each posted linked refund in the refund's own month and inherited category. Use inclusive first and last business dates. Filter by authenticated owner and stored currency. Category matching uses the exact category ID, including subcategories selected directly. The overall calculation reads the same events once independently of category limits. Income, openings, paired movements and all unposted or voided events contribute zero.

Usage can be negative after refunds. Remaining = allocated − used. Overspent = max(0, used − allocated). Percentage = used × 100 / allocated, rounded half up to two decimal places for display. Preserve the signed values and percentages above 100. Recompute from posted history on each read, including after edits, posting, voids and refunds. A repeatable-read snapshot keeps the month consistent across currency groups. See DECISION.M04 and ARCH.API.

M05-T02 includes the posted cash interest component of a borrowing payment on its payment date in both the matching expense category and overall limit. Voids reverse usage. Debt principal, interest received, investment principal and gains have zero utilization.
<!-- END_SECTION: FEATURE.BUDGETS.LOGIC -->
