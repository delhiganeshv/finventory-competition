package com.personalfinance.repository;

import com.personalfinance.model.GoalEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

public interface GoalEntryRepository extends Repository<GoalEntry, Long> {
    GoalEntry save(GoalEntry entry);
    Optional<GoalEntry> findByUserIdAndOperationId(long userId, UUID operationId);
    Page<GoalEntry> findByUserIdAndGoalIdOrderByEntryDateDescIdDesc(long userId, long goalId, Pageable page);
}
