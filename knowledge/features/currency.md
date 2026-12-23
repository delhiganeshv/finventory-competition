<!-- SECTION: FEATURE.CURRENCY.LOGIC -->
# Multi-currency conversion

Keywords: currency, FX, exchange rate, INR, reporting, historical rate, conversion
Dependencies: CORE.FINANCE

Status: planned. Support accounts and transactions in different currencies, selectable preferred reporting currency, INR default, manual and API-integrated exchange rates and converted dashboard aggregates. Preserve original amounts/currencies and historical exchange rates. P1 multi-currency reporting uses approved manual historical exchange rates; currency-aware accounts, transactions and effects are part of the P0 foundation. Automatic rate integration is deferred.

Proposed default: value current balances and holdings using current recorded rates, and cash-flow history using the dated effective rate. Store observations by currency pair/effective date for alternate reporting currencies when available. Expose missing rates, source/as-of dates and conversion coverage. A cross-currency transfer retains both original account amounts and the applied conversion through edits, exports and reports.

Supported currency list, precision, rate selection and rounding specifics remain for module design. Use manual rates initially; an automatic provider is deferred. Prevent changing an account's currency after financial history exists. No FX table or integration exists yet.
<!-- END_SECTION: FEATURE.CURRENCY.LOGIC -->
