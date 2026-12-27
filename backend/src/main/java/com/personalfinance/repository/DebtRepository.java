package com.personalfinance.repository;

import com.personalfinance.model.AccountEffect;
import com.personalfinance.model.Debt;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface DebtRepository extends Repository<Debt, Long> {
    Debt save(Debt debt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Debt> findByUserIdAndId(long userId, long id);

    List<Debt> findByUserIdOrderByIdDesc(long userId);

    @Query("""
            select e from AccountEffect e join fetch e.transaction t join fetch e.account
            where e.userId = :userId and t.debtId is not null order by t.transactionDate desc, t.id desc
            """)
    List<AccountEffect> history(long userId);

    interface Position {
        long getId();
        boolean getBorrowed();
        String getCurrency();
        BigDecimal getOutstanding();
        long getSettlements();
    }

    @Query("""
            select d.id as id, d.borrowed as borrowed, d.currency as currency,
                   sum(case when t.kind in ('BORROW','LEND') then t.principal else -t.principal end) as outstanding,
                   sum(case when t.kind in ('BORROW','LEND') then 0 else 1 end) as settlements
            from Debt d join TransactionEvent t on t.debtId = d.id and t.userId = d.userId
            where d.userId = :userId and t.status = 'POSTED' and (:id is null or d.id = :id)
            group by d.id, d.borrowed, d.currency
            """)
    List<Position> positions(long userId, Long id);
}
