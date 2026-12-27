package com.personalfinance.repository;

import com.personalfinance.model.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends Repository<Account, Long> {
    @Query("select distinct a.currency from Account a where a.userId = :userId order by a.currency")
    List<String> currencies(long userId);

    Account save(Account account);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.userId = :userId and a.id = :id")
    Optional<Account> lockOwned(Long userId, Long id);

    Optional<Account> findByUserIdAndId(Long userId, Long id);

    Optional<Account> findByUserIdAndOperationId(Long userId, UUID operationId);

    List<Account> findByUserIdOrderById(Long userId);
}
