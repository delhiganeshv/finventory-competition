package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.pojo.request.CreateTransactionRequest;
import com.personalfinance.pojo.request.RuleRequest;
import com.personalfinance.pojo.request.RuleRequest.Frequency;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

@Service
@Transactional
public class RecurringService {
    private final JdbcTemplate db;
    private final AuthenticatedUser owner;
    private final TransactionService transactions;

    public RecurringService(JdbcTemplate db, AuthenticatedUser owner, TransactionService transactions) {
        this.db = db;
        this.owner = owner;
        this.transactions = transactions;
    }

    public record Rule(long id, String title, String type, String amount, String currency, long accountId,
                       String accountName, String categoryName, String destinationName,
                       Long categoryId, Long destinationAccountId, LocalDate startDate, LocalDate endDate,
                       Frequency frequency, boolean automatic, String state, LocalDate nextDate,
                       LocalDate lastDate, long version, String problem) {
        CreateTransactionRequest payment() {
            return new CreateTransactionRequest(type, title, amount, accountId, categoryId, destinationAccountId,
                    null, null, null, nextDate.toString(), null, null, null, null);
        }
    }

    private static final String RULES = """
            select r.*,a.name as account_name,c.name as category_name,d.name as destination_name
            from recurring_rules r join accounts a on a.user_id=r.user_id and a.id=r.account_id
            left join categories c on c.user_id=r.user_id and c.id=r.category_id
            left join accounts d on d.user_id=r.user_id and d.id=r.destination_id
            """;

    private static Rule rule(ResultSet row, int number) throws SQLException {
        return new Rule(row.getLong("id"), row.getString("title"), row.getString("kind"),
                decimal(row.getBigDecimal("amount")), row.getString("currency"), row.getLong("account_id"),
                row.getString("account_name"), row.getString("category_name"), row.getString("destination_name"),
                row.getObject("category_id", Long.class), row.getObject("destination_id", Long.class),
                row.getObject("start_date", LocalDate.class), row.getObject("end_date", LocalDate.class),
                Frequency.valueOf(row.getString("frequency")), row.getBoolean("automatic"), row.getString("state"),
                row.getObject("next_date", LocalDate.class), row.getObject("last_date", LocalDate.class),
                row.getLong("version"), row.getString("problem"));
    }

    public record Payment(long id, Long ruleId, String title, String amount, String currency,
                          LocalDate date, String status, String issue) {}
    public record Calendar(LocalDate today, List<Rule> rules, List<Payment> payments) {}

    private static Payment payment(ResultSet row, int number) throws SQLException {
        return new Payment(row.getLong("id"), row.getObject("rule_id", Long.class), row.getString("title"),
                decimal(row.getBigDecimal("amount")), row.getString("currency"), row.getObject("due", LocalDate.class),
                row.getString("status"), row.getString("posting_issue"));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Calendar calendar() {
        long user = owner.id();
        var rules = db.query(RULES + "where r.user_id=? order by r.next_date,r.id",
                RecurringService::rule, user);
        var payments = db.query("""
                select id,rule_id,title,amount,currency,expected_date as due,status,posting_issue
                from transaction_events where user_id=? and status in ('UPCOMING','PENDING')
                and expected_date is not null order by expected_date,id
                """, RecurringService::payment, user);
        return new Calendar(transactions.today(user), rules, payments);
    }

    public List<Payment> history(long id, int page) {
        long user = owner.id();
        owned(user, id, false);
        return db.query("""
                select id,rule_id,title,amount,currency,scheduled_date as due,status,posting_issue
                from transaction_events where user_id=? and rule_id=? order by scheduled_date desc limit 20 offset ?
                """, RecurringService::payment, user, id, page * 20L);
    }

    private Rule owned(long user, long id, boolean lock) {
        return db.query(RULES + "where r.user_id=? and r.id=?" + (lock ? " for update of r" : ""),
                RecurringService::rule, user, id).stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    private static void check(Rule rule, Long version) {
        if (version == null || rule.version() != version || rule.state().equals("COMPLETED")) {
            throw new BusinessConflictException();
        }
    }

    public Rule save(Long id, RuleRequest input, UUID key) {
        long user = owner.id();
        input.validateOptions();
        var old = id == null ? null : owned(user, id, true);
        if (old != null) check(old, input.version());
        else if (input.version() != null) throw new InvalidFieldException("version");
        var t = input.transaction();
        String fingerprint = id == null ? RequestFingerprint.digest(input.toString()) : null;
        if (id == null) {
            var retries = db.queryForList("""
                    select id,request_fingerprint from recurring_rules where user_id=? and operation_id=?
                    """, user, key);
            if (!retries.isEmpty()) {
                var previous = retries.getFirst();
                if (!fingerprint.equals(previous.get("request_fingerprint"))) throw new BusinessConflictException();
                return owned(user, (Long) previous.get("id"), false);
            }
        }
        String currency = transactions.validateRule(user, t);
        var start = LocalDate.parse(t.expectedDate());
        if (start.getYear() < 1 || input.endDate() != null && (input.endDate().getYear() > 9999 || input.endDate().isBefore(start))) {
            throw new InvalidFieldException("endDate");
        }
        LocalDate next = start;
        if (old != null && old.lastDate() != null) {
            if (start.equals(old.startDate()) && old.frequency() == input.frequency()) next = old.nextDate();
            else if (!start.isAfter(old.lastDate())) throw new InvalidFieldException("expectedDate");
        }
        if (input.endDate() != null && input.endDate().isBefore(next)) throw new InvalidFieldException("endDate");
        if (old == null) {
            id = db.query("""
                    insert into recurring_rules(user_id,title,kind,amount,currency,account_id,category_id,
                        destination_id,destination_currency,start_date,end_date,frequency,automatic,next_date,state,
                        operation_id,request_fingerprint)
                    values (?,?,?,?::numeric,?,?,?,?,(select currency from accounts where user_id=? and id=?),
                        ?,?,?,?,?,'ACTIVE',?,?) on conflict(user_id,operation_id) do nothing returning id
                    """, (rs, index) -> rs.getLong(1), user, t.title().strip(), t.type(), t.amount(), currency, t.accountId(),
                    t.categoryId(), t.destinationAccountId(), user, t.destinationAccountId(), start, input.endDate(),
                    input.frequency().name(), input.automatic(), next, key, fingerprint)
                    .stream().findFirst().orElseThrow(BusinessConflictException::new);
        } else {
            db.update("""
                    update recurring_rules set title=?,kind=?,amount=?::numeric,currency=?,account_id=?,category_id=?,
                        destination_id=?,destination_currency=(select currency from accounts where user_id=? and id=?),
                        start_date=?,end_date=?,frequency=?,automatic=?,next_date=?,version=version+1,problem=null,retry_at=null
                    where user_id=? and id=?
                    """, t.title().strip(), t.type(), t.amount(), currency, t.accountId(), t.categoryId(),
                    t.destinationAccountId(), user, t.destinationAccountId(), start, input.endDate(),
                    input.frequency().name(), input.automatic(), next, user, id);
        }
        return owned(user, id, false);
    }

    public Rule change(long id, long version, String state) {
        long user = owner.id();
        var rule = owned(user, id, true);
        check(rule, version);
        if (rule.state().equals(state)) throw new BusinessConflictException();
        db.update("""
                update recurring_rules set state=?,next_date=case when ?='COMPLETED' then null else next_date end,
                    version=version+1,problem=null,retry_at=null where user_id=? and id=?
                """, state, state, user, id);
        return owned(user, id, false);
    }

    static LocalDate following(LocalDate anchor, LocalDate due, Frequency frequency) {
        var units = switch (frequency) {
            case DAILY -> ChronoUnit.DAYS;
            case WEEKLY -> ChronoUnit.WEEKS;
            case MONTHLY -> ChronoUnit.MONTHS;
            case YEARLY -> ChronoUnit.YEARS;
        };
        // Whole months/years between dates can undercount when February clipped the day.
        long index = units.between(anchor, due);
        var next = frequency.occurrence(anchor, index + 1);
        return next.isAfter(due) ? next : frequency.occurrence(anchor, index + 2);
    }

    public boolean generateNext() {
        // Serializing an owner's schedules also orders overlapping debits and receipts after downtime.
        var due = db.query(RULES + """
                join user_preferences p on p.user_id=r.user_id
                where r.state='ACTIVE' and r.next_date <= (current_timestamp at time zone p.timezone)::date
                and (retry_at is null or retry_at <= current_timestamp)
                order by next_date,r.id limit 1 for update of r,p skip locked
                """, (rs, i) -> new Work(rs.getLong("user_id"), rule(rs, i)));
        if (due.isEmpty()) return false;
        var work = due.getFirst();
        var rule = work.rule();
        try {
            transactions.generate(work.user(), rule.id(), rule.payment(), rule.automatic());
        } catch (BusinessConflictException | ResourceNotFoundException | InvalidFieldException blocked) {
            throw new Blocked(work.user(), rule.id(), rule.version());
        }
        var next = following(rule.startDate(), rule.nextDate(), rule.frequency());
        boolean done = next.getYear() > 9999 || rule.endDate() != null && next.isAfter(rule.endDate());
        db.update("""
                update recurring_rules set last_date=next_date,next_date=?,state=?,version=version+1,
                    retry_at=null,problem=null where user_id=? and id=?
                """, done ? null : next, done ? "COMPLETED" : "ACTIVE", work.user(), rule.id());
        return true;
    }

    private record Work(long user, Rule rule) {}

    static class Blocked extends RuntimeException {
        final long user, id, version;

        Blocked(long user, long id, long version) {
            this.user = user;
            this.id = id;
            this.version = version;
        }
    }

    // After rollback, defer only the same revision. An owner may already have repaired it.
    public void defer(Blocked error) {
        db.update("""
                update recurring_rules set problem='Check active accounts, category and opening dates.',
                    retry_at=current_timestamp + interval '15 minutes' where user_id=? and id=? and version=?
                """, error.user, error.id, error.version);
    }
}
