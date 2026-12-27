<!-- SECTION: FEATURE.GOALS.LOGIC -->
# Financial goal tracking

Keywords: goals, savings, spending, contribution, withdrawal, target, completion
Dependencies: CORE.FINANCE, CORE.DATES

M04-D02 implemented in M04-T01. Under Plan → Goals, create and edit a named savings goal with an optional description, a positive target and optional target date. Store its original reporting currency. Active goals support dated positive contributions and withdrawals up to the owner's local today. Archiving closes the goal to subsequent changes and keeps its ordered history readable. The target date is informational.

Saved = contributions − withdrawals. Progress = saved × 100 / target, displayed to two decimal places without a cap. Remaining = max(0, target − saved). Completion follows saved ≥ target after every change. A completed goal still accepts contributions and withdrawals. Use the current accumulated amount for the withdrawal limit. Within one transaction lock the owned goal, check the version and archive state, sum entries, validate the withdrawal and append an entry. The same lock serializes other mutations. Preserve positive entry magnitudes and explicit directions.

These allocations have no account or transaction links. They never affect account balances, net worth, income, expense totals, budgets or cash flow. Automatic contributions and spending goals are outside this delivery. See DECISION.M04 and ARCH.API.
<!-- END_SECTION: FEATURE.GOALS.LOGIC -->
