package com.personalfinance.repository;

import com.personalfinance.model.SavingsGoal;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface GoalRepository extends Repository<SavingsGoal, Long> {
    SavingsGoal save(SavingsGoal goal);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SavingsGoal> findLockedByUserIdAndId(long userId, long id);
    Optional<SavingsGoal> findByUserIdAndId(long userId, long id);
    Optional<SavingsGoal> findByUserIdAndOperationId(long userId, UUID operationId);

    interface Progress {
        SavingsGoal getGoal();
        BigDecimal getSaved();
    }

    String SAVED = "sum(case when e.kind = 'WITHDRAWAL' then -e.amount else e.amount end)";

    @Query(value = "select g as goal, " + SAVED + """
             as saved from SavingsGoal g left join GoalEntry e on e.goalId = g.id and e.userId = g.userId
            where g.userId = :userId and g.archived = :archived
            group by g.id order by lower(g.name), g.id
            """, countQuery = "select count(g) from SavingsGoal g where g.userId = :userId and g.archived = :archived")
    Page<Progress> list(long userId, boolean archived, Pageable page);

    @Query("select " + SAVED + " from GoalEntry e where e.userId = :userId and e.goalId = :goalId")
    Optional<BigDecimal> saved(long userId, long goalId);
}
