package com.personalfinance.service;

import com.personalfinance.enums.AccountType;
import com.personalfinance.enums.CategoryType;
import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.Account;
import com.personalfinance.model.AccountEffect;
import com.personalfinance.model.Debt;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.pojo.request.DebtRequest.Details;
import com.personalfinance.pojo.request.DebtRequest.Opening;
import com.personalfinance.pojo.request.DebtRequest.Payment;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.DebtRepository;
import com.personalfinance.repository.TransactionEventRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.personalfinance.pojo.response.AccountResponse.decimal;
import static com.personalfinance.service.CurrencyService.digits;
import static com.personalfinance.service.CurrencyService.positive;
import static com.personalfinance.service.CurrencyService.round;
import static com.personalfinance.service.CurrencyService.settle;
import static java.math.BigDecimal.ZERO;

@Service
public class DebtService {
    private final AuthenticatedUser owner;
    private final DebtRepository debts;
    private final TransactionEventRepository events;
    private final AccountEffectRepository effects;
    private final AccountWriteGuard accounts;
    private final CategoryWriteGuard categories;
    private final CurrencyService fx;

    public DebtService(AuthenticatedUser owner, DebtRepository debts, TransactionEventRepository events,
                       AccountEffectRepository effects, AccountWriteGuard accounts, CategoryWriteGuard categories,
                       CurrencyService fx) {
        this.owner = owner;
        this.debts = debts;
        this.events = events;
        this.effects = effects;
        this.accounts = accounts;
        this.categories = categories;
        this.fx = fx;
    }

    private Debt lock(long id) {
        return debts.findByUserIdAndId(owner.id(), id).orElseThrow(ResourceNotFoundException::new);
    }

    private DebtRepository.Position position(long id) {
        return debts.positions(owner.id(), id).stream().findFirst().orElseThrow(BusinessConflictException::new);
    }

    private static void validateDue(Details details, LocalDate start) {
        var due = details.dueDate();
        if (due != null && (due.isBefore(start) || due.getYear() > 9999)) throw new InvalidFieldException("dueDate");
    }

    @Transactional
    public void update(long id, Details details) {
        var debt = lock(id);
        position(id);
        if (details.version() == null || details.version() != debt.getVersion()) throw new BusinessConflictException();
        validateDue(details, debt.getStartDate());
        debt.revise(details.title(), details.counterparty(), details.dueDate());
    }

    void checkVoid(TransactionEvent event) {
        var id = event.getDebtId();
        lock(id);
        if (isOpening(event) && position(id).getSettlements() != 0) throw new BusinessConflictException();
    }

    private static boolean isOpening(TransactionEvent event) {
        return event.getKind() == TransactionKind.BORROW || event.getKind() == TransactionKind.LEND;
    }

    public record Execution(long id, long transactionId, boolean created) {}

    private Optional<Execution> replay(UUID key, String fingerprint) {
        return events.findByUserIdAndOperationId(owner.id(), key).map(event -> {
            if (event.getDebtId() == null || !event.getRequestFingerprint().equals(fingerprint)) {
                throw new BusinessConflictException();
            }
            return new Execution(event.getDebtId(), event.getId(), false);
        });
    }

    @Transactional
    public Execution create(UUID key, Opening request) {
        var payment = request.payment();
        var details = request.details();
        if (details.version() != null) throw new InvalidFieldException("version");
        validateDue(details, payment.date());
        digits(request.currency());
        // Length prefixes disambiguate free text, including delimiters and the literal "null".
        var title = details.title();
        var party = details.counterparty();
        var fingerprint = RequestFingerprint.digest(String.join("|", "debt", request.type(), request.currency(),
                title.length() + ":" + title, party == null ? "-" : party.length() + ":" + party,
                String.valueOf(details.dueDate()), payment.toString()));
        var account = accounts.lockActive(payment.accountId());
        var previous = replay(key, fingerprint);
        if (previous.isPresent()) return previous.get();
        var principal = positive(payment.principal(), "principal");
        if (new BigDecimal(payment.interest()).signum() != 0) throw new InvalidFieldException("interest");
        var debt = debts.save(new Debt(owner.id(), request.type().equals("BORROWED"), details.title(),
                details.counterparty(), request.currency(), principal, payment.date(), details.dueDate()));
        var kind = debt.isBorrowed() ? TransactionKind.BORROW : TransactionKind.LEND;
        return post(debt, kind, account, payment, key, fingerprint);
    }

    @Transactional
    public Execution settleDebt(long id, UUID key, Payment payment) {
        var debt = lock(id);
        var fingerprint = RequestFingerprint.digest("settlement|" + id + "|" + payment);
        var previous = replay(key, fingerprint);
        if (previous.isPresent()) return previous.get();
        var outstanding = position(id).getOutstanding();
        if (outstanding.signum() <= 0 || new BigDecimal(payment.principal()).compareTo(outstanding) > 0) {
            throw new BusinessConflictException();
        }
        var kind = debt.isBorrowed() ? TransactionKind.REPAY : TransactionKind.COLLECT;
        return post(debt, kind, accounts.lockActive(payment.accountId()), payment, key, fingerprint);
    }

    private static BigDecimal amount(String input, String currency, String field) {
        var value = new BigDecimal(input);
        if (value.scale() > digits(currency)) throw new InvalidFieldException(field);
        return value;
    }

    private Execution post(Debt debt, TransactionKind kind, Account account, Payment payment, UUID key, String fingerprint) {
        var opening = effects.opening(owner.id(), account.getId()).orElseThrow(BusinessConflictException::new);
        var date = payment.date();
        if (date.getYear() < 1 || date.isAfter(fx.today()) || date.isBefore(debt.getStartDate())
                || date.isBefore(opening.getTransaction().getTransactionDate())) throw new InvalidFieldException("date");
        if (account.getType() == AccountType.CREDIT_CARD) throw new BusinessConflictException();
        var principal = amount(payment.principal(), debt.getCurrency(), "principal");
        var interest = amount(payment.interest(), debt.getCurrency(), "interest");
        if (principal.add(interest).signum() <= 0) throw new InvalidFieldException("principal");
        if ((interest.signum() > 0) != (payment.categoryId() != null)) throw new InvalidFieldException("categoryId");
        boolean incoming = kind == TransactionKind.BORROW || kind == TransactionKind.COLLECT;
        var category = payment.categoryId() == null ? null : categories.lockActive(payment.categoryId(),
                incoming ? CategoryType.INCOME : CategoryType.EXPENSE);

        var rate = fx.execution(debt.getCurrency(), account.getCurrency(), date, payment.rate());
        // Settle the combined cash leg once. The residual after principal belongs to interest.
        var cash = settle(principal.add(interest).multiply(rate), account.getCurrency());
        var cashInterest = cash.subtract(round(principal.multiply(rate), account.getCurrency()));
        if (interest.signum() != cashInterest.signum() || (cash.compareTo(cashInterest) == 0 && principal.signum() > 0)) {
            throw new InvalidFieldException("rate");
        }
        if (!incoming && effects.balance(owner.id(), account.getId()).compareTo(cash) < 0) throw new BusinessConflictException();

        var event = new TransactionEvent(owner.id(), kind, TransactionStatus.POSTED, cash, account.getCurrency(),
                date, category, key, fingerprint, debt.getTitle(), null);
        event.debt(debt.getId(), principal, interest, cashInterest, rate);
        fx.snapshot(event);
        try {
            events.save(event);
            effects.save(new AccountEffect(event, account, incoming ? cash : cash.negate()));
        } catch (DataIntegrityViolationException duplicate) {
            throw new BusinessConflictException();
        }
        return new Execution(debt.getId(), event.getId(), true);
    }

    public record Entry(long id, long version, boolean opening, TransactionStatus status, LocalDate date,
                        String principal, String interest, String account, String cash, String currency, String rate) {}

    public record Total(String currency, String borrowed, String lent) {}
    public record Book(List<Overview> items, List<Total> totals) {}

    public record Overview(long id, long version, String title, String counterparty, String type, String currency,
                           LocalDate date, LocalDate dueDate, String status, String principal, String outstanding,
                           String progress, String interest, List<Entry> history) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Book list() {
        var today = fx.today();
        var user = owner.id();
        var history = debts.history(user).stream().collect(Collectors.groupingBy(e -> e.getTransaction().getDebtId()));
        var results = new ArrayList<Overview>();
        var borrowed = new TreeMap<String, BigDecimal>();
        var lent = new TreeMap<String, BigDecimal>();
        for (var debt : debts.findByUserIdOrderByIdDesc(user)) {
            var remaining = debt.getPrincipal();
            var interest = ZERO;
            var rows = new ArrayList<Entry>();
            boolean active = false;
            for (var effect : history.getOrDefault(debt.getId(), List.of())) {
                var event = effect.getTransaction();
                if (event.getStatus() == TransactionStatus.POSTED) {
                    if (isOpening(event)) active = true;
                    else remaining = remaining.subtract(event.getPrincipal());
                    interest = interest.add(event.getInterest());
                }
                rows.add(new Entry(event.getId(), event.getVersion(), isOpening(event), event.getStatus(),
                        event.getTransactionDate(), decimal(event.getPrincipal()), decimal(event.getInterest()),
                        effect.getAccount().getName(), decimal(effect.getSignedAmount()), event.getCurrency(),
                        decimal(event.getAppliedRate())));
            }
            if (!active) continue;
            var currency = debt.getCurrency();
            borrowed.merge(currency, debt.isBorrowed() ? remaining : ZERO, BigDecimal::add);
            lent.merge(currency, debt.isBorrowed() ? ZERO : remaining, BigDecimal::add);
            var progress = debt.getPrincipal().subtract(remaining).movePointRight(2)
                    .divide(debt.getPrincipal(), 2, RoundingMode.HALF_UP);
            var status = remaining.signum() == 0 ? "SETTLED"
                    : debt.getDueDate() != null && debt.getDueDate().isBefore(today) ? "OVERDUE" : "ACTIVE";
            results.add(new Overview(debt.getId(), debt.getVersion(), debt.getTitle(), debt.getCounterparty(),
                    debt.isBorrowed() ? "BORROWED" : "LENT", debt.getCurrency(), debt.getStartDate(), debt.getDueDate(),
                    status, decimal(debt.getPrincipal()), decimal(remaining), decimal(progress), decimal(interest), rows));
        }
        var totals = borrowed.keySet().stream().map(currency ->
                new Total(currency, decimal(borrowed.get(currency)), decimal(lent.get(currency)))).toList();
        return new Book(results, totals);
    }
}
