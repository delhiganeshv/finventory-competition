package com.personalfinance.repository;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.model.Account;
import com.personalfinance.model.AccountEffect;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AccountEffectRepository extends Repository<AccountEffect, Long> {
    AccountEffect save(AccountEffect accountEffect);

    interface Position {
        Account getAccount();
        BigDecimal getBalance();
        BigDecimal getProjectedBalance();
        BigDecimal getOpeningBalance();
        LocalDate getOpeningDate();
        long getOrdinaryCount();
    }

    String POSITIONS = """
            select a as account,
                coalesce(sum(case when t.status = 'POSTED' then e.signedAmount else 0 end), 0) as balance,
                coalesce(sum(case when t.status in ('POSTED', 'UPCOMING', 'PENDING')
                    then e.signedAmount else 0 end), 0) as projectedBalance,
                max(case when t.kind = 'OPENING_BALANCE' then e.signedAmount end) as openingBalance,
                max(case when t.kind = 'OPENING_BALANCE' then t.transactionDate end) as openingDate,
                count(case when t.kind <> 'OPENING_BALANCE' then 1 end) as ordinaryCount
            from Account a left join AccountEffect e on e.account = a left join e.transaction t
            where a.userId = :userId
            """;

    @Query(value = POSITIONS + " and a.archived = :archived group by a order by a.id",
            countQuery = "select count(a) from Account a where a.userId = :userId and a.archived = :archived")
    Page<Position> positions(long userId, boolean archived, Pageable page);

    @Query(POSITIONS + " and a.id = :id group by a")
    Optional<Position> position(long userId, long id);

    interface Total {
        String getCurrency();
        BigDecimal getBalance();
    }

    @Query("""
            select a.currency as currency, coalesce(sum(case when t.status = 'POSTED'
                   then e.signedAmount else 0 end), 0) as balance
            from Account a left join AccountEffect e on e.account = a left join e.transaction t
            where a.userId = :userId group by a.currency order by a.currency
            """)
    List<Total> totals(long userId);

    @Query("""
            select e from AccountEffect e join fetch e.transaction t
            where e.userId = :userId and e.account.id = :id and t.kind = 'OPENING_BALANCE'
            """)
    Optional<AccountEffect> opening(long userId, long id);

    boolean existsByUserIdAndAccountIdAndTransactionKindNot(long userId, long accountId, TransactionKind kind);

    // Keep effects immutable to ordinary JPA edits. Only the locked opening workflow may replace the sign/value.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update account_effects set signed_amount = :amount
            where user_id = :userId and account_id = :id and transaction_id = :eventId
            """, nativeQuery = true)
    int correctOpening(long userId, long id, long eventId, BigDecimal amount);

    @Query(value = """
            select e from AccountEffect e join fetch e.transaction t
            where e.userId = :userId and e.account.id = :id and t.status = 'POSTED' order by t.transactionDate desc, t.id desc
            """, countQuery = "select count(e) from AccountEffect e where e.userId = :userId and e.account.id = :id and e.transaction.status = 'POSTED'")
    Page<AccountEffect> history(long userId, long id, Pageable page);

    @Modifying
    @Query("""
            delete from AccountEffect e where e.userId = :userId and e.transaction.id = :id
              and e.transaction.status in ('PENDING', 'UPCOMING', 'POSTED')
              and e.transaction.kind <> 'OPENING_BALANCE'
            """)
    int removeEditableEffects(long userId, long id);

    interface Endpoints {
        Long getSourceId();
        Long getDestinationId();
    }

    // Read only IDs so account and category state is first loaded by the write guards.
    @Query("""
            select e.account.id as sourceId, d.account.id as destinationId from AccountEffect e
            left join AccountEffect d on d.transaction = e.transaction and d.signedAmount > 0 and d.id <> e.id
            where e.userId = :userId and e.transaction.id = :id
              and (e.transaction.kind not in ('TRANSFER', 'CREDIT_CARD_REPAYMENT') or e.signedAmount < 0)
            """)
    Optional<Endpoints> endpoints(long userId, long id);

    interface Posting {
        AccountEffect getSource();
        AccountEffect getDestination();
        BigDecimal getRefunded();
    }

    // Only the debit represents a two-account event in the consolidated page.
    String ACTIVITY = """
            select e as source, d as destination,
                (select sum(r.amount) from TransactionEvent r where r.userId = t.userId
                    and r.originalExpenseId = t.id and r.status = 'POSTED') as refunded
            from AccountEffect e join fetch e.transaction t
            join fetch e.account left join fetch t.category
            left join AccountEffect d on d.transaction = t and d.signedAmount > 0 and d.id <> e.id
            left join fetch d.account
            where e.userId = :userId
              and (t.kind not in ('TRANSFER', 'CREDIT_CARD_REPAYMENT') or e.signedAmount < 0)
            """;

    @Query(value = ACTIVITY + " order by coalesce(t.transactionDate, t.expectedDate, cast(t.createdAt as LocalDate)) desc, t.id desc",
            countQuery = "select count(t) from TransactionEvent t where t.userId = :userId")
    Page<Posting> activity(long userId, Pageable page);

    @Query(ACTIVITY + " and t.id = :id")
    Optional<Posting> detail(long userId, long id);

    Optional<AccountEffect> findByUserIdAndId(Long userId, Long id);

    boolean existsByUserIdAndAccountId(Long userId, Long accountId);

    interface Balance {
        Long getAccountId();
        String getCurrency();
        BigDecimal getBalance();
    }

    @Query(value = """
            SELECT COALESCE(SUM(e.signed_amount), 0)
            FROM account_effects e
            JOIN transaction_events t ON t.user_id = e.user_id AND t.id = e.transaction_id
            WHERE e.user_id = :userId AND e.account_id = :accountId AND t.status = 'POSTED'
            """, nativeQuery = true)
    BigDecimal balance(Long userId, Long accountId);

    @Query(value = """
            SELECT a.id AS "accountId", a.currency, COALESCE(SUM(e.signed_amount)
                   FILTER (WHERE t.status = 'POSTED'), 0) AS balance
            FROM accounts a
            LEFT JOIN account_effects e ON e.user_id = a.user_id AND e.account_id = a.id
            LEFT JOIN transaction_events t ON t.user_id = e.user_id AND t.id = e.transaction_id
            WHERE a.user_id = :userId
            GROUP BY a.id, a.currency
            ORDER BY a.id
            """, nativeQuery = true)
    List<Balance> balances(Long userId);
}
