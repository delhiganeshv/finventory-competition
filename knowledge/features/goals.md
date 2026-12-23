<!-- SECTION: FEATURE.GOALS.LOGIC -->
# Financial goal tracking

Keywords: goals, savings, spending, contribution, withdrawal, target, completion
Dependencies: CORE.FINANCE, FEATURE.TRANSACTIONS.LOGIC

Status: planned. Create savings and spending goals with target amount and date. Support manual or transaction-linked contributions, visual progress, contribution history, withdrawals/adjustments and marking complete. Goal reminders are follow-on work. These tracking capabilities are otherwise proposed competition core.

Proposed rule: a goal tracks earmarked progress. A standalone contribution allocates existing savings and is not an additional cash movement. Explicit cash movement requires a linked transaction. A spending goal can link qualifying expenses. Retain contribution events and references. A ₹1,000 transfer linked to a savings goal increases progress ₹1,000, with the transfer as the sole cash event. Goal and contribution records are planned; exact workflow constraints remain to be defined during module design.
<!-- END_SECTION: FEATURE.GOALS.LOGIC -->
