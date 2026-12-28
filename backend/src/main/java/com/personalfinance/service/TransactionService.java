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
import com.personalfinance.model.Category;
import com.personalfinance.model.MonetaryAmount;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.pojo.request.CreateTransactionRequest;
import com.personalfinance.pojo.request.RefundRequest;
import com.personalfinance.pojo.request.TransactionActionRequest;
import com.personalfinance.pojo.request.TransactionFilter;
import com.personalfinance.pojo.response.TagResponse;
import com.personalfinance.pojo.response.TransactionResponse;
import com.personalfinance.repository.TagRepository;
import com.personalfinance.repository.TransactionHistoryRepository;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.AccountEffectRepository.Posting;
import com.personalfinance.repository.TransactionEventRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

@Service
public class TransactionService {
    private final CurrencyService fx;
    private final DebtService debts;
    private final InvestmentService investments;
    private final TagRepository tags;
    private final TransactionHistoryRepository histories;
    private final AuthenticatedUser owner;
    private final AccountWriteGuard accounts;
    private final CategoryWriteGuard categories;
    private final TransactionEventRepository events;
    private final AccountEffectRepository effects;
    private final UserPreferencesRepository preferences;
    private final EntityManager entityManager;
    private final TransactionTemplate creation;

    public TransactionService(AuthenticatedUser owner, AccountWriteGuard accounts, CategoryWriteGuard categories,
                              TransactionEventRepository events, AccountEffectRepository effects,
                              UserPreferencesRepository preferences, PlatformTransactionManager transactions,
                              EntityManager entityManager, TagRepository tags, TransactionHistoryRepository history,
                              CurrencyService fx, InvestmentService investments, DebtService debts) {
        this.debts = debts;
        this.fx = fx;
        this.investments = investments;
        this.tags = tags;
        this.histories = history;
        this.owner = owner;
        this.entityManager = entityManager;
        this.accounts = accounts;
        this.categories = categories;
        this.events = events;
        this.effects = effects;
        this.preferences = preferences;
        this.creation = new TransactionTemplate(transactions);
    }

    public record Creation(TransactionResponse transaction, boolean replay) {}

    private record Draft(TransactionKind kind, BigDecimal amount, long sourceId, Long destinationId,
                         Long categoryId, LocalDate date, LocalDate expectedDate, String title, String notes,
                         String rate, String received) {
        String fingerprint(TransactionStatus status, List<Long> tagIds) {
            // Preserve the original posted encoding for retries across V7.
            String original = String.join("|", kind.name(), decimal(amount), Long.toString(sourceId),
                    (destinationId == null ? categoryId : destinationId).toString(), String.valueOf(date),
                    title.length() + ":" + title, notes.length() + ":" + notes);
            String payload = status == TransactionStatus.POSTED ? original
                    : original + "|" + status + "|" + expectedDate;
            if (tagIds != null && !tagIds.isEmpty()) payload += "|tags:" + tagIds;
            if (rate != null || received != null) payload += "|fx:" + rate + "|" + received;
            return RequestFingerprint.digest(payload);
        }
    }

    private record Selection(Account source, Account destination, Category category) {}

    private static LocalDate parse(String value, String field) {
        if (value == null) throw new InvalidFieldException(field);
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException invalid) {
            throw new InvalidFieldException(field);
        }
    }

    private static Draft draft(CreateTransactionRequest request, TransactionStatus status) {
        var amount = new BigDecimal(request.amount());
        if (amount.signum() <= 0) throw new InvalidFieldException("amount");
        var kind = TransactionKind.valueOf(request.type());
        boolean transfer = kind == TransactionKind.TRANSFER || kind == TransactionKind.CREDIT_CARD_REPAYMENT;
        if ((request.categoryId() != null) == transfer) throw new InvalidFieldException("categoryId");
        Long destinationId = request.destinationAccountId();
        if (transfer != (destinationId != null) || request.accountId().equals(destinationId)) {
            throw new InvalidFieldException("destinationAccountId");
        }
        if (status.outstanding() && request.date() != null) throw new InvalidFieldException("date");
        if (status == TransactionStatus.POSTED && request.expectedDate() != null) {
            throw new InvalidFieldException("expectedDate");
        }
        LocalDate date = status == TransactionStatus.POSTED ? parse(request.date(), "date") : null;
        LocalDate expected = null;
        if (status == TransactionStatus.UPCOMING || request.expectedDate() != null) {
            expected = parse(request.expectedDate(), "expectedDate");
        }
        return new Draft(kind, amount, request.accountId(), destinationId, request.categoryId(), date, expected,
                request.title().strip(), request.notes() == null ? "" : request.notes().strip(),
                request.rate(), request.destinationAmount());
    }

    String validateImport(long userId, CreateTransactionRequest request) {
        var draft = draft(request, TransactionStatus.POSTED);
        return validate(userId, draft, today(userId)).source().getCurrency();
    }

    String validateRule(long userId, CreateTransactionRequest request) {
        var draft = draft(request, TransactionStatus.PENDING);
        return validate(userId, draft, today(userId)).source().getCurrency();
    }

    // The caller owns the schedule lock and commits the cursor with both ledger effects.
    void generate(long userId, long ruleId, CreateTransactionRequest request, boolean automatic) {
        var today = today(userId);
        var draft = draft(request, TransactionStatus.PENDING);
        var selection = validate(userId, draft, today);
        var source = selection.source();
        var date = draft.expectedDate();
        var event = new TransactionEvent(userId, draft.kind(), TransactionStatus.PENDING, draft.amount(),
                source.getCurrency(), null, selection.category(), UUID.randomUUID(),
                RequestFingerprint.digest(ruleId + "|" + date), draft.title(), null);
        revise(event, draft, selection);
        String issue = null;
        var destination = selection.destination();
        if (destination != null && !source.getCurrency().equals(destination.getCurrency())) {
            try {
                applyCurrency(event, draft, selection, today);
            } catch (BusinessConflictException | InvalidFieldException unavailable) {
                issue = "Check the dated exchange rate and received amount before posting.";
            }
        }
        if (automatic && issue == null) {
            var available = effects.balance(userId, source.getId());
            if (source.getCreditLimit() != null) available = available.add(source.getCreditLimit());
            if (draft.kind() != TransactionKind.INCOME && available.compareTo(draft.amount()) < 0) {
                issue = "Insufficient funds for automatic posting. Review the payment.";
            } else {
                event.transition(TransactionStatus.POSTED, date);
                fx.snapshot(event);
            }
        }
        event.schedule(ruleId, date, issue);
        events.save(event);
        saveEffects(event, selection, today);
    }

    private static List<Long> tagIds(CreateTransactionRequest request) {
        if (request.tagIds() == null) return null;
        var ids = new TreeSet<>(request.tagIds());
        if (ids.size() != request.tagIds().size()) throw new InvalidFieldException("tagIds");
        return List.copyOf(ids);
    }

    public Creation create(UUID key, CreateTransactionRequest request) {
        long userId = owner.id();
        if (request.version() != null) throw new InvalidFieldException("version");
        var initial = request.status() == null ? TransactionStatus.POSTED : TransactionStatus.valueOf(request.status());
        var draft = draft(request, initial);
        var ids = tagIds(request);
        String fingerprint = draft.fingerprint(initial, ids);
        try {
            return creation.execute(status -> {
                var previous = replay(userId, key, fingerprint, draft);
                if (previous.isPresent()) return previous.get();
                var today = today(userId);
                var selection = validate(userId, draft, today);
                var event = new TransactionEvent(userId, draft.kind(), initial, draft.amount(),
                        selection.source().getCurrency(), draft.date(), selection.category(), key, fingerprint,
                        draft.title(), draft.notes().isEmpty() ? null : draft.notes());
                if (initial.outstanding()) revise(event, draft, selection);
                applyCurrency(event, draft, selection, today);
                events.save(event);
                tags.replace(userId, event.getId(), ids);
                return new Creation(saveEffects(event, selection, today), false);
            });
        } catch (DataIntegrityViolationException | BusinessConflictException failure) {
            // Read the winner in a fresh transaction after rollback.
            return creation.execute(status -> replay(userId, key, fingerprint, draft).orElseThrow(() -> failure));
        }
    }

    public Creation refund(long id, UUID key, RefundRequest request) {
        long userId = owner.id();
        var amount = new BigDecimal(request.amount());
        if (amount.signum() <= 0) throw new InvalidFieldException("amount");
        var date = parse(request.date(), "date");
        var notes = request.notes() == null ? "" : request.notes().strip();
        var fingerprint = RequestFingerprint.digest(String.join("|", "REFUND", Long.toString(id),
                request.version().toString(), decimal(amount), date.toString(), notes));
        try {
            return creation.execute(status -> {
                // All changes to the cap serialize on the same expense row, including refund voids.
                var expense = events.lockOwned(userId, id).orElseThrow(ResourceNotFoundException::new);
                validatePrecision(amount, expense.getCurrency());
                var previous = events.findByUserIdAndOperationId(userId, key);
                if (previous.isPresent()) {
                    if (!previous.get().getRequestFingerprint().equals(fingerprint)) throw new BusinessConflictException();
                    return new Creation(detail(userId, previous.get().getId()), true);
                }
                requireVersion(expense, request.version());
                if (expense.getKind() != TransactionKind.EXPENSE || expense.getStatus() != TransactionStatus.POSTED
                        || events.refunded(userId, id).add(amount).compareTo(expense.getAmount()) > 0) {
                    throw new BusinessConflictException();
                }
                var today = today(userId);
                if (date.isBefore(expense.getTransactionDate()) || date.isAfter(today)) throw new InvalidFieldException("date");
                var pair = effects.endpoints(userId, id).orElseThrow(BusinessConflictException::new);
                var source = accounts.lockActive(pair.getSourceId());
                if (!source.getCurrency().equals(expense.getCurrency())) throw new BusinessConflictException();
                var category = categories.lockActive(expense.getCategory().getId(), CategoryType.EXPENSE);
                var refund = expense.refund(amount, date, key, fingerprint, notes.isEmpty() ? null : notes);
                expense.refundsChanged();
                fx.snapshot(refund);
                events.save(refund);
                return new Creation(saveEffects(refund, new Selection(source, null, category), today), false);
            });
        } catch (DataIntegrityViolationException duplicate) {
            // A different expense or ordinary creation may have used the same owner key.
            if (events.findByUserIdAndOperationId(userId, key).isPresent()) throw new BusinessConflictException();
            throw duplicate;
        }
    }

    private boolean hasRefunds(TransactionEvent event) {
        return event.getKind() == TransactionKind.EXPENSE
                && events.refunded(event.getUserId(), event.getId()).signum() > 0;
    }

    private Selection validate(long userId, Draft draft, LocalDate today) {
        return validate(userId, draft, today, null);
    }

    private Selection validate(long userId, Draft draft, LocalDate today, AccountEffectRepository.Endpoints previous) {
        // Lock the union in ID order, including accounts losing their last ordinary effect.
        var ids = new TreeSet<Long>();
        ids.add(draft.sourceId());
        if (draft.destinationId() != null) ids.add(draft.destinationId());
        if (previous != null) {
            ids.add(previous.getSourceId());
            if (previous.getDestinationId() != null) ids.add(previous.getDestinationId());
        }
        var locked = new HashMap<Long, Account>();
        for (long id : ids) locked.put(id, accounts.lockActive(userId, id));
        var account = locked.get(draft.sourceId());
        var destination = locked.get(draft.destinationId());
        if (destination != null) {
            validatePair(draft.kind(), account, destination);
            validateOpening(userId, draft.destinationId(), draft);
        }
        var category = destination != null ? null
                : categories.lockActive(userId, draft.categoryId(), CategoryType.valueOf(draft.kind().name()));
        validatePrecision(draft.amount(), account.getCurrency());
        validateOpening(userId, draft.sourceId(), draft);
        if (draft.date() != null && draft.date().isAfter(today)) throw new InvalidFieldException("date");
        return new Selection(account, destination, category);
    }

    private TransactionResponse saveEffects(TransactionEvent event, Selection selection, LocalDate today) {
        var amount = event.getAmount().stripTrailingZeros();
        var signed = switch (event.getKind()) {
            case INCOME, REFUND -> amount;
            default -> amount.negate();
        };
        var effect = effects.save(new AccountEffect(event, selection.source(), signed));
        AccountEffect credit = null;
        if (selection.destination() != null) {
            var received = event.getDestinationAmount();
            if (received != null) received = received.stripTrailingZeros();
            if (received == null) {
                received = selection.destination().getCurrency().equals(event.getCurrency()) ? amount : BigDecimal.ZERO;
            }
            credit = effects.save(new AccountEffect(event, selection.destination(), received));
        }
        return TransactionResponse.from(effect, credit, today, BigDecimal.ZERO, eventTags(event));
    }

    private static void revise(TransactionEvent event, Draft draft, Selection selection) {
        event.revise(draft.amount(), selection.source().getCurrency(), selection.category(),
                draft.date(), draft.expectedDate(), draft.title(), draft.notes().isEmpty() ? null : draft.notes());
    }

    private TransactionEvent lock(long id, Long version) {
        var event = events.lockOwned(owner.id(), id).orElseThrow(ResourceNotFoundException::new);
        if (version == null) throw new InvalidFieldException("version");
        requireVersion(event, version);
        return event;
    }

    private static void requireVersion(TransactionEvent event, long version) {
        if (version != event.getVersion()) throw new BusinessConflictException();
    }

    @Transactional
    public TransactionResponse edit(long id, CreateTransactionRequest request) {
        var event = lock(id, request.version());
        if (request.status() != null) throw new InvalidFieldException("status");
        if (!event.editable()) throw new BusinessConflictException();
        if (!event.getKind().name().equals(request.type())) throw new InvalidFieldException("type");
        var draft = draft(request, event.getStatus());
        long userId = event.getUserId();
        var today = today(userId);
        var previous = effects.endpoints(userId, id).orElseThrow(BusinessConflictException::new);
        boolean replace = draft.amount().compareTo(event.getAmount()) != 0
                || draft.sourceId() != previous.getSourceId()
                || !Objects.equals(draft.destinationId(), previous.getDestinationId());
        var ids = tagIds(request);
        if (hasRefunds(event)) {
            if (ids != null) {
                var current = eventTags(event).stream().map(TagResponse::id).sorted().toList();
                if (!current.equals(ids)) throw new BusinessConflictException();
            }
            validatePrecision(draft.amount(), event.getCurrency());
            if (replace || !event.getTransactionDate().equals(draft.date())
                    || !event.getCategory().getId().equals(draft.categoryId())) throw new BusinessConflictException();
            event.revise(event.getAmount(), event.getCurrency(), event.getCategory(), event.getTransactionDate(),
                    event.getExpectedDate(), draft.title(), draft.notes().isEmpty() ? null : draft.notes());
            entityManager.flush();
            return detail(userId, id);
        }
        var selection = validate(userId, draft, today, previous);
        tags.replace(userId, id, ids);
        var oldCredit = event.getDestinationAmount();
        var oldDate = event.getTransactionDate();
        revise(event, draft, selection);
        if (replace || draft.rate() != null || draft.received() != null || !Objects.equals(oldDate, draft.date())) {
            applyCurrency(event, draft, selection, today);
            replace |= !Objects.equals(oldCredit, event.getDestinationAmount());
        }
        entityManager.flush();
        if (!replace) return detail(userId, id);

        // Positions are sums of signed effects. Readers see the old or new set at commit.
        int removed = effects.removeEditableEffects(userId, id);
        if (removed != (previous.getDestinationId() == null ? 1 : 2)) throw new BusinessConflictException();
        return saveEffects(event, selection, today);
    }

    @Transactional
    public TransactionResponse transition(long id, TransactionActionRequest request, TransactionStatus next) {
        var event = lock(id, request.version());
        if (event.getKind() == TransactionKind.OPENING_BALANCE || !event.getStatus().allows(next)) {
            throw new BusinessConflictException();
        }
        long userId = event.getUserId();
        LocalDate actual = null;
        if (next == TransactionStatus.POSTED) {
            actual = parse(request.date(), "date");
            var pair = effects.endpoints(userId, id).orElseThrow(BusinessConflictException::new);
            boolean movement = event.getKind() == TransactionKind.TRANSFER
                    || event.getKind() == TransactionKind.CREDIT_CARD_REPAYMENT;
            if (movement != (pair.getDestinationId() != null)) throw new BusinessConflictException();
            var categoryId = event.getCategory() == null ? null : event.getCategory().getId();
            var amount = event.getAmount().stripTrailingZeros();
            var draft = new Draft(event.getKind(), amount, pair.getSourceId(), pair.getDestinationId(),
                    categoryId, actual, null, event.getTitle(), event.getNotes(), null, null);
            var selection = validate(userId, draft, today(userId));
            if (!selection.source().getCurrency().equals(event.getCurrency())) throw new BusinessConflictException();
            if (movement && event.getDestinationAmount() == null
                    && !selection.destination().getCurrency().equals(event.getCurrency())) {
                applyCurrency(event, draft, selection, actual);
                if (effects.removeEditableEffects(userId, id) != 2) throw new BusinessConflictException();
                saveEffects(event, selection, today(userId));
            }
        } else if (request.date() != null) {
            throw new InvalidFieldException("date");
        }
        if (next == TransactionStatus.VOIDED) {
            if (hasRefunds(event)) throw new BusinessConflictException();
            if (event.getOriginalExpenseId() != null) {
                events.lockOwned(userId, event.getOriginalExpenseId())
                        .orElseThrow(BusinessConflictException::new).refundsChanged();
            }
        }
        // Both signed effects enter or leave the position together. Negative assets and card credit are valid.
        if (event.getDebtId() != null) debts.checkVoid(event);
        if (event.getInvestmentId() != null) investments.checkVoid(event);
        event.transition(next, actual);
        if (next == TransactionStatus.POSTED && event.getDestinationAmount() == null) fx.snapshot(event);
        entityManager.flush();
        return detail(userId, id);
    }

    LocalDate today(long userId) {
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        return LocalDate.now(ZoneId.of(settings.getTimezone()));
    }

    private void applyCurrency(TransactionEvent event, Draft draft, Selection selection, LocalDate today) {
        var destination = selection.destination();
        var source = selection.source().getCurrency();
        if (destination == null || source.equals(destination.getCurrency())) {
            if (draft.rate() != null || draft.received() != null) throw new InvalidFieldException("rate");
            event.conversion(null, null, null);
        } else {
            var target = destination.getCurrency();
            var date = draft.date() != null ? draft.date() : draft.expectedDate();
            var rate = fx.execution(event.getUserId(), source, target, date == null ? today : date, draft.rate());
            var received = CurrencyService.settle(draft.amount().multiply(rate), target);
            if (draft.received() != null) {
                var supplied = new BigDecimal(draft.received());
                validatePrecision(supplied, target);
                if (received.compareTo(supplied) != 0) throw new InvalidFieldException("destinationAmount");
            }
            event.conversion(target, received, rate);
        }
        if (event.getStatus() == TransactionStatus.POSTED) fx.snapshot(event);
    }

    private static void validatePair(TransactionKind kind, Account source, Account destination) {
        boolean card = destination.getType() == AccountType.CREDIT_CARD;
        if (source.getType() == AccountType.CREDIT_CARD || card != (kind == TransactionKind.CREDIT_CARD_REPAYMENT)
                || (kind != TransactionKind.TRANSFER && !source.getCurrency().equals(destination.getCurrency()))) {
            throw new BusinessConflictException();
        }
    }

    private void validateOpening(long userId, long accountId, Draft draft) {
        var opening = effects.opening(userId, accountId).orElseThrow(BusinessConflictException::new);
        var date = draft.date() != null ? draft.date() : draft.expectedDate();
        if (date != null && date.isBefore(opening.getTransaction().getTransactionDate())) {
            throw new InvalidFieldException(draft.date() == null ? "expectedDate" : "date");
        }
    }

    private static void validatePrecision(BigDecimal amount, String currency) {
        try {
            MonetaryAmount.validate(amount, currency);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidFieldException("amount");
        }
    }

    private Optional<Creation> replay(long userId, UUID key, String fingerprint, Draft draft) {
        return events.findByUserIdAndOperationId(userId, key).map(event -> {
            if (!event.getRequestFingerprint().equals(fingerprint)) throw new BusinessConflictException();
            validatePrecision(draft.amount(), accounts.originalCurrency(userId, draft.sourceId()));
            return new Creation(detail(userId, event.getId()), true);
        });
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse.History history(PageRequest page, TransactionFilter filter) {
        long userId = owner.id();
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        var today = LocalDate.now(ZoneId.of(settings.getTimezone()));
        var result = histories.search(userId, settings.getTimezone(), filter, page);
        var ids = result.getContent();
        if (ids.isEmpty()) {
            return new TransactionResponse.History(List.of(), page.getPageNumber(), page.getPageSize(), result.getTotalElements());
        }
        var postings = effects.activity(userId, ids).stream()
                .collect(Collectors.toMap(row -> row.getSource().getTransaction().getId(), Function.identity()));
        var labels = tags.forEvents(userId, ids);
        var items = ids.stream().map(id -> response(postings.get(id), today, labels.getOrDefault(id, List.of()))).toList();
        return new TransactionResponse.History(items, page.getPageNumber(), page.getPageSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(long id) {
        return detail(owner.id(), id);
    }

    private List<TagResponse> eventTags(TransactionEvent event) {
        return tags.forEvents(event.getUserId(), List.of(event.getId())).getOrDefault(event.getId(), List.of());
    }

    private static TransactionResponse response(Posting posting, LocalDate today, List<TagResponse> tags) {
        return TransactionResponse.from(posting.getSource(), posting.getDestination(), today, posting.getRefunded(), tags);
    }

    private TransactionResponse detail(long userId, long id) {
        var posting = effects.detail(userId, id).orElseThrow(ResourceNotFoundException::new);
        return response(posting, today(userId), eventTags(posting.getSource().getTransaction()));
    }
}
