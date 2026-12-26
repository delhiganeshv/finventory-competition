<!-- SECTION: FEATURE.ACCOUNTS.OVERVIEW -->
# Accounts and opening balances

Keywords: accounts, bank, cash, wallet, credit card, investment account, archive, transfer
Dependencies: CORE.FINANCE, CORE.VALIDATION

M02-T01 implements the account schema and position queries (ARCH.DATABASE). M02-D02 management workflows are planned. Account creation is optional during onboarding. Collect name, type (`BANK`, `CASH`, `WALLET`, `CREDIT_CARD` or `INVESTMENT`), currency, opening balance and opening date. Default to the reporting currency and a zero opening balance. Icon and color are optional, as is a credit limit for credit cards. Accounts are owner-scoped manual records. Collect only necessary display fields and warn against sensitive identifiers in free text per DECISION.PRIVACY.

Create the account, opening event and signed effect in one transaction, even for a zero opening. Exclude openings from income and expenses. Derive balances per ARCH.DATABASE. Allow negative positions. Credit card debt is negative, purchases are expenses and repayments are transfers (M03). Track investment cash separately from holdings.

Keep currency and type fixed once financial history exists. Allow corrections to the opening balance and date. Once ordinary transactions exist, correct the opening through M03 atomic editing and respect the date bounds in CORE.DATES.

Allow account edits, archive and restore without physical deletion. Warn and require confirmation to archive a non-zero balance. Keep archived accounts in history, financial positions and net worth. Reject new transactions while archived. See CORE.VALIDATION for concurrent writes and FEATURE.TRANSACTIONS.OVERVIEW for account history. Further visual refinements follow M02.
<!-- END_SECTION: FEATURE.ACCOUNTS.OVERVIEW -->
