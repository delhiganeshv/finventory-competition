package com.personalfinance.service;

import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.repository.DebtRepository;
import com.personalfinance.repository.GoalRepository;
import com.personalfinance.security.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.HashMap;

@Service
@Transactional
public class ReminderService {
    private final JdbcTemplate db;
    private final AuthenticatedUser owner;
    private final TransactionService transactions;
    private final BudgetService budgets;
    private final DebtRepository debts;
    private final GoalRepository goals;

    public ReminderService(JdbcTemplate db, AuthenticatedUser owner, TransactionService transactions,
                           BudgetService budgets, DebtRepository debts, GoalRepository goals) {
        this.db = db;
        this.owner = owner;
        this.transactions = transactions;
        this.budgets = budgets;
        this.debts = debts;
        this.goals = goals;
    }

    public record Settings(@NotNull @Min(0) @Max(90) Integer leadDays,
                           @NotNull @Min(1) @Max(100) Integer budgetPercent) {}
    public record Notice(long id, String kind, long entityId, LocalDate dueDate, String title, String message,
                         boolean seen, Long transactionId) {}
    public record Inbox(Settings settings, long unread, List<Notice> items) {}

    public void configure(Settings settings) {
        db.update("update user_preferences set lead_days=?,budget_percent=?,reminder_check=null where user_id=?",
                settings.leadDays(), settings.budgetPercent(), owner.id());
    }

    private Settings settings(long user) {
        return db.queryForObject("select lead_days,budget_percent from user_preferences where user_id=?",
                (row, i) -> new Settings(row.getInt(1), row.getInt(2)), user);
    }

    @Transactional(readOnly = true)
    public Inbox inbox(int page) {
        long user = owner.id();
        var notices = db.query("""
                select n.*,e.id as transaction_id from notifications n left join transaction_events e
                  on n.kind='RULE' and e.user_id=n.user_id and e.rule_id=n.entity_id and e.scheduled_date=n.due_date
                where n.user_id=? and not n.dismissed order by n.id desc limit 30 offset ?
                """, (rs, i) -> new Notice(rs.getLong("id"), rs.getString("kind"), rs.getLong("entity_id"),
                rs.getObject("due_date", LocalDate.class), rs.getString("title"), rs.getString("message"),
                rs.getBoolean("seen"), rs.getObject("transaction_id", Long.class)), user, page * 30L);
        long unread = db.queryForObject("""
                select count(*) from notifications where user_id=? and not seen and not dismissed
                """, Long.class, user);
        return new Inbox(settings(user), unread, notices);
    }

    public void mark(long id, boolean dismiss) {
        if (db.update("update notifications set seen=true,dismissed=(dismissed or ?) where user_id=? and id=?",
                dismiss, owner.id(), id) == 0) throw new ResourceNotFoundException();
    }

    public void readAll() {
        db.update("update notifications set seen=true where user_id=? and not seen", owner.id());
    }

    private void notify(long user, String kind, long id, LocalDate due, String title, String message) {
        db.update("""
                insert into notifications(user_id,kind,entity_id,due_date,title,message)
                values (?,?,?,?,?,?) on conflict do nothing
                """, user, kind, id, due, title, message);
    }

    public boolean scanNext() {
        var users = db.queryForList("""
                select user_id from user_preferences where onboarding_completed
                 and (reminder_check is null or reminder_check < current_timestamp - interval '15 minutes')
                 order by reminder_check nulls first,user_id limit 1 for update skip locked
                """, Long.class);
        if (users.isEmpty()) return false;
        scan(users.getFirst());
        return true;
    }

    public void refresh() {
        scan(owner.id());
    }

    void scan(long user) {
        var today = transactions.today(user);
        var options = settings(user);
        var until = today.plusDays(options.leadDays());
        // The rule/date identity survives generation. Edited due dates are still the same occurrence.
        db.update("""
                insert into notifications(user_id,kind,entity_id,due_date,title,message)
                select user_id,'RULE',id,next_date,title,'Recurring transaction due'
                from recurring_rules where user_id=? and state='ACTIVE' and next_date<=?
                union all
                select user_id,case when rule_id is null then 'TRANSACTION' else 'RULE' end,
                    coalesce(rule_id,id),coalesce(scheduled_date,expected_date),title,'Payment awaiting review'
                from transaction_events where user_id=? and status in ('PENDING','UPCOMING') and expected_date<=?
                on conflict do nothing
                """, user, until, user, until);
        var balances = new HashMap<Long, BigDecimal>();
        for (var position : debts.positions(user, null)) balances.put(position.getId(), position.getOutstanding());
        for (var debt : debts.findByUserIdOrderByIdDesc(user)) {
            var due = debt.getDueDate();
            if (due != null && !due.isAfter(until) && balances.getOrDefault(debt.getId(), BigDecimal.ZERO).signum() > 0) {
                notify(user, "DEBT", debt.getId(), due, debt.getTitle(),
                        debt.isBorrowed() ? "Repayment due" : "Collection due");
            }
        }
        for (int page = 0; ; page++) {
            var progress = goals.list(user, false, PageRequest.of(page, 100));
            for (var row : progress) {
                var goal = row.getGoal();
                var due = goal.getTargetDate();
                if (due != null && !due.isAfter(until)
                        && (row.getSaved() == null || row.getSaved().compareTo(goal.getTarget()) < 0)) {
                    notify(user, "GOAL", goal.getId(), due, goal.getName(), "Savings goal deadline");
                }
            }
            if (!progress.hasNext()) break;
        }
        var month = YearMonth.from(today);
        for (int page = 0; ; page++) {
            var limits = budgets.month(user, month.toString(), PageRequest.of(page, 100));
            for (var limit : limits.items()) {
                var threshold = new BigDecimal(limit.amount()).multiply(BigDecimal.valueOf(options.budgetPercent()));
                if (new BigDecimal(limit.utilized()).movePointRight(2).compareTo(threshold) >= 0) {
                    notify(user, "BUDGET", limit.id(), month.atDay(1),
                            limit.categoryName() == null ? "Overall budget" : limit.categoryName(),
                            "Reached " + options.budgetPercent() + "% of the monthly limit");
                }
            }
            if (limits.items().size() < 100) break;
        }
        db.update("update user_preferences set reminder_check=current_timestamp where user_id=?", user);
    }
}
