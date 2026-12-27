<!-- SECTION: FEATURE.DASHBOARD.OVERVIEW -->
# Dashboard metrics and widgets

Keywords: dashboard, net worth, balance, widgets, filters, spending, upcoming
Dependencies: CORE.FINANCE, FEATURE.CURRENCY.LOGIC

M03-T07 and M03-T08 implement the protected dashboard under M03-D13 and M03-D14. The API uses a repeatable-read PostgreSQL snapshot. AccountEffectRepository reuses Accounts positions. DashboardRepository groups owner events by date bucket, kind and category in SQL. DashboardService folds these exact sums into cards and both charts. See CORE.FINANCE and ARCH.API.

- Choose one currency at a time. The reporting currency is first and can have zero accounts. Other options reflect the owner's original account currencies. An additional reporting-currency summary follows FEATURE.CURRENCY.LOGIC.
- Current assets, liabilities, net worth and each account's actual and projected balances include archived positions. These, the five latest posted transactions (excluding openings, newest actual date then ID) and pending/upcoming activity (expected date then newest ID, undated last) are independent of period selection. Each movement has one preview.
- The selected dates govern income, gross expenses, refunds, net expenses, Net Income, series and categories. Show active days for up to 62 days, active months through 731 days, then active years. Bucket start denotes the calendar grouping. Only dates inside the range contribute. Signed bars expose refund-only periods and exact values. Categories retain identity across archive.
- Return zero monetary strings and empty lists for an empty owner. Cancel superseded reads. Provide loading, retry, empty and range validation states. Account links preserve archive state. Activity links open the owner-checked detail dialog.

Goals, subscriptions, historic net worth, customization and advanced forecasting remain deferred. M03-T09 uses integration assertions for reconciliation. See ARCH.TESTING.

M05-T02 shows reporting-currency assets, liabilities and net worth above the selected currency breakdown. Include outstanding lent and borrowed principal and open investment values per CORE.FINANCE. Use one repeatable-read snapshot. Null represents an unavailable total. Identify missing direct pairs and valuation dates or unpriced holdings. Keep independently known totals visible. Activity previews show the combined cash posting once. Interest belongs to the selected period.
<!-- END_SECTION: FEATURE.DASHBOARD.OVERVIEW -->
