package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.pojo.request.CreateTransactionRequest;
import com.personalfinance.pojo.request.TransactionFilter;
import com.personalfinance.security.AuthenticatedUser;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

@Service
public class CsvService {
    private static final List<String> HEADER = List.of("date", "type", "account", "category", "amount",
            "currency", "title", "notes");
    private final JdbcTemplate db;
    private final AuthenticatedUser owner;
    private final TransactionService transactions;
    private final Validator validator;
    private final int limit;

    public CsvService(JdbcTemplate db, AuthenticatedUser owner, TransactionService transactions, Validator validator,
                      @Value("${data.csv-rows:500}") int limit) {
        this.db = db;
        this.owner = owner;
        this.transactions = transactions;
        this.validator = validator;
        this.limit = limit;
    }

    public record Row(int number, List<String> fields, String error, boolean duplicate) {}
    public record Preview(String token, List<Row> rows) {}
    private record Batch(Preview preview, Map<Integer, CreateTransactionRequest> valid) {}
    private record Match(long account, String type, LocalDate date, BigDecimal amount) {}

    @Transactional
    public Preview preview(byte[] bytes) {
        return parse(bytes).preview();
    }

    @Transactional
    public int confirm(byte[] bytes, String token, Set<Integer> selected, Set<Integer> duplicates) {
        long user = owner.id();
        // Serialize retries before rechecking duplicates. A receipt survives edits and voids.
        db.queryForObject("select id from users where id=? for update", Long.class, user);
        var batch = parse(bytes);
        if (!batch.preview().token().equals(token) || selected.isEmpty()
                || !batch.valid().keySet().containsAll(selected)) throw new BusinessConflictException();
        var required = new HashSet<Integer>();
        for (var row : batch.preview().rows()) {
            if (selected.contains(row.number()) && row.duplicate()) required.add(row.number());
        }
        if (!duplicates.equals(required) || db.update("""
                insert into csv_imports(user_id,preview) values (?,?) on conflict do nothing
                """, user, token) != 1) throw new BusinessConflictException();
        batch.valid().forEach((number, request) -> {
            if (selected.contains(number)) transactions.create(UUID.randomUUID(), request);
        });
        return selected.size();
    }

    private Batch parse(byte[] bytes) {
        long user = owner.id();
        var rows = new ArrayList<Row>();
        var valid = new LinkedHashMap<Integer, CreateTransactionRequest>();
        var seen = new HashSet<Match>();
        var signature = new StringBuilder().append(user).append('|');
        try {
            String input = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (input.startsWith("\uFEFF")) input = input.substring(1);
            if (input.indexOf('\0') >= 0) throw new InvalidFieldException("csv");
            signature.append(RequestFingerprint.digest(input));
            try (var parser = CSVFormat.RFC4180.parse(new java.io.StringReader(input))) {
                var records = parser.iterator();
                if (!records.hasNext()) throw new InvalidFieldException("header");
                var header = records.next().stream().map(String::strip).toList();
                if (header.size() != HEADER.size() || !header.containsAll(HEADER)) throw new InvalidFieldException("header");
                while (records.hasNext()) {
                    if (rows.size() >= limit) throw new InvalidFieldException("rowLimit");
                    var record = records.next();
                    int number = rows.size() + 2;
                    if (record.size() != header.size()) {
                        rows.add(new Row(number, List.of(), "Expected eight columns", false));
                        continue;
                    }
                    var fields = HEADER.stream().map(key -> record.get(header.indexOf(key)).strip()).toList();
                    try {
                        var request = resolve(user, fields);
                        var match = new Match(request.accountId(), request.type(), LocalDate.parse(request.date()),
                                new BigDecimal(request.amount()).stripTrailingZeros());
                        boolean duplicate = !seen.add(match) || db.queryForObject("""
                                select exists(select 1 from transaction_events e join account_effects a
                                  on a.transaction_id=e.id and a.user_id=e.user_id
                                where e.user_id=? and a.account_id=? and e.kind=? and e.transaction_date=?
                                  and e.amount=? and e.status='POSTED')
                                """, Boolean.class, user, match.account(), match.type(), match.date(), match.amount());
                        rows.add(new Row(number, fields, null, duplicate));
                        valid.put(number, request);
                        signature.append('|').append(number).append('|').append(request.accountId())
                                .append('|').append(request.categoryId()).append('|').append(duplicate);
                    } catch (InvalidFieldException invalid) {
                        rows.add(new Row(number, fields, "Check " + invalid.field(), false));
                    } catch (BusinessConflictException | ResourceNotFoundException unavailable) {
                        rows.add(new Row(number, fields, "Account or category unavailable", false));
                    }
                }
            }
        } catch (IOException | UncheckedIOException malformed) {
            throw new InvalidFieldException("csv");
        }
        if (rows.isEmpty()) throw new InvalidFieldException("rows");
        return new Batch(new Preview(RequestFingerprint.digest(signature.toString()), rows), valid);
    }

    private CreateTransactionRequest resolve(long user, List<String> fields) {
        String type = fields.get(1);
        if (!Set.of("INCOME", "EXPENSE").contains(type)) throw new InvalidFieldException("type");
        var accounts = db.queryForList("select id from accounts where user_id=? and name=? and not archived",
                Long.class, user, fields.get(2));
        if (accounts.size() != 1) throw new InvalidFieldException("account");
        var categories = db.queryForList("""
                select id from categories where user_id=? and name=? and type=? and not archived
                """, Long.class, user, fields.get(3), type);
        if (categories.size() != 1) throw new InvalidFieldException("category");
        var request = new CreateTransactionRequest(type, fields.get(6), fields.get(4), accounts.getFirst(),
                categories.getFirst(), null, null, null, fields.getFirst(), null, "POSTED", null, fields.get(7), null);
        for (var error : validator.validate(request)) throw new InvalidFieldException(error.getPropertyPath().toString());
        if (!transactions.validateImport(user, request).equals(fields.get(5))) throw new InvalidFieldException("currency");
        return request;
    }

    public String template() {
        return String.join(",", HEADER) + "\r\n";
    }

    private static String safe(String text) {
        if (text == null || text.isEmpty()) return text;
        var stripped = text.stripLeading();
        return "\r\n\t".indexOf(text.charAt(0)) >= 0 || (!stripped.isEmpty() &&
                "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0) ? "'" + text : text;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public String history(TransactionFilter filter) throws IOException {
        var out = new StringBuilder();
        try (var csv = new CSVPrinter(out, CSVFormat.RFC4180)) {
            csv.printRecord("date","type","account","category","amount","currency","title","notes","status",
                    "expected_date","signed_amount","destination","destination_amount","destination_currency",
                    "rate","tags","transaction_id","original_expense_id","rule_id","scheduled_date");
            int page = 0;
            long count;
            do {
                var result = transactions.history(PageRequest.of(page++, 100), filter);
                count = result.totalElements();
                for (var row : result.items()) {
                    csv.printRecord(row.date(), row.type(), safe(row.accountName()), safe(row.categoryName()),
                            row.amount(), row.currency(), safe(row.title()), safe(row.notes()), row.status(),
                            row.expectedDate(), row.signedAmount(), safe(row.destinationAccountName()),
                            row.destinationSignedAmount(), row.destinationCurrency(), row.rate(),
                            safe(String.join(" | ", row.tags().stream().map(tag -> tag.name()).toList())),
                            row.id(), row.originalExpenseId(), row.ruleId(), row.scheduledDate());
                }
            } while (page * 100L < count);
        }
        return out.toString();
    }

    public String report(com.personalfinance.pojo.response.ReportResponse report) throws IOException {
        var out = new StringBuilder();
        try (var csv = new CSVPrinter(out, CSVFormat.RFC4180)) {
            csv.printRecord("from","to","currency","dataset","category","income","gross_expenses","refunds",
                    "net_expenses","net_cash_flow","share_percent","budget","remaining");
            csv.printRecord(report.from(), report.to(), report.currency(), "Summary", null, report.income(),
                    report.grossExpenses(), report.refunds(), report.netExpenses(), report.netCashFlow(), null, null, null);
            for (var bucket : report.series()) {
                var month = java.time.YearMonth.from(bucket.start());
                var first = month.atDay(1);
                var last = month.atEndOfMonth();
                csv.printRecord(first.isBefore(report.from()) ? report.from() : first,
                        last.isAfter(report.to()) ? report.to() : last, report.currency(), "Month", null,
                        bucket.income(), null, null, bucket.netExpenses(), null, null, null, null);
            }
            for (var item : report.categories()) {
                csv.printRecord(report.from(), report.to(), report.currency(), "Category", safe(item.name()),
                        null, null, null, item.netExpenses(), null, item.percentage(), null, null);
            }
            for (var item : report.budgets()) {
                var month = java.time.YearMonth.parse(item.month());
                csv.printRecord(month.atDay(1), month.atEndOfMonth(), item.currency(), "Budget", safe(item.categoryName()),
                        null, null, null, item.utilized(), null, null, item.amount(), item.remaining());
            }
        }
        return out.toString();
    }
}
