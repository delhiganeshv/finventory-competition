package com.personalfinance.repository;

import com.personalfinance.model.Account;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends Repository<Account, Long> {
    Account save(Account account);

    Optional<Account> findByUserIdAndId(Long userId, Long id);

    Optional<Account> findByUserIdAndOperationId(Long userId, UUID operationId);

    List<Account> findByUserIdOrderById(Long userId);
}
