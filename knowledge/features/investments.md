<!-- SECTION: FEATURE.INVESTMENTS.OVERVIEW -->
# Investment portfolio functionality

Keywords: investments, stocks, mutual funds, ETF, cryptocurrency, gold, deposits, PPF, EPF, NPS, SIP, holdings
Dependencies: FEATURE.INVESTMENTS.CALCULATIONS

Status: planned. Track stocks, mutual funds, ETFs, cryptocurrency, gold, fixed deposits, recurring deposits, PPF, EPF, NPS and custom assets manually. Provide portfolio overview, buy/sell transactions, quantity/acquisition price, manual current prices, current and invested amount, realized/unrealized gains, absolute returns and XIRR where applicable, dividend/interest, allocation, SIP and history.

P1 includes manual holdings, buy/sell events, asset types, manual prices, cost/value, returns and allocation. SIP, XIRR, income events and advanced performance are follow-on. External market-price integration is explicitly optional.
<!-- END_SECTION: FEATURE.INVESTMENTS.OVERVIEW -->

<!-- SECTION: FEATURE.INVESTMENTS.CALCULATIONS -->
# Investment valuation and return calculations

Keywords: investment, calculation, cost basis, weighted average, FIFO, valuation, XIRR, profit, loss
Dependencies: CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC

Status: planned P1; investment policy accepted in D5. Investment account balances represent uninvested cash. Holdings are valued separately at the latest available price. Use weighted-average acquisition cost for portfolio tracking. Include acquisition fees in cost, deduct selling fees from proceeds and prevent selling beyond available holdings. Retain asset, trade, price observation and income events, acquisition currency, purchase quantity, unit price, fees and dates. Use higher decimal precision for quantities and prices than displayed currency amounts.

Cash used for investment acquisition reduces the account balance while holdings increase; acquisition principal is distinct from ordinary spending. Calculate portfolio invested amount and current value, realized/unrealized profit or loss and absolute returns using the agreed cost policy. Implement fee treatment according to the approved cost policy. Keep holdings separate from account cash in net worth. Manual prices and valuations are supported. Statutory tax calculation and investment recommendations are outside the MVP. For XIRR use dated acquisition/disposal/distribution flows and terminal market value as of a stated date. Display unavailable when inputs do not support a valid solution. Indicate stale/manual prices and missing return data.

Use trade execution as explicit API operation (ARCH.API). No implementation exists. See DECISION.INVESTMENT_DEBT for the cost policy decision.
<!-- END_SECTION: FEATURE.INVESTMENTS.CALCULATIONS -->
