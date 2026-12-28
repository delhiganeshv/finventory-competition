package com.personalfinance.service;

import com.personalfinance.model.MonetaryAmount;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static com.personalfinance.service.BackupService.require;
import static com.personalfinance.service.CurrencyService.round;

/** Cross-row invariants which table constraints cannot express. All checks run before commit. */
final class BackupReconciliation {
    private BackupReconciliation() {}

    static void verify(JdbcTemplate db, long user) {
        reject(db, user, """
                select a.id from accounts a left join account_effects f on a.id=f.account_id
                  left join transaction_events e on f.transaction_id=e.id
                where a.user_id=? group by a.id
                having count(*) filter(where e.kind='OPENING_BALANCE')<>1
                  or min(e.transaction_date)<min(e.transaction_date) filter(where e.kind='OPENING_BALANCE')
                """);
        reject(db, user, """
                select e.id from transaction_events e left join account_effects f on e.id=f.transaction_id
                  left join accounts a on a.id=f.account_id
                where e.user_id=? group by e.id
                having count(f.id)<>case when e.kind in ('TRANSFER','CREDIT_CARD_REPAYMENT') then 2 else 1 end
                  or count(*) filter(where f.currency=e.currency and f.signed_amount=case
                    when e.kind='OPENING_BALANCE' then sign(f.signed_amount)*e.amount
                    when e.kind in ('INCOME','REFUND','BORROW','COLLECT','SELL') then e.amount
                    else -e.amount end and abs(f.signed_amount)=e.amount)<>1
                  or (e.kind='OPENING_BALANCE' and e.status<>'POSTED')
                  or (e.kind in ('TRANSFER','CREDIT_CARD_REPAYMENT') and e.amount<=0)
                  or (e.kind='EXPENSE' and e.category_id is null)
                  or (e.kind in ('INCOME','EXPENSE','REFUND') and e.amount<=0)
                  or (e.kind in ('TRANSFER','CREDIT_CARD_REPAYMENT') and
                    (count(*) filter(where f.signed_amount=coalesce(e.destination_amount,
                       case when e.currency=f.currency then e.amount else 0 end)
                       and f.currency=coalesce(e.destination_currency,f.currency)
                       and (a.type='CREDIT_CARD')=(e.kind='CREDIT_CARD_REPAYMENT'))<>1
                     or bool_or(f.signed_amount<0 and a.type='CREDIT_CARD')))
                """);
        reject(db, user, """
                select e.id from transaction_events e join transaction_events o on e.original_expense_id=o.id
                  join account_effects f on f.transaction_id=e.id join account_effects a on a.transaction_id=o.id
                where e.user_id=? group by o.id,e.id
                having o.kind<>'EXPENSE' or e.category_id<>o.category_id or e.transaction_date<o.transaction_date
                  or bool_or(f.account_id<>a.account_id) or (e.status='POSTED' and o.status<>'POSTED')
                union all
                select min(id) from transaction_events where user_id=? and kind='REFUND' and status='POSTED'
                group by original_expense_id having sum(amount)>(select amount from transaction_events where id=original_expense_id)
                """, user);
        reject(db, user, """
                select d.id from debts d left join transaction_events e on e.debt_id=d.id and e.status='POSTED'
                where d.user_id=? group by d.id having
                  count(*) filter(where e.kind=case when d.borrowed then 'BORROW' else 'LEND' end
                    and e.principal=d.principal and e.transaction_date=d.start_date)<>1
                  or bool_or(e.transaction_date<d.start_date or d.borrowed<>(e.kind in ('BORROW','REPAY')))
                  or sum(e.principal)>2*d.principal
                """);
        reject(db, user, """
                select e.id from transaction_events e join recurring_rules r on r.id=e.rule_id
                  where e.user_id=? and (r.last_date is null or e.scheduled_date>r.last_date)
                union all
                select r.id from recurring_rules r where r.user_id=? and r.last_date is not null and not exists
                  (select 1 from transaction_events e where e.rule_id=r.id and e.scheduled_date=r.last_date)
                """, user);
        reject(db, user, """
                select e.id from transaction_events e
                  where e.user_id=? and (
                    (e.kind not in ('TRANSFER','CREDIT_CARD_REPAYMENT') and e.destination_amount is not null)
                    or (e.kind not in ('BUY','SELL') and
                      (e.quantity is not null or e.asset_currency is not null or e.unit_price is not null
                        or e.fees is not null or e.trade_amount is not null))
                    or (e.status='POSTED' and e.kind in ('TRANSFER','CREDIT_CARD_REPAYMENT')
                      and e.destination_amount is null and exists
                      (select 1 from account_effects a where a.transaction_id=e.id and a.currency<>e.currency))
                    or (e.kind in ('BORROW','LEND','REPAY','COLLECT','BUY','SELL') and exists
                      (select 1 from account_effects f join accounts a on a.id=f.account_id
                       where f.transaction_id=e.id and a.type='CREDIT_CARD')))
                """);
        reject(db, user, """
                select c.id from categories c join categories p on c.parent_id=p.id
                  where c.user_id=? and (p.parent_id is not null or (p.archived and not c.archived))
                """);
        reject(db, user, """
                select g.id from savings_goals g join goal_entries e on g.id=e.goal_id where g.user_id=?
                  group by g.id having sum(case when e.kind='WITHDRAWAL' then -e.amount else e.amount end)<0
                """);
        db.query("""
                select amount,currency,start_date,next_date,frequency from recurring_rules where user_id=?
                """, rs -> {
            MonetaryAmount.validate(rs.getBigDecimal("amount").stripTrailingZeros(), rs.getString("currency"));
            var start = rs.getDate("start_date").toLocalDate();
            var next = rs.getDate("next_date");
            var frequency = com.personalfinance.pojo.request.RuleRequest.Frequency.valueOf(rs.getString("frequency"));
            if (next != null) {
                var due = next.toLocalDate();
                require(due.equals(start) || RecurringService.following(start, due.minusDays(1), frequency).equals(due));
            }
        }, user);
        db.query("""
                select e.*,d.currency debt_currency from transaction_events e
                left join debts d on e.debt_id=d.id where e.user_id=?
                """, rs -> {
            String currency = rs.getString("currency");
            var amount = rs.getBigDecimal("amount");
            require(amount.signum() >= 0);
            var date = rs.getDate("transaction_date");
            if (date != null) require(date.toLocalDate().getYear() >= 1);
            var rate = rs.getBigDecimal("applied_rate");
            for (var column : java.util.List.of("applied_rate", "reporting_rate", "quantity", "unit_price")) {
                var value = rs.getBigDecimal(column);
                if (value != null) require(value.signum() > 0);
            }
            MonetaryAmount.validate(amount.stripTrailingZeros(), currency);
            if (rs.getBigDecimal("destination_amount") != null) {
                equal(round(amount.multiply(rate), rs.getString("destination_currency")), rs.getBigDecimal("destination_amount"));
            }
            if (rs.getObject("investment_id") != null) {
                var gross = rs.getBigDecimal("quantity").multiply(rs.getBigDecimal("unit_price"));
                var fees = rs.getBigDecimal("fees");
                var net = "BUY".equals(rs.getString("kind")) ? gross.add(fees) : gross.subtract(fees);
                var settlement = round(net, rs.getString("asset_currency"));
                equal(settlement, rs.getBigDecimal("trade_amount"));
                equal(round(settlement.multiply(rate), currency), amount);
            }
            if (rs.getObject("debt_id") != null) {
                var principal = rs.getBigDecimal("principal");
                var interest = rs.getBigDecimal("interest");
                MonetaryAmount.validate(principal.stripTrailingZeros(), rs.getString("debt_currency"));
                MonetaryAmount.validate(interest.stripTrailingZeros(), rs.getString("debt_currency"));
                equal(round(principal.add(interest).multiply(rate), currency), amount);
                equal(amount.subtract(round(principal.multiply(rate), currency)), rs.getBigDecimal("cash_interest"));
            }
        }, user);
    }

    private static void equal(BigDecimal expected, BigDecimal actual) {
        require(expected.compareTo(actual) == 0);
    }

    private static void reject(JdbcTemplate db, long user, String query, Object... more) {
        var params = new Object[more.length + 1];
        params[0] = user;
        System.arraycopy(more, 0, params, 1, more.length);
        require(!db.queryForObject("select exists (" + query + ")", Boolean.class, params));
    }
}
