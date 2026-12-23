<!-- SECTION: FEATURE.TRANSACTIONS.OVERVIEW -->
# Transaction functionality and workflow

Keywords: transaction, income, expense, transfer, tags, suggestions, search, bulk, upcoming, subscriptions
Dependencies: FEATURE.TRANSACTIONS.LOGIC

Status: planned. The requested transaction types cover income, expenses, account transfers, upcoming and recurring transactions, subscriptions, borrowed and lent money, refunds and repayments.

Create, edit, duplicate and delete transactions, with custom titles, categories/subcategories, notes, tags, accounts and optional budget/goal links. Suggest previously used titles and categories. Filter by date, account, category, amount, type and tags, with search. Mark upcoming transactions paid and lent transactions collected. Support bulk selection, edit/deletion and mobile swipe/long-press with accessible ordinary actions.

Proposed competition core includes posted/upcoming income/expense, transfers, notes/tags, suggestions, search/filter, edit/duplicate/delete, manual budget/goal links and marking paid. Recurring form and subscription design, bulk operations, mobile gestures and refund/repayment shortcuts are follow-on refinements. Recurring generation and debt workflows have their own modules.
<!-- END_SECTION: FEATURE.TRANSACTIONS.OVERVIEW -->

<!-- SECTION: FEATURE.TRANSACTIONS.LOGIC -->
# Transaction model and posting rules

Keywords: transaction, ledger, posting, pending, transfer, refund, balance, deletion
Dependencies: CORE.FINANCE, CORE.VALIDATION, CORE.DATES

Status: planned model awaiting approval. A transaction event records kind, status, original amount and currency, business date, title, category, notes, tags and optional links. One or more signed account effects retain the exact amount in the affected account currency and applied conversion. Transfers have two effects, potentially in different currencies.

Pending and scheduled entries appear in upcoming activity. Posting applies their account effects once. Canceling an unposted event has no effect on balances. Voiding a posted event removes its financial effects while preserving history. Recalculate affected reporting periods and resolve linked contributions or settlements within the same database transaction. Reject changes that violate remaining holdings or debt constraints.

Use separate cash-flow classifications for opening balances, transfers, investment principal, debt principal and goal allocations. A refund linked to its original expense where available is a reversing expense on the refund date, including partial refunds. An INR transfer of ₹2,000 between accounts changes each balance once and leaves income/expense unchanged.

Planned API uses the transaction resource and explicit posting actions under ARCH.API. No entities, schema or endpoints have been implemented.
<!-- END_SECTION: FEATURE.TRANSACTIONS.LOGIC -->
