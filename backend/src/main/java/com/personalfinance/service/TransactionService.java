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
import com.personalfinance.model.MonetaryAmount;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.pojo.request.CreateTransactionRequest;
import com.personalfinance.pojo.response.TransactionResponse;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.AccountEffectRepository.Posting;
import com.personalfinance.repository.TransactionEventRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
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
    private final TransactionTemplate creation;

    public TransactionService(AuthenticatedUser owner, AccountWriteGuard accounts, CategoryWriteGuard categories,
                              TransactionEventRepository events, AccountEffectRepository effects,
                              UserPreferencesRepository preferences, PlatformTransactionManager transactions) {
        this.owner = owner;
        this.accounts = accounts;
        this.categories = categories;
        this.events = events;
        this.effects = effects;
        this.preferences = preferences;
        this.creation = new TransactionTemplate(transactions);
    }

    public record Creation(TransactionResponse transaction, boolean replay) {}

    public Creation create(UUID key, CreateTransactionRequest request) {
        long userId = owner.id();
        var amount = new BigDecimal(request.amount());
        if (amount.signum() <= 0) throw new InvalidFieldException("amount");
        LocalDate date;
        try {
            date = LocalDate.parse(request.date());
        } catch (DateTimeParseException invalid) {
            throw new InvalidFieldException("date");
        }
        var kind = TransactionKind.valueOf(request.type());
        boolean transfer = kind == TransactionKind.TRANSFER || kind == TransactionKind.CREDIT_CARD_REPAYMENT;
        boolean categorized = request.categoryId() != null;
        if (categorized == transfer) throw new InvalidFieldException("categoryId");
        Long destinationId = request.destinationAccountId();
        if (transfer != (destinationId != null) || request.accountId().equals(destinationId)) {
            throw new InvalidFieldException("destinationAccountId");
        }
        String title = request.title().strip();
        String notes = request.notes() == null ? "" : request.notes().strip();
        // Length prefixes keep arbitrary separators in either text field unambiguous.
        String fingerprint = RequestFingerprint.digest(String.join("|", request.type(), decimal(amount),
                request.accountId().toString(), (transfer ? destinationId : request.categoryId()).toString(), request.date(),
                title.length() + ":" + title, notes.length() + ":" + notes));
        try {
            return creation.execute(status -> {
                var previous = replay(userId, key, fingerprint, amount);
                if (previous.isPresent()) return previous.get();

                long sourceId = request.accountId();
                // Opposite transfers must acquire the same pair of locks in the same order.
                var first = accounts.lockActive(transfer ? Math.min(sourceId, destinationId) : sourceId);
                Account account = first;
                Account destination = null;
                if (transfer) {
                    var second = accounts.lockActive(Math.max(sourceId, destinationId));
                    account = sourceId < destinationId ? first : second;
                    destination = sourceId < destinationId ? second : first;
                    validatePair(kind, account, destination);
                    validateOpening(userId, destinationId, date);
                }
                var category = transfer ? null
                        : categories.lockActive(request.categoryId(), CategoryType.valueOf(request.type()));
                validatePrecision(amount, account.getCurrency());
                var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
                validateOpening(userId, sourceId, date);
                if (date.isAfter(LocalDate.now(ZoneId.of(settings.getTimezone())))) {
                    throw new InvalidFieldException("date");
                }
                var event = new TransactionEvent(userId, kind, TransactionStatus.POSTED, amount,
                        account.getCurrency(), date, category, key, fingerprint,
                        title, notes.isEmpty() ? null : notes);
                events.save(event);
                var signed = kind == TransactionKind.INCOME ? amount : amount.negate();
                var effect = effects.save(new AccountEffect(event, account, signed));
                var credit = transfer ? effects.save(new AccountEffect(event, destination, amount)) : null;
                return new Creation(TransactionResponse.from(effect, credit), false);
            });
        } catch (DataIntegrityViolationException | BusinessConflictException failure) {
            // The winner may have committed and been archived while this request waited on a lock.
            // Always finish rollback before reading the winner in a fresh transaction.
            return creation.execute(status -> replay(userId, key, fingerprint, amount).orElseThrow(() -> failure));
        }
    }

    private static void validatePair(TransactionKind kind, Account source, Account destination) {
        boolean card = destination.getType() == AccountType.CREDIT_CARD;
        if (source.getType() == AccountType.CREDIT_CARD || card != (kind == TransactionKind.CREDIT_CARD_REPAYMENT)
                || !source.getCurrency().equals(destination.getCurrency())) {
            throw new BusinessConflictException();
        }
    }

    private void validateOpening(long userId, long accountId, LocalDate date) {
        var opening = effects.opening(userId, accountId).orElseThrow(BusinessConflictException::new);
        if (date.isBefore(opening.getTransaction().getTransactionDate())) throw new InvalidFieldException("date");
    }

    private static void validatePrecision(BigDecimal amount, String currency) {
        try {
            MonetaryAmount.validate(amount, currency);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidFieldException("amount");
        }
    }

    private Optional<Creation> replay(long userId, UUID key, String fingerprint, BigDecimal amount) {
        return events.findByUserIdAndOperationId(userId, key).map(event -> {
            if (!event.getRequestFingerprint().equals(fingerprint)) throw new BusinessConflictException();
            validatePrecision(amount, event.getCurrency());
            return new Creation(detail(userId, event.getId()), true);
        });
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse.History history(PageRequest page) {
        var result = effects.postedHistory(owner.id(), page);
        return new TransactionResponse.History(result.map(TransactionService::response).getContent(),
                page.getPageNumber(), page.getPageSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(long id) {
        return detail(owner.id(), id);
    }

    private static TransactionResponse response(Posting posting) {
        return TransactionResponse.from(posting.getSource(), posting.getDestination());
    }

    private TransactionResponse detail(long userId, long id) {
        return effects.postedDetail(userId, id).map(TransactionService::response)
                .orElseThrow(ResourceNotFoundException::new);
    }
}
