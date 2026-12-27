<!-- SECTION: FEATURE.REPORTS.OVERVIEW -->
# Reports and analytics

Keywords: reports, analytics, charts, trends, income, expense, net worth, allocation, subscriptions
Dependencies: CORE.FINANCE, FEATURE.CURRENCY.LOGIC

M04-T02 implements the authenticated Reports screen and GET /api/v1/reports. Select the current month (default), previous month, current year or inclusive custom dates. Presets use the owner's timezone. The selector starts with the reporting currency and includes owned account currencies and budget currencies in the selected months. Each view uses one original currency across all accounts, including archived accounts and categories.

Income, gross expenses, refunds, net expenses and net cash flow use CORE.FINANCE. Monthly bars include zero months in order. Only dates inside the selected range contribute to the first and last buckets. The amounts table provides exact figures. A category's share is its signed net expenses divided by positive period net expenses, multiplied by 100 and rounded half up to two places. Refunds may yield negative shares or shares over 100%. Show amounts alone when the denominator is zero or negative.

Budget cards compare each configured limit for every calendar month the selection touches, including all days of partial endpoint months. Overall and exact-category limits are independent comparisons. See FEATURE.BUDGETS.LOGIC. Empty months can still have allocations. Goals affect only their virtual history.

Account-specific filtering, historical net worth, subscriptions and advanced debt analytics remain planned. See DECISION.M04 and ARCH.API.

M05-T01 adds an independent reporting-currency summary to Reports and Dashboard. See FEATURE.CURRENCY.LOGIC. Holdings and trade performance appear in Investments. Purchases and sales do not enter ordinary flows or monthly spending.

M05-T02 shares the current consolidated position with Dashboard. Realized investment results are cumulative through today and unrealized gains use current holdings. Neither enters ordinary period income. Period interest paid and received are components of expense and income, converted at the posting snapshot or the applicable dated fallback. The original cash currency, posting date and interest category drive activity charts, reports and monthly budget comparisons. Loan proceeds, principal payments, trade cash and valuation changes are excluded from these flows.
<!-- END_SECTION: FEATURE.REPORTS.OVERVIEW -->
