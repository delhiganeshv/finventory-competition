<!-- SECTION: FEATURE.INVESTMENTS.OVERVIEW -->
# Investment portfolio functionality

Keywords: investments, stocks, mutual funds, ETF, cryptocurrency, gold, deposits, PPF, EPF, NPS, SIP, holdings
Dependencies: FEATURE.INVESTMENTS.CALCULATIONS

M05-T01 provides the protected Investments page, with portfolio, allocation by type, history and manual FX. Track stocks, mutual funds, ETFs, cryptocurrency, bonds and other assets. Use only a descriptive name, optional symbol, type and denomination. Manual observations retain an effective date. Closed holdings keep trade and void history. Acquisition costs, quantity, price, gains, cash settlements and execution rates remain visible in original units. XIRR, recurring orders, automated data and income events are deferred.

Authenticated GET /api/v1/investments returns one owner portfolio snapshot by name and ID with newest trades first. POST creates an asset. PUT /investments/{id} uses the displayed version for metadata changes in the original denomination. PUT /investments/{id}/prices sets or corrects a positive price for one day. POST /investments/{id}/trades accepts an Idempotency-Key UUID, side BUY or SELL, accountId, date, quantity, unitPrice, fees and optional execution rate. Use decimal strings and owner-local calendar days. Void through the versioned transaction endpoint and re-enter to correct a trade. See ARCH.API and FEATURE.INVESTMENTS.CALCULATIONS.
<!-- END_SECTION: FEATURE.INVESTMENTS.OVERVIEW -->

<!-- SECTION: FEATURE.INVESTMENTS.CALCULATIONS -->
# Investment valuation and return calculations

Keywords: investment, calculation, cost basis, weighted average, FIFO, valuation, XIRR, profit, loss
Dependencies: CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC

M05-D02 implements D5. Serialize writes on the owned asset and active funding account. Check opening and trade dates, stock available at each disposal and current cash for purchases. Use a single posted ledger event with trade details and a signed account effect in one database transaction. Buy debits settlement cash and sell credits it. Keep credit cards out of trading. FX runs from asset currency to account currency per FEATURE.CURRENCY.LOGIC. Preserve units and unit prices up to 12 fractional digits. Round gross plus buy fees or gross less sale fees to asset money, then convert the settlement for cash. Fees use asset currency.

Replay posted trades by date then ID. For buys add units and acquisition cost. For sales allocate the cost pool times units sold divided by units held with 40 fractional places internally. Consume the whole residual pool on final sale. Realized gain equals settlement less disposed cost. A backdated sale or void that leaves a negative position at any point rolls back. Corrections replay later allocations using the retained trade records. Cash is always derived from original signed effects.

Market value equals remaining units times the latest dated manual price. Unrealized gain equals market value less remaining cost. An open asset with a missing price or conversion makes aggregate valuation and allocation unavailable. A closed position has zero units, cost and value. Show price dates. Convert open values and cost at present rates and realized gains at sale-date rates, retaining captured reporting rates. Allocation percentages divide each asset class's reporting value by positive complete portfolio value. Cash, budgets, goals and ordinary cash flows exclude security valuations. M05-T02 adds market value to consolidated assets once, independently of signed funding balances.
<!-- END_SECTION: FEATURE.INVESTMENTS.CALCULATIONS -->
