<!-- SECTION: FEATURE.ACCOUNTS.OVERVIEW -->
# Accounts and opening balances

Keywords: accounts, bank, cash, wallet, credit card, investment account, archive, transfer
Dependencies: CORE.FINANCE, CORE.VALIDATION

M02-T01 implements the account schema and position queries (ARCH.DATABASE). M02-T02 implements M02-D02 in `AccountController`, `AccountService`, `AccountEffectRepository` and `frontend/src/features/accounts/`. Protected /accounts and /accounts/:id support active and archived lists, details, history, creation, metadata edits, opening corrections and confirmed archive/restore. Account creation is optional during onboarding. Collect name, type (`BANK`, `CASH`, `WALLET`, `CREDIT_CARD` or `INVESTMENT`), currency, opening balance and opening date. Default to the reporting currency, zero and today in the configured timezone. Icon and color are optional, as is a credit limit for credit cards. Accounts are owner-scoped manual records. Collect only necessary display fields and warn against sensitive identifiers in free text per DECISION.PRIVACY.

The account status navigation remains visible while switching lists. When the list is empty, the empty message is centered across the available content area.

Create one POSTED OPENING_BALANCE event and effect atomically with the account, including at zero. The event stores the magnitude. The effect stores the signed position. Exclude openings from ordinary income and spending. Sum posted effects once per currency across active and archived accounts. Negative card positions are amounts owed and positive positions are credits. Investment balances track uninvested cash. M03-T01 posts card repayments through FEATURE.TRANSACTIONS.LOGIC. Investment positions are in FEATURE.INVESTMENTS.OVERVIEW.

The mandatory opening fixes type and currency immediately. Metadata PUT replaces name, optional icon, color and creditLimit. Opening correction replaces the original event date, magnitude and signed effect together and advances the account version. Any ordinary effect makes correction a 409, including when the current balance is zero. General historical edits follow in M03. Date limits follow CORE.DATES.

Archive preserves non-zero positions and all history. The UI warns and confirms before archival. Restore reopens the account to new postings. See CORE.VALIDATION for the locking contract. No physical deletion or new posting endpoint ships in M02-T02.

**Account payloads.** Under /api/v1/accounts, create accepts name (1–80 characters, trimmed, no control characters), type, currency (uppercase Java currency with monetary units), openingBalance and openingDate. Optional icon values are bank, cash, wallet, card and chart. Color is a six-digit #RRGGBB string. Optional creditLimit is non-negative and card-only. Monetary inputs are decimal strings with up to 15 integer digits and at most the currency fraction digits capped at four. Dates are ISO local dates through today. Responses include id, version, archived, balance, openingBalance, openingDate, canCorrectOpening and projectedBalance. Any retained non-opening effect blocks opening correction, including outstanding and cancelled records. The client retains an uncertain creation key in the open dialog for an explicit same-input retry. Closing the draft ends that operation. The API returns current state on replay even after edits.

**Paging.** GET the collection for active accounts in ascending ID order or use archived=true for archived accounts. The response contains items, page, size, totalElements and totals (currency and signed balance across both states and all pages). GET /{id} for a single resource. GET /{id}/transactions returns posted activity with items, page, size and totalElements by descending transaction date then event ID. Entries contain id, kind, status, date, amount, signedAmount and currency. See ARCH.API for action paths, retry responses and pagination defaults.
<!-- END_SECTION: FEATURE.ACCOUNTS.OVERVIEW -->
