package com.personalfinance.repository;

import com.personalfinance.model.Budget;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.Optional;

public interface BudgetRepository extends Repository<Budget, Long> {
    @EntityGraph(attributePaths = {"category", "category.parent"})
    @Query("select b from Budget b where b.userId = :userId and b.monthStart = :monthStart order by b.category.id nulls first, b.id")
    Page<Budget> monthly(long userId, LocalDate monthStart, Pageable page);

    Optional<Budget> findByUserIdAndId(long userId, long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Budget> findLockedByUserIdAndId(long userId, long id);

    Budget saveAndFlush(Budget budget);
    void delete(Budget budget);
}
