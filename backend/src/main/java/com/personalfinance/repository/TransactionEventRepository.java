package com.personalfinance.repository;

import com.personalfinance.model.TransactionEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionEventRepository extends Repository<TransactionEvent, Long> {
    TransactionEvent save(TransactionEvent transactionEvent);

    Optional<TransactionEvent> findByUserIdAndId(Long userId, Long id);

    Optional<TransactionEvent> findByUserIdAndOperationId(Long userId, UUID operationId);

    List<TransactionEvent> findByUserIdOrderByTransactionDateDescIdDesc(Long userId, Pageable page);
}
