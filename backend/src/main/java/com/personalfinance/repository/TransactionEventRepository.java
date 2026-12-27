package com.personalfinance.repository;

import com.personalfinance.model.TransactionEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionEventRepository extends Repository<TransactionEvent, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TransactionEvent t where t.userId = :userId and t.id = :id")
    Optional<TransactionEvent> lockOwned(long userId, long id);

    @Query("""
            select coalesce(sum(r.amount), 0) from TransactionEvent r
            where r.userId = :userId and r.originalExpenseId = :id and r.status = 'POSTED'
            """)
    BigDecimal refunded(long userId, long id);

    TransactionEvent save(TransactionEvent transactionEvent);

    Optional<TransactionEvent> findByUserIdAndId(Long userId, Long id);

    Optional<TransactionEvent> findByUserIdAndOperationId(Long userId, UUID operationId);

    List<TransactionEvent> findByUserIdOrderByTransactionDateDescIdDesc(Long userId, Pageable page);
}
