package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.request.PreferencesRequest;
import com.personalfinance.security.AuthenticatedUser;
import com.personalfinance.model.MonetaryAmount;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.*;

@Service
public class BackupService {
    private static final String FORMAT = "finventory";
    private static final String PREFERENCES = "user_preferences";
    private static final String SETTINGS = "reporting_currency timezone appearance accent lead_days budget_percent";
    private static final String OPERATION = " operation_id request_fingerprint";
    // Version 1 is a closed projection. Neither request keys nor ownership are part of the wire format.
    private static final Map<String, String> SCHEMA = new LinkedHashMap<>();
    static {
        SCHEMA.put(PREFERENCES, SETTINGS);
        SCHEMA.put("accounts", "id name type currency icon color credit_limit archived version created_at updated_at");
        SCHEMA.put("categories", "id name type parent_id icon color archived version created_at updated_at");
        SCHEMA.put("tags", "id name");
        SCHEMA.put("budgets", "id month_start category_id currency amount version");
        SCHEMA.put("savings_goals", "id name description currency target target_date archived version");
        SCHEMA.put("goal_entries", "id goal_id entry_date kind amount");
        SCHEMA.put("exchange_rates", "id source target effective_date rate");
        SCHEMA.put("investments", "id version name symbol asset_type currency");
        SCHEMA.put("investment_prices", "id investment_id price_date price");
        SCHEMA.put("debts", "id borrowed title counterparty currency principal start_date due_date version");
        SCHEMA.put("recurring_rules", "id title kind account_id currency destination_id destination_currency category_id amount"
                + " start_date end_date frequency next_date last_date automatic state version problem retry_at");
        SCHEMA.put("transaction_events", "id kind status amount currency transaction_date title category_id notes version created_at"
                + " updated_at expected_date original_expense_id destination_currency destination_amount"
                + " applied_rate reporting_currency reporting_rate investment_id asset_currency quantity unit_price"
                + " fees trade_amount debt_id principal interest cash_interest rule_id scheduled_date posting_issue");
        SCHEMA.put("account_effects", "id transaction_id account_id signed_amount currency");
        SCHEMA.put("transaction_tags", "transaction_id tag_id");
        SCHEMA.put("notifications", "id kind entity_id due_date title message seen dismissed");
    }

    private static final Map<String, String> REFERENCES = Map.ofEntries(
            Map.entry("parent_id", "categories"), Map.entry("category_id", "categories"),
            Map.entry("account_id", "accounts"), Map.entry("destination_id", "accounts"),
            Map.entry("goal_id", "savings_goals"), Map.entry("tag_id", "tags"),
            Map.entry("transaction_id", "transaction_events"), Map.entry("original_expense_id", "transaction_events"),
            Map.entry("investment_id", "investments"), Map.entry("debt_id", "debts"),
            Map.entry("rule_id", "recurring_rules"));
    private static final Map<String, String> NOTICES = Map.of("RULE", "recurring_rules", "DEBT", "debts",
            "GOAL", "savings_goals", "BUDGET", "budgets", "TRANSACTION", "transaction_events");

    public record Document(String format, int version, String exportedAt,
                           Map<String, List<Map<String, String>>> data, Map<String, String> balances) {}
    public record Preview(String token, Map<String, Integer> counts) {}

    private final JsonMapper json = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(tools.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS).build();
    private final JdbcTemplate db;
    private final AuthenticatedUser owner;
    private final Validator validator;
    private final InvestmentService investments;
    private final int maxRows;

    public BackupService(JdbcTemplate db, AuthenticatedUser owner, Validator validator, InvestmentService investments,
                         @Value("${data.backup-rows:30000}") int maxRows) {
        this.db = db;
        this.owner = owner;
        this.validator = validator;
        this.investments = investments;
        this.maxRows = maxRows;
    }

    // Textual decimal and identifier values avoid lossy JSON number conversions.
    private static String projection(String columns) {
        return String.join(",", Arrays.stream(columns.split(" ")).map(field -> field + "::text as " + field).toList());
    }

    private Map<String, String> balances(long user) {
        var result = new LinkedHashMap<String, String>();
        db.query("""
                select f.account_id, sum(f.signed_amount) as total from account_effects f
                join transaction_events e on e.id=f.transaction_id and e.user_id=f.user_id
                where f.user_id=? and e.status='POSTED' group by f.account_id order by f.account_id
                """, rs -> {
            result.put(rs.getString("account_id"), rs.getBigDecimal("total").toPlainString());
        }, user);
        return result;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public byte[] export(int limit) {
        long user = owner.id();
        db.execute("set local time zone 'UTC'");
        var data = new LinkedHashMap<String, List<Map<String, String>>>();
        int remaining = maxRows;
        int bytes = 0;
        for (var entry : SCHEMA.entrySet()) {
            var table = entry.getKey();
            String order = switch (table) {
                case PREFERENCES -> "";
                case "categories" -> " order by parent_id nulls first,id";
                case "transaction_tags" -> " order by transaction_id,tag_id";
                default -> " order by id";
            };
            var rows = db.query("select " + projection(entry.getValue()) + " from " + table
                    + " where user_id=?" + order + " limit ?", (rs, index) -> {
                Map<String, String> row = new LinkedHashMap<>();
                for (String field : entry.getValue().split(" ")) row.put(field, rs.getString(field));
                return row;
            }, user, remaining + 1);
            remaining -= rows.size();
            bytes += json.writeValueAsBytes(rows).length;
            if (remaining < 0 || bytes > limit) throw new InvalidFieldException("backupLimit");
            data.put(table, rows);
        }
        var result = json.writeValueAsBytes(new Document(FORMAT, 1, Instant.now().toString(), data, balances(user)));
        if (result.length > limit) throw new InvalidFieldException("backupLimit");
        return result;
    }

    @Transactional
    public Preview inspect(byte[] bytes) {
        // Exercise the same constraints, remapping and ledger replay without retaining preview data.
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        return apply(bytes, null);
    }

    @Transactional
    public Preview restore(byte[] bytes, String token) {
        return apply(bytes, Objects.requireNonNull(token));
    }

    private Preview apply(byte[] bytes, String token) {
        long user = owner.id();
        try {
            var document = json.readValue(bytes, Document.class);
            require(document != null && FORMAT.equals(document.format()));
            if (document.version() != 1) throw new InvalidFieldException("schemaVersion");
            Instant.parse(document.exportedAt());
            var data = document.data();
            require(data.keySet().equals(SCHEMA.keySet()) && data.get(PREFERENCES).size() == 1);
            require(!data.get("categories").isEmpty());
            var counts = new LinkedHashMap<String, Integer>();
            data.forEach((table, rows) -> counts.put(table, rows.size()));
            require(counts.values().stream().mapToInt(Integer::intValue).sum() <= maxRows);
            var digest = RequestFingerprint.digest(user + "|" + Base64.getEncoder().encodeToString(bytes));
            if (token != null && !token.equals(digest)) throw new InvalidFieldException("preview");
            db.execute("set local time zone 'UTC'");
            db.execute("set local lock_timeout = '5s'");
            claimEmptyWorkspace(user);
            var ids = new HashMap<String, Map<String, Long>>();
            for (var entry : SCHEMA.entrySet()) {
                var table = entry.getKey();
                var columns = entry.getValue();
                var fields = Set.of(columns.split(" "));
                ids.put(table, new HashMap<>());
                for (var row : data.get(table)) {
                    require(row.values().stream().noneMatch(value -> value != null && value.indexOf('\0') >= 0));
                    require(row.keySet().equals(fields));
                    if (table.equals(PREFERENCES)) {
                        preferences(user, row);
                    } else {
                        insert(user, table, columns, new LinkedHashMap<>(row), ids);
                    }
                }
            }
            var positions = new HashMap<String, String>();
            var accounts = ids.get("accounts");
            require(document.balances().keySet().equals(accounts.keySet()));
            accounts.forEach((old, id) -> positions.put(id.toString(), document.balances().get(old)));
            require(positions.equals(balances(user)));
            BackupReconciliation.verify(db, user);
            investments.valuation(false);
            return new Preview(digest, counts);
        } catch (DataAccessException | tools.jackson.core.JacksonException | IllegalArgumentException
                 | NullPointerException | java.time.DateTimeException | ArithmeticException malformed) {
            throw new InvalidFieldException("backup");
        }
    }

    private void claimEmptyWorkspace(long user) {
        // Immediate owner FKs serialize new roots. Lock settings before checking starter categories.
        db.queryForObject("select id from users where id=? for update", Long.class, user);
        db.queryForObject("select user_id from user_preferences where user_id=? for update", Long.class, user);
        for (var table : SCHEMA.keySet()) {
            if (table.equals(PREFERENCES) || table.equals("categories")) continue;
            if (db.queryForObject("select exists(select 1 from " + table + " where user_id=?)", Boolean.class, user)) {
                throw new BusinessConflictException();
            }
        }
        var count = db.queryForList("select id from categories where user_id=? for update", Long.class, user).size();
        if (count != 0) {
            int defaults = db.queryForObject("select count(*) from starter_categories", Integer.class);
            if (count != defaults || db.update("""
                    delete from categories c using starter_categories s where c.user_id=? and c.version=0
                    and not c.archived and c.parent_id is null and c.name=s.name and c.type=s.type
                    and c.icon=s.icon and c.color=s.color
                    """, user) != defaults) throw new BusinessConflictException();
        }
    }

    private void preferences(long user, Map<String, String> row) {
        var settings = new PreferencesRequest(row.get("reporting_currency"), row.get("timezone"),
                row.get("appearance"), row.get("accent"));
        require(validator.validate(settings).isEmpty());
        db.update("""
                update user_preferences set reporting_currency=?, timezone=?, appearance=?, accent=?,
                  lead_days=?, budget_percent=?, reminder_check=null, categories_initialized=true where user_id=?
                """, settings.reportingCurrency(), settings.timezone(), settings.appearance(), settings.accent(),
                Integer.parseInt(row.get("lead_days")), Integer.parseInt(row.get("budget_percent")), user);
    }

    private void insert(long user, String table, String columns, Map<String, String> row,
                        Map<String, Map<String, Long>> ids) {
        String old = row.remove("id");
        boolean identified = columns.startsWith("id ");
        if (identified) {
            long localId = Long.parseLong(old);
            require(localId > 0 && Long.toString(localId).equals(old) && !ids.get(table).containsKey(old));
            columns = columns.substring(3);
        }
        for (var field : row.entrySet()) {
            String key = field.getKey();
            String value = field.getValue();
            if (value == null) continue;
            if (key.equals("version")) require(Long.parseLong(value) >= 0 && Long.parseLong(value) < Long.MAX_VALUE);
            String target = REFERENCES.get(key);
            if (key.equals("entity_id")) {
                target = NOTICES.get(row.get("kind"));
                require(target != null);
            }
            if (target != null) {
                var mapped = ids.get(target).get(value);
                // Deleted reminder targets have no actionable link. Never bind an old ID to another user.
                if (mapped == null && key.equals("entity_id") && target.equals("budgets")) return;
                require(mapped != null);
                field.setValue(mapped.toString());
            }
            if (key.contains("currency") || key.equals("source") || table.equals("exchange_rates") && key.equals("target")) {
                CurrencyService.digits(value);
            }
        }
        if (table.equals("accounts") && row.get("credit_limit") != null) {
            MonetaryAmount.validate(
                    new java.math.BigDecimal(row.get("credit_limit")).stripTrailingZeros(), row.get("currency"));
        }
        if (table.equals("recurring_rules")) {
            require(row.get("title").length() <= 120 && !row.get("title").isBlank());
            require(java.time.LocalDate.parse(row.get("start_date")).getYear() >= 1);
        }
        var expected = new LinkedHashMap<>(row);
        var returning = projection(columns);
        if (Set.of("accounts", "savings_goals", "recurring_rules", "transaction_events").contains(table)) {
            columns += OPERATION;
            row.put("request_fingerprint", UUID.randomUUID().toString());
        }
        if (row.containsKey("request_fingerprint") || table.equals("goal_entries")) {
            if (!columns.contains("operation_id")) columns += " operation_id";
            row.put("operation_id", UUID.randomUUID().toString());
        }
        var names = columns.replace(' ', ',');
        // Only schema constants enter SQL. Bind all uploaded values as one parameter, using PostgreSQL's
        // composite type for dates, exact decimals and booleans. Verify that no cast rounded a value.
        var saved = db.queryForMap("insert into " + table + "(user_id," + names + ") select ?," + names
                + " from jsonb_populate_record(null::" + table + ",?::jsonb) returning "
                + (identified ? "id," : "") + returning,
                user, json.writeValueAsString(row));
        if (identified) ids.get(table).put(old, (Long) saved.remove("id"));
        require(expected.equals(saved));
    }

    static void require(boolean condition) {
        if (!condition) throw new InvalidFieldException("backup");
    }
}
