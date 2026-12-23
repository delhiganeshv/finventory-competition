<!-- SECTION: FEATURE.DEBTS.LOGIC -->
# Borrowing, lending and settlement

Keywords: debts, borrowed, lent, principal, interest, fees, repayments, collection, receivable, liability
Dependencies: CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC

Status: planned. Track borrowed/lent money, outstanding balance, due date, partial repayments and collections, and repayment history. Debt tracking is P1. Debt and payment automation refinements are deferred.

Planned model: debts track direction, original principal, necessary counterparty display name and due date. Origination affects cash and creates a receivable or liability. Settlement changes cash consistently with the direction and reduces outstanding principal. Separate interest/fees from principal in cash-flow reporting. Link settlement events to their cash effects and prevent principal repayments or collections beyond outstanding principal unless split into interest/fees. Include each liability or receivable once in net worth. Borrowing ₹5,000 then repaying ₹1,000 principal leaves ₹4,000 outstanding without recognizing principal as ordinary income or expense.

No implementation exists. Explicit settlement operations are planned under ARCH.API.
<!-- END_SECTION: FEATURE.DEBTS.LOGIC -->
