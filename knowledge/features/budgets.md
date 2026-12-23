<!-- SECTION: FEATURE.BUDGETS.OVERVIEW -->
# Budget management and periods

Keywords: budget, limits, category, recurring, weekly, monthly, yearly, history
Dependencies: FEATURE.BUDGETS.LOGIC

Status: planned. Create multiple budgets with daily, weekly, monthly, yearly and custom periods, recurring or one-time. Support overall and category-specific spending limits, automatic or manual transaction associations, remaining amount, utilization percentage, previous periods and warnings near or over limits.

The planned P0 delivery includes monthly recurring and one-time budgets, overall/category limits, automatic/manual associations, progress and threshold warnings. Daily, weekly, yearly and custom recurrence and period-history controls are requested follow-on work.
<!-- END_SECTION: FEATURE.BUDGETS.OVERVIEW -->

<!-- SECTION: FEATURE.BUDGETS.LOGIC -->
# Budget calculations and matching

Keywords: budget, calculation, spending, utilization, overlap, refunds, remaining
Dependencies: CORE.FINANCE, CORE.DATES, FEATURE.TRANSACTIONS.LOGIC

Status: planned P0; detailed budget rules below remain proposed for module design. Budget entities hold rules, periods and spending limits. Usage derives from eligible posted spending. Automatic matching uses the budget period, category and configured account criteria. Manual association or exclusion overrides automatic matching for that budget. A transaction can match overlapping budgets but is counted once within each. Applicable refunds reduce spending. Pending transactions and transfers are excluded from posted spending.

Remaining equals the limit less applicable spending. Utilization is spending divided by the limit as a percentage when defined. Show absolute remaining/over-limit amounts and approaching/exceeded warnings. Use the shared business-date rules for periods. Reconcile past affected periods after transaction changes.

Exact warning thresholds, allowed limit values and period-boundary/recurrence details remain for module design. No budget API or schema exists yet.
<!-- END_SECTION: FEATURE.BUDGETS.LOGIC -->
