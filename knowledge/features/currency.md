<!-- SECTION: FEATURE.CURRENCY.LOGIC -->
# Multi-currency conversion

Keywords: currency, FX, exchange rate, INR, reporting, historical rate, conversion
Dependencies: CORE.FINANCE

Status: planned. Support accounts and transactions in different currencies, selectable preferred reporting currency, INR default, manual and API-integrated exchange rates and converted dashboard aggregates. Preserve original amounts/currencies and historical exchange rates. Proposed core uses manual historical FX with automatic rate integration as requested follow-on work.

Proposed default: value current balances and holdings using current recorded rates, and cash-flow history using the dated effective rate. Store observations by currency pair/effective date for alternate reporting currencies when available. Expose missing rates, source/as-of dates and conversion coverage. A cross-currency transfer retains both original account amounts and the applied conversion through edits, exports and reports.

Other priority currencies and rate provider are unresolved. No FX table or integration exists yet.
<!-- END_SECTION: FEATURE.CURRENCY.LOGIC -->
