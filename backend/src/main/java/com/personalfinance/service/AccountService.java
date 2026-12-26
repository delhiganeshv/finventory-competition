package com.personalfinance.service;

import com.personalfinance.enums.AccountType;
import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.Account;
import com.personalfinance.model.AccountEffect;
import com.personalfinance.model.MonetaryAmount;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.pojo.request.CreateAccountRequest;
import com.personalfinance.pojo.request.EditAccountRequest;
import com.personalfinance.pojo.request.OpeningBalanceRequest;
import com.personalfinance.pojo.response.AccountResponse;
import com.personalfinance.pojo.response.AccountResponse.Entry;
import com.personalfinance.pojo.response.AccountResponse.History;
import com.personalfinance.pojo.response.AccountResponse.Overview;
import com.personalfinance.pojo.response.AccountResponse.Total;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.AccountRepository;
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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

import static com.personalfinance.enums.TransactionKind.OPENING_BALANCE;
import static com.personalfinance.enums.TransactionStatus.POSTED;
import static com.personalfinance.pojo.response.AccountResponse.decimal;

@Service
public class AccountService {
    private final AccountRepository accounts;
    private final AccountEffectRepository effects;
    private final TransactionEventRepository events;
    private final UserPreferencesRepository preferences;
    private final AuthenticatedUser owner;
    private final EntityManager em;
    private final TransactionTemplate creation;

    public AccountService(AccountRepository accounts, AccountEffectRepository effects, TransactionEventRepository events,
                          UserPreferencesRepository preferences, AuthenticatedUser owner, EntityManager em,
                          PlatformTransactionManager transactions) {
        this.accounts = accounts;
        this.effects = effects;
        this.events = events;
        this.preferences = preferences;
        this.owner = owner;
        this.em = em;
        this.creation = new TransactionTemplate(transactions);
    }

    public record Creation(AccountResponse account, boolean replay) {}

    public Creation create(UUID key, CreateAccountRequest request) {
        long userId = owner.id();
        String fingerprint = fingerprint(request);
        try {
            return creation.execute(status -> {
                var previous = accounts.findByUserIdAndOperationId(userId, key);
                if (previous.isPresent()) return replay(previous.get(), fingerprint);

                checkDate(userId, request.openingDate());
                var signed = money(request.openingBalance(), request.currency(), "openingBalance");
                var limit = limit(request.type(), request.creditLimit(), request.currency());
                var account = new Account(userId, request.name().strip(), request.type(), request.currency(),
                        limit, key, fingerprint);
                account.edit(account.getName(), request.icon(), color(request.color()), limit);
                accounts.save(account);
                var opening = events.save(new TransactionEvent(userId, OPENING_BALANCE, POSTED, signed.abs(),
                        account.getCurrency(), request.openingDate(), null, UUID.randomUUID(), fingerprint));
                effects.save(new AccountEffect(opening, account, signed));
                return new Creation(resource(userId, account.getId()), false);
            });
        } catch (DataIntegrityViolationException failure) {
            // A concurrent insert waits on the owner/key constraint. Read the winner after rollback.
            return creation.execute(status -> replay(accounts.findByUserIdAndOperationId(userId, key)
                    .orElseThrow(() -> failure), fingerprint));
        }
    }

    private Creation replay(Account account, String fingerprint) {
        if (!account.getRequestFingerprint().equals(fingerprint)) throw new BusinessConflictException();
        return new Creation(resource(account.getUserId(), account.getId()), true);
    }

    private static String fingerprint(CreateAccountRequest request) {
        // All fields except the first (name) have closed alphabets that exclude the separator.
        String normalized = String.join("|", request.name().strip(), request.type().name(), request.currency(),
                request.icon(), color(request.color()), canonical(request.creditLimit()),
                canonical(request.openingBalance()), request.openingDate().toString());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String canonical(String value) {
        return value == null ? null : decimal(parse(value, "amount"));
    }

    private static String color(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    private static BigDecimal parse(String input, String field) {
        if (!input.matches("-?[0-9]{1,15}(\\.[0-9]{1,4})?")) throw new InvalidFieldException(field);
        return new BigDecimal(input);
    }

    private static BigDecimal money(String input, String currency, String field) {
        var amount = parse(input, field);
        try {
            MonetaryAmount.validate(amount, currency);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidFieldException(field);
        }
        return amount;
    }

    private static BigDecimal limit(AccountType type, String input, String currency) {
        if (input == null) return null;
        var amount = money(input, currency, "creditLimit");
        if (type != AccountType.CREDIT_CARD || amount.signum() < 0) throw new InvalidFieldException("creditLimit");
        return amount;
    }

    private void checkDate(long userId, LocalDate date) {
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        if (date.getYear() < 1 || date.isAfter(LocalDate.now(ZoneId.of(settings.getTimezone())))) {
            throw new InvalidFieldException("openingDate");
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Overview list(boolean archived, PageRequest page) {
        long userId = owner.id();
        var result = effects.positions(userId, archived, page);
        var totals = effects.totals(userId).stream().map(t -> new Total(t.getCurrency(), decimal(t.getBalance()))).toList();
        return new Overview(result.map(AccountResponse::from).getContent(), page.getPageNumber(), page.getPageSize(),
                result.getTotalElements(), totals);
    }

    @Transactional(readOnly = true)
    public AccountResponse get(long id) {
        return resource(owner.id(), id);
    }

    private AccountResponse resource(long userId, long id) {
        return effects.position(userId, id).map(AccountResponse::from).orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public History history(long id, PageRequest page) {
        long userId = owner.id();
        accounts.findByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        var result = effects.history(userId, id, page);
        return new History(result.map(Entry::from).getContent(), page.getPageNumber(), page.getPageSize(),
                result.getTotalElements());
    }

    private Account lock(long id, long version) {
        var account = accounts.lockOwned(owner.id(), id).orElseThrow(ResourceNotFoundException::new);
        if (account.getVersion() != version) throw new BusinessConflictException();
        return account;
    }

    @Transactional
    public AccountResponse edit(long id, EditAccountRequest request) {
        var account = lock(id, request.version());
        account.edit(request.name().strip(), request.icon(), color(request.color()),
                limit(account.getType(), request.creditLimit(), account.getCurrency()));
        em.flush();
        return resource(account.getUserId(), id);
    }

    @Transactional
    public AccountResponse correct(long id, OpeningBalanceRequest request) {
        var account = lock(id, request.version());
        long userId = account.getUserId();
        if (effects.existsByUserIdAndAccountIdAndTransactionKindNot(userId, id, OPENING_BALANCE)) {
            throw new BusinessConflictException();
        }
        var opening = effects.opening(userId, id).orElseThrow(BusinessConflictException::new).getTransaction();
        checkDate(userId, request.openingDate());
        var signed = money(request.openingBalance(), account.getCurrency(), "openingBalance");
        opening.correctOpening(signed.abs(), request.openingDate());
        account.openingCorrected();
        if (effects.correctOpening(userId, id, opening.getId(), signed) != 1) throw new BusinessConflictException();
        return resource(userId, id);
    }

    @Transactional
    public AccountResponse setArchived(long id, long version, boolean archived) {
        var account = lock(id, version);
        if (account.isArchived() == archived) throw new BusinessConflictException();
        if (archived) account.archive();
        else account.restore();
        em.flush();
        return resource(account.getUserId(), id);
    }
}
