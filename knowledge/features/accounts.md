<!-- SECTION: FEATURE.ACCOUNTS.OVERVIEW -->
# Accounts and opening balances

Keywords: accounts, bank, cash, wallet, credit card, investment account, archive, transfer
Dependencies: CORE.FINANCE, CORE.VALIDATION

Status: planned. Competition core covers multiple bank, cash, digital wallet, credit card and investment accounts. Configure name, icon, color, currency and opening balance. Users can view balances and transaction history, transfer between accounts, edit and archive accounts. Account-level visual refinements follow.

Approved financial rules: capture the opening amount and date as an opening event excluded from income/expense. A credit card is a signed liability position and may show a separate optional credit limit. Purchases are expenses and repayments are transfers. Investment account cash and holdings are tracked separately. Archived accounts retain history. Negative balances are permitted; the account currency cannot change after financial history exists. Accounts are logical manual tracking records. Collect only necessary display fields and warn against sensitive identifiers in free text.

Planned model is an owner-scoped account with its currency and linked transaction effects. The account service derives positions from posted effects (FEATURE.TRANSACTIONS.LOGIC). No implementation locations exist yet.
<!-- END_SECTION: FEATURE.ACCOUNTS.OVERVIEW -->
