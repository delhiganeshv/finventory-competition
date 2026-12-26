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
import com.personalfinance.pojo.request.TransactionActionRequest;
import com.personalfinance.pojo.response.TransactionResponse;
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
import java.util.Optional;
import java.util.UUID;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

@Service
public class TransactionService {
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
                              EntityManager entityManager) {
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
                         Long categoryId, LocalDate date, LocalDate expectedDate, String title, String notes) {
        String fingerprint(TransactionStatus status) {
            // Preserve the original posted encoding for retries across V7.
            String original = String.join("|", kind.name(), decimal(amount), Long.toString(sourceId),
                    (destinationId == null ? categoryId : destinationId).toString(), String.valueOf(date),
                    title.length() + ":" + title, notes.length() + ":" + notes);
            return RequestFingerprint.digest(status == TransactionStatus.POSTED ? original
                    : original + "|" + status + "|" + expectedDate);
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
                request.title().strip(), request.notes() == null ? "" : request.notes().strip());
    }

    public Creation create(UUID key, CreateTransactionRequest request) {
        long userId = owner.id();
        if (request.version() != null) throw new InvalidFieldException("version");
        var initial = request.status() == null ? TransactionStatus.POSTED : TransactionStatus.valueOf(request.status());
        var draft = draft(request, initial);
        String fingerprint = draft.fingerprint(initial);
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
                events.save(event);
                return new Creation(saveEffects(event, selection, today), false);
            });
        } catch (DataIntegrityViolationException | BusinessConflictException failure) {
            // Read the winner in a fresh transaction after rollback.
            return creation.execute(status -> replay(userId, key, fingerprint, draft).orElseThrow(() -> failure));
        }
    }

    private Selection validate(long userId, Draft draft, LocalDate today) {
        long sourceId = draft.sourceId();
        Long destinationId = draft.destinationId();
        boolean transfer = destinationId != null;
        // Opposite transfers must acquire the same pair of locks in the same order.
        var first = accounts.lockActive(transfer ? Math.min(sourceId, destinationId) : sourceId);
        Account account = first;
        Account destination = null;
        if (transfer) {
            var second = accounts.lockActive(Math.max(sourceId, destinationId));
            account = sourceId < destinationId ? first : second;
            destination = sourceId < destinationId ? second : first;
            validatePair(draft.kind(), account, destination);
            validateOpening(userId, destinationId, draft);
        }
        var category = transfer ? null : categories.lockActive(draft.categoryId(), CategoryType.valueOf(draft.kind().name()));
        validatePrecision(draft.amount(), account.getCurrency());
        validateOpening(userId, sourceId, draft);
        if (draft.date() != null && draft.date().isAfter(today)) throw new InvalidFieldException("date");
        return new Selection(account, destination, category);
    }

    private TransactionResponse saveEffects(TransactionEvent event, Selection selection, LocalDate today) {
        var amount = event.getAmount();
        var signed = event.getKind() == TransactionKind.INCOME ? amount : amount.negate();
        var effect = effects.save(new AccountEffect(event, selection.source(), signed));
        var credit = selection.destination() == null ? null
                : effects.save(new AccountEffect(event, selection.destination(), amount));
        return TransactionResponse.from(effect, credit, today);
    }

    private static void revise(TransactionEvent event, Draft draft, Selection selection) {
        event.revise(draft.kind(), draft.amount(), selection.source().getCurrency(), selection.category(),
                draft.expectedDate(), draft.title(), draft.notes().isEmpty() ? null : draft.notes());
    }

    private TransactionEvent lock(long id, Long version) {
        var event = events.lockOwned(owner.id(), id).orElseThrow(ResourceNotFoundException::new);
        if (version == null) throw new InvalidFieldException("version");
        if (!event.getStatus().outstanding() || version != event.getVersion()) throw new BusinessConflictException();
        return event;
    }

    @Transactional
    public TransactionResponse edit(long id, CreateTransactionRequest request) {
        var event = lock(id, request.version());
        if (request.status() != null) throw new InvalidFieldException("status");
        var draft = draft(request, event.getStatus());
        var today = today(event.getUserId());
        var selection = validate(event.getUserId(), draft, today);
        effects.removeOutstandingEffects(event.getUserId(), id);
        revise(event, draft, selection);
        entityManager.flush();
        return saveEffects(event, selection, today);
    }

    @Transactional
    public TransactionResponse transition(long id, TransactionActionRequest request, TransactionStatus next) {
        var event = lock(id, request.version());
        if (!event.getStatus().allows(next)) throw new BusinessConflictException();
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
                    categoryId, actual, null, event.getTitle(), event.getNotes());
            var selection = validate(userId, draft, today(userId));
            if (!selection.source().getCurrency().equals(event.getCurrency())) throw new BusinessConflictException();
        } else if (request.date() != null) {
            throw new InvalidFieldException("date");
        }
        // The existing signed effects become actual together at commit.
        event.transition(next, actual);
        entityManager.flush();
        return detail(userId, id);
    }

    private LocalDate today(long userId) {
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        return LocalDate.now(ZoneId.of(settings.getTimezone()));
    }

    private static void validatePair(TransactionKind kind, Account source, Account destination) {
        boolean card = destination.getType() == AccountType.CREDIT_CARD;
        if (source.getType() == AccountType.CREDIT_CARD || card != (kind == TransactionKind.CREDIT_CARD_REPAYMENT)
                || !source.getCurrency().equals(destination.getCurrency())) {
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
    public TransactionResponse.History history(PageRequest page) {
        long userId = owner.id();
        var today = today(userId);
        var result = effects.activity(userId, page);
        return new TransactionResponse.History(result.map(posting -> response(posting, today)).getContent(),
                page.getPageNumber(), page.getPageSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(long id) {
        return detail(owner.id(), id);
    }

    private static TransactionResponse response(Posting posting, LocalDate today) {
        return TransactionResponse.from(posting.getSource(), posting.getDestination(), today);
    }

    private TransactionResponse detail(long userId, long id) {
        return effects.detail(userId, id).map(posting -> response(posting, today(userId)))
                .orElseThrow(ResourceNotFoundException::new);
    }
}
