package com.personalfinance;

import com.personalfinance.enums.AccountType;
import com.personalfinance.enums.CategoryType;
import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.model.Account;
import com.personalfinance.model.AccountEffect;
import com.personalfinance.model.Category;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.AccountRepository;
import com.personalfinance.repository.CategoryRepository;
import com.personalfinance.repository.TransactionEventRepository;
import com.personalfinance.service.UserIdentityService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;

import static com.personalfinance.enums.TransactionKind.EXPENSE;
import static com.personalfinance.enums.TransactionKind.INCOME;
import static com.personalfinance.enums.TransactionKind.OPENING_BALANCE;
import static com.personalfinance.enums.TransactionStatus.POSTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@Testcontainers
@Transactional
class FinancialPersistenceTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("GOOGLE_CLIENT_ID", () -> UUID.randomUUID().toString());
        registry.add("GOOGLE_CLIENT_SECRET", () -> UUID.randomUUID().toString());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired AccountRepository accounts;
    @Autowired CategoryRepository categories;
    @Autowired TransactionEventRepository events;
    @Autowired AccountEffectRepository effects;
    @Autowired Flyway flyway;
    @Autowired UserIdentityService identities;

    private static final LocalDate DATE = LocalDate.of(2026, 1, 10);
    private Long owner;
    private Long other;

    @BeforeEach
    void owners() {
        owner = user("first");
        other = user("second");
    }

    private Long user(String subject) {
        return jdbc.queryForObject("""
                INSERT INTO users (identity_provider, provider_subject, display_name)
                VALUES ('local', ?, 'Synthetic') RETURNING id
                """, Long.class, subject);
    }

    @Test
    void validatesFreshInstallAndUpgradesPopulatedV2() {
        assertThat(flyway.info().current().getVersion().toString()).isEqualTo("14");
        flyway.validate();
        var config = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("financial_upgrade");
        var v2 = config.target("2").load();
        v2.migrate();
        // Commit the fixture before Flyway acquires foreign-key locks on its own connection.
        var upgrade = new JdbcTemplate(v2.getConfiguration().getDataSource());
        upgrade.update("""
                WITH prior AS (
                    INSERT INTO financial_upgrade.users (identity_provider, provider_subject, display_name)
                    VALUES ('local', 'existing', 'Existing') RETURNING id
                )
                INSERT INTO financial_upgrade.user_preferences (user_id, reporting_currency) SELECT id, 'USD' FROM prior
                """);
        assertThat(config.target("4").load().migrate().migrationsExecuted).isEqualTo(2);
        assertThat(upgrade.queryForObject("""
                SELECT reporting_currency FROM financial_upgrade.user_preferences
                JOIN financial_upgrade.users ON id = user_id WHERE provider_subject = 'existing'
                """, String.class)).isEqualTo("USD");
        assertThat(config.target("5").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("6").load().migrate().migrationsExecuted).isOne();
        upgrade.update("""
                INSERT INTO financial_upgrade.accounts
                    (user_id,name,type,currency,operation_id,request_fingerprint)
                SELECT id,'Legacy','BANK','INR',gen_random_uuid(),'legacy' FROM financial_upgrade.users
                """);
        upgrade.update("""
                WITH original AS (
                    INSERT INTO financial_upgrade.transaction_events
                        (user_id,kind,status,amount,currency,transaction_date,operation_id,request_fingerprint)
                    SELECT user_id,'OPENING_BALANCE','POSTED',125,'INR','2025-01-01',gen_random_uuid(),'prior'
                    FROM financial_upgrade.accounts RETURNING user_id,id
                )
                INSERT INTO financial_upgrade.account_effects(user_id,transaction_id,account_id,signed_amount,currency)
                SELECT a.user_id,o.id,a.id,125,'INR' FROM original o JOIN financial_upgrade.accounts a USING(user_id)
                """);
        upgrade.update("""
                INSERT INTO financial_upgrade.transaction_events
                    (user_id,kind,status,amount,currency,transaction_date,category_id,operation_id,request_fingerprint)
                SELECT user_id,'INCOME','SCHEDULED',50,'INR','2026-01-01',min(id),gen_random_uuid(),'plan'
                FROM financial_upgrade.categories WHERE type='INCOME' GROUP BY user_id
                """);
        assertThat(config.target("7").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("8").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("9").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("10").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("11").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("12").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("13").load().migrate().migrationsExecuted).isOne();
        assertThat(config.target("14").load().migrate().migrationsExecuted).isOne();
        assertThat(upgrade.queryForObject("""
                SELECT count(*) FROM financial_upgrade.transaction_events
                WHERE status='UPCOMING' AND expected_date='2026-01-01' AND transaction_date IS NULL
                """, Long.class)).isOne();
        assertThat(upgrade.queryForObject("""
                SELECT sum(signed_amount) FROM financial_upgrade.account_effects e
                JOIN financial_upgrade.transaction_events t ON t.id=e.transaction_id
                WHERE t.status='POSTED' AND t.transaction_date='2025-01-01' AND t.expected_date IS NULL
                """, BigDecimal.class)).isEqualByComparingTo("125");
        assertThat(upgrade.queryForObject("SELECT count(*) FROM financial_upgrade.categories WHERE parent_id IS NULL",
                Long.class)).isEqualTo(16);
        long fresh = identities.provision("local", "runtime", "Synthetic", null).getId();
        var defaults = "SELECT type, name, icon, color, archived, version FROM ";
        assertThat(upgrade.queryForList(defaults + "financial_upgrade.categories ORDER BY type, name"))
                .isEqualTo(jdbc.queryForList(defaults + "categories WHERE user_id=? ORDER BY type, name", fresh));
        assertThat(upgrade.queryForObject("SELECT count(*) FROM financial_upgrade.account_effects", Long.class)).isOne();
    }

    private Account account(Long user, String currency) {
        return accounts.save(new Account(user, "Cash", AccountType.CASH, currency, null, UUID.randomUUID(), "account"));
    }

    private TransactionEvent event(Account account, TransactionKind kind, TransactionStatus status,
                                   String amount, Category category) {
        var event = new TransactionEvent(account.getUserId(), kind, status, new BigDecimal(amount),
                account.getCurrency(), status.outstanding() ? null : DATE, category, UUID.randomUUID(), "transaction");
        if (status.outstanding()) event.revise(event.getAmount(), account.getCurrency(), category, null, DATE, "Plan", null);
        return events.save(event);
    }

    private AccountEffect opening(Account account, String signed) {
        var amount = new BigDecimal(signed);
        var transaction = event(account, OPENING_BALANCE, POSTED, amount.abs().toPlainString(), null);
        return effects.save(new AccountEffect(transaction, account, amount));
    }

    @Test
    void reloadsTheGraphAndScopesEveryLookupAndHistory() {
        var account = account(owner, "INR");
        var root = categories.save(new Category(owner, "Salary", CategoryType.INCOME, null));
        var child = categories.save(new Category(owner, "Bonus", CategoryType.INCOME, root));
        var opening = opening(account, "0");
        var income = event(account, INCOME, POSTED, "25.20", child);
        var effect = effects.save(new AccountEffect(income, account, income.getAmount()));
        opening(account(other, "INR"), "99");
        em.flush();
        em.clear();

        var saved = effects.findByUserIdAndId(owner, effect.getId()).orElseThrow();
        assertThat(saved.getAccount().getName()).isEqualTo("Cash");
        assertThat(saved.getTransaction().getCategory().getParent().getName()).isEqualTo("Salary");
        assertThat(saved.getTransaction().getTransactionDate()).isEqualTo(DATE);
        assertThat(saved.getSignedAmount()).isEqualByComparingTo("25.20");
        assertThat(saved.getAccount().getCreatedAt()).isNotNull();
        assertThat(saved.getTransaction().getUpdatedAt()).isNotNull();
        assertThat(accounts.findByUserIdAndOperationId(owner, account.getOperationId()).orElseThrow()
                .getRequestFingerprint()).isEqualTo("account");
        assertThat(events.findByUserIdAndOperationId(owner, income.getOperationId()).orElseThrow()
                .getRequestFingerprint()).isEqualTo("transaction");
        assertThat(events.findByUserIdOrderByTransactionDateDescIdDesc(owner, PageRequest.of(0, 10)))
                .extracting(TransactionEvent::getId).containsExactly(income.getId(), opening.getTransaction().getId());
        assertThat(accounts.findByUserIdOrderById(owner)).extracting(Account::getId).containsExactly(account.getId());
        assertThat(accounts.findByUserIdAndId(other, account.getId())).isEmpty();
        assertThat(categories.findByUserIdAndId(other, child.getId())).isEmpty();
        assertThat(events.findByUserIdAndId(other, income.getId())).isEmpty();
        assertThat(effects.findByUserIdAndId(other, effect.getId())).isEmpty();
        assertThat(accounts.findByUserIdAndOperationId(other, account.getOperationId())).isEmpty();
        assertThat(events.findByUserIdAndOperationId(other, income.getOperationId())).isEmpty();
        assertThat(effects.existsByUserIdAndAccountId(other, account.getId())).isFalse();
        assertThat(effects.balance(other, account.getId())).isZero();
    }

    @Test
    void sumsOnlyPostedEffectsPerOwnedAccountIncludingArchivedAndEmptyPositions() {
        var cash = account(owner, "INR");
        var debt = account(owner, "USD");
        var empty = account(owner, "INR");
        var zero = account(owner, "JPY");
        opening(cash, "10.10");
        opening(debt, "-25");
        opening(zero, "0");
        opening(account(other, "USD"), "700");
        var pay = categories.save(new Category(owner, "Pay", CategoryType.INCOME, null));
        var food = categories.save(new Category(owner, "Food", CategoryType.EXPENSE, null));
        var income = event(cash, INCOME, POSTED, "0.20", pay);
        var expense = event(cash, EXPENSE, POSTED, "0.13", food);
        effects.save(new AccountEffect(income, cash, income.getAmount()));
        effects.save(new AccountEffect(expense, cash, expense.getAmount().negate()));
        for (var status : TransactionStatus.values()) {
            if (status != POSTED && status != TransactionStatus.CANCELLED) {
                var excluded = event(cash, INCOME, status, "100", pay);
                effects.save(new AccountEffect(excluded, cash, excluded.getAmount()));
            }
        }
        var cancelled = event(cash, INCOME, TransactionStatus.PENDING, "100", pay);
        cancelled.transition(TransactionStatus.CANCELLED, null);
        effects.save(new AccountEffect(cancelled, cash, cancelled.getAmount()));
        debt.archive();
        em.flush();
        em.clear();

        assertThat(effects.existsByUserIdAndAccountId(owner, zero.getId())).isTrue();
        assertThat(effects.existsByUserIdAndAccountId(owner, empty.getId())).isFalse();
        assertThat(effects.balance(owner, empty.getId())).isZero();
        assertThat(effects.balance(owner, cash.getId())).isEqualByComparingTo("10.17");
        assertThat(effects.balance(owner, debt.getId())).isEqualByComparingTo("-25");
        assertThat(accounts.findByUserIdAndId(owner, debt.getId()).orElseThrow().isArchived()).isTrue();
        assertThat(effects.balances(owner)).extracting(AccountEffectRepository.Balance::getAccountId,
                AccountEffectRepository.Balance::getCurrency, AccountEffectRepository.Balance::getBalance)
                .containsExactly(tuple(cash.getId(), "INR", new BigDecimal("10.1700")),
                        tuple(debt.getId(), "USD", new BigDecimal("-25.0000")),
                        tuple(empty.getId(), "INR", BigDecimal.ZERO), tuple(zero.getId(), "JPY", new BigDecimal("0.0000")));
    }

    @Test
    void rejectsStaleChanges() {
        var stale = account(owner, "USD");
        em.clear();
        var current = accounts.findByUserIdAndId(owner, stale.getId()).orElseThrow();
        current.archive();
        em.flush();
        assertThat(current.getVersion()).isEqualTo(stale.getVersion() + 1);
        em.clear();
        assertThatThrownBy(() -> em.merge(stale)).isInstanceOf(OptimisticLockException.class);
    }

    // PostgreSQL aborts the transaction on any violation. Roll back each probe independently.
    private void rejected(String state, String sql, Object... arguments) throws SQLException {
        var connection = DataSourceUtils.getConnection(jdbc.getDataSource());
        var savepoint = connection.setSavepoint();
        try {
            assertThatThrownBy(() -> jdbc.update(sql, arguments))
                    .rootCause().isInstanceOfSatisfying(SQLException.class,
                            error -> assertThat(error.getSQLState()).isEqualTo(state));
        } finally {
            connection.rollback(savepoint);
            connection.releaseSavepoint(savepoint);
            DataSourceUtils.releaseConnection(connection, jdbc.getDataSource());
        }
    }

    @Test
    void protectsOwnerLinksCurrencyAndHistory() throws SQLException {
        var mine = account(owner, "INR");
        var theirs = account(other, "INR");
        var effect = opening(mine, "-2");
        var foreign = opening(theirs, "1");
        var root = categories.save(new Category(owner, "Pay", CategoryType.INCOME, null));
        var foreignRoot = categories.save(new Category(other, "Pay", CategoryType.INCOME, null));
        var food = categories.save(new Category(owner, "Food", CategoryType.EXPENSE, null));
        var income = event(mine, INCOME, POSTED, "2", root);

        rejected("23503", "UPDATE categories SET parent_id = ? WHERE id = ?", foreignRoot.getId(), root.getId());
        rejected("23503", "UPDATE categories SET parent_id = ? WHERE id = ?", food.getId(), root.getId());
        rejected("23503", "UPDATE transaction_events SET category_id = ? WHERE id = ?", foreignRoot.getId(), income.getId());
        rejected("23503", "UPDATE transaction_events SET category_id = ? WHERE id = ?", food.getId(), income.getId());
        rejected("23503", "UPDATE account_effects SET account_id = ? WHERE id = ?", theirs.getId(), effect.getId());
        rejected("23503", "UPDATE account_effects SET transaction_id = ? WHERE id = ?",
                foreign.getTransaction().getId(), effect.getId());
        rejected("23503", "UPDATE account_effects SET currency = 'USD' WHERE id = ?", effect.getId());
        rejected("23503", "DELETE FROM accounts WHERE id = ?", mine.getId());
        rejected("23503", "DELETE FROM transaction_events WHERE id = ?", effect.getTransaction().getId());
        rejected("23503", "DELETE FROM categories WHERE id = ?", root.getId());
        rejected("23503", "DELETE FROM users WHERE id = ?", owner);
    }

    @Test
    void enforcesCaseInsensitiveSiblingNamesIncludingRoots() throws SQLException {
        var root = categories.save(new Category(owner, "Pay", CategoryType.INCOME, null));
        var second = categories.save(new Category(owner, "Other", CategoryType.INCOME, null));
        categories.save(new Category(other, "PAY", CategoryType.INCOME, null));
        categories.save(new Category(owner, "PAY", CategoryType.EXPENSE, null));
        categories.save(new Category(owner, "Bonus", CategoryType.INCOME, root));
        categories.save(new Category(owner, "Bonus", CategoryType.INCOME, second));
        rejected("23505", "INSERT INTO categories (user_id, name, type) VALUES (?, 'pay', 'INCOME')", owner);
        rejected("23505", "INSERT INTO categories (user_id, name, type, parent_id) VALUES (?, 'BONUS', 'INCOME', ?)",
                owner, root.getId());
    }

    @Test
    void protectsCreationMetadataAndEffectUniqueness() throws SQLException {
        var mine = account(owner, "USD");
        var opening = opening(mine, "1");
        var transaction = opening.getTransaction();
        accounts.save(new Account(other, "Cash", AccountType.CASH, "USD", null, mine.getOperationId(), "other"));
        events.save(new TransactionEvent(other, OPENING_BALANCE, POSTED, BigDecimal.ONE, "USD", DATE,
                null, transaction.getOperationId(), "other"));
        rejected("23505", """
                INSERT INTO accounts (user_id, name, type, currency, operation_id, request_fingerprint)
                VALUES (?, 'Retry', 'CASH', 'USD', ?, 'account')
                """, owner, mine.getOperationId());
        rejected("23505", """
                INSERT INTO transaction_events (user_id, kind, status, amount, currency, transaction_date,
                    operation_id, request_fingerprint) VALUES (?, 'OPENING_BALANCE', 'POSTED', 1, 'USD', ?, ?, 'retry')
                """, owner, DATE, transaction.getOperationId());
        rejected("23514", "UPDATE accounts SET request_fingerprint = 'changed' WHERE id = ?", mine.getId());
        rejected("23514", "UPDATE transaction_events SET operation_id = ? WHERE id = ?", UUID.randomUUID(), transaction.getId());
        rejected("23505", """
                INSERT INTO account_effects (user_id, transaction_id, account_id, signed_amount, currency)
                VALUES (?, ?, ?, 1, 'USD')
                """, owner, transaction.getId(), mine.getId());
        effects.save(new AccountEffect(transaction, account(owner, "USD"), BigDecimal.ONE.negate()));
        assertThat(effects.balance(owner, mine.getId())).isEqualByComparingTo("1");
    }

    @Test
    void rejectsInvalidLimitsAmountsAndCategoryCombinations() throws SQLException {
        var cash = account(owner, "USD");
        var card = accounts.save(new Account(owner, "Card", AccountType.CREDIT_CARD, "USD",
                new BigDecimal("10.20"), UUID.randomUUID(), "card"));
        var root = categories.save(new Category(owner, "Pay", CategoryType.INCOME, null));
        var opening = event(cash, OPENING_BALANCE, POSTED, "0", null);
        var income = event(cash, INCOME, POSTED, "1", root);
        rejected("23514", "UPDATE accounts SET credit_limit = 10 WHERE id = ?", cash.getId());
        rejected("23514", "UPDATE accounts SET credit_limit = -1 WHERE id = ?", card.getId());
        rejected("23514", "UPDATE transaction_events SET category_id = ? WHERE id = ?", root.getId(), opening.getId());
        rejected("23514", "UPDATE transaction_events SET amount = -1 WHERE id = ?", opening.getId());
        rejected("23514", "UPDATE transaction_events SET amount = 0 WHERE id = ?", income.getId());
        rejected("23514", "UPDATE transaction_events SET category_id = NULL WHERE id = ?", income.getId());
        rejected("23514", "UPDATE transaction_events SET amount = 'NaN' WHERE id = ?", income.getId());
        rejected("22003", "UPDATE transaction_events SET amount = 1000000000000000 WHERE id = ?", income.getId());
    }

    @Test
    void rejectsWrongSignBeforeInsert() {
        var cash = account(owner, "USD");
        var food = categories.save(new Category(owner, "Food", CategoryType.EXPENSE, null));
        var expense = event(cash, EXPENSE, POSTED, "1", food);
        assertThatThrownBy(() -> effects.save(new AccountEffect(expense, cash, BigDecimal.ONE)))
                .hasStackTraceContaining("Effect does not match");
    }

    @Test
    void acceptsTheLargestThreeDecimalPositionAndPreservesReloadedCardLimits() {
        var card = accounts.save(new Account(owner, "Card", AccountType.CREDIT_CARD, "BHD",
                new BigDecimal("999999999999999.999"), UUID.randomUUID(), "card"));
        opening(card, "-999999999999999.999");
        em.clear();
        var reloaded = accounts.findByUserIdAndId(owner, card.getId()).orElseThrow();
        reloaded.archive();
        em.flush();
        assertThat(reloaded.getCreditLimit()).isEqualByComparingTo("999999999999999.999");
        assertThat(effects.balance(owner, card.getId())).isEqualByComparingTo("-999999999999999.999");
    }

    @Test
    void rejectsCurrencyPrecisionEvenWithinTheStorageScale() {
        var cash = account(owner, "JPY");
        assertThatThrownBy(() -> event(cash, OPENING_BALANCE, POSTED, "1.1", null))
                .hasStackTraceContaining("Amount exceeds");
    }

    @Test
    void rejectsExcessPrecisionBeforePostgresCanRound() {
        var cash = account(owner, "BHD");
        assertThatThrownBy(() -> event(cash, OPENING_BALANCE, POSTED, "0.12345", null))
                .hasStackTraceContaining("Amount exceeds");
    }
}
