package com.personalfinance.repository;

import com.personalfinance.model.AccountEffect;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface AccountEffectRepository extends Repository<AccountEffect, Long> {
    AccountEffect save(AccountEffect accountEffect);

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
