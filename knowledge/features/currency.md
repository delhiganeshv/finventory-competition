<!-- SECTION: FEATURE.CURRENCY.LOGIC -->
# Multi-currency conversion

Keywords: currency, FX, exchange rate, INR, reporting, historical rate, conversion
Dependencies: CORE.FINANCE

M05-T01 implements M05-D01. The account currency picker uses supported ISO 4217 monetary units and defaults to the reporting currency. An opening fixes the denomination. Preserve the INR default and use the owner's reporting preference for converted totals. Rates and prices are manual.

Under Investments > Exchange rates, enter destination units for **one source unit**. GET /api/v1/exchange-rates returns the owner's observations ordered by effective date then ID descending. PUT the same path with source, target, date and a positive decimal string rate to insert or correct a pair for one day through owner-local today. Use the newest direct observation on or before the business date. Enter a separate observation for each direction. Same currency uses identity. Rates allow 15 integer and 15 fractional digits. Round each settlement once to the target currency's minor units (maximum four places, HALF_UP). Reject zero settlements, invalid precision and amounts outside NUMERIC(19,4).

A TRANSFER may supply an actual rate and optionally destinationAmount. Validate that the rounded source amount times the rate agrees with the supplied credit. Without a rate, look up the actual date, expected date or owner-local today in that order. Reject missing execution FX. Freeze the selected terms on the event, including outstanding drafts. Each position and individual history uses its own signed leg. Versioned financial edits replace the pair atomically. Voiding deactivates both legs. Credit card repayments keep their single-currency rule.

Dashboard and report responses add converted cash, ordinary income and net expenses in the reporting currency. Cash uses current grouped signed account positions. Posted ordinary flows retain the rate to the then reporting currency when available. A financial edit can recalculate it. For legacy rows, unquoted postings or a changed reporting currency, resolve the observation as of the event date. A missing rate makes the affected total unavailable, with pair and date in missing. Original charts and budgets retain their single-currency comparisons. Never treat a second leg or trade as an ordinary flow. Manual corrections affect current valuations independently of posted effects.
<!-- END_SECTION: FEATURE.CURRENCY.LOGIC -->
