package com.personalfinance.repository;

import com.personalfinance.model.TransactionEvent;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MarketRepository extends Repository<TransactionEvent, Long> {
    interface Observation {
        String getSource();
        String getTarget();
        LocalDate getDate();
        BigDecimal getRate();
    }

    @Modifying
    @Query(nativeQuery = true, value = """
            insert into exchange_rates(user_id, source, target, effective_date, rate)
            values (:owner, :source, :target, :date, :rate)
            on conflict(user_id, source, target, effective_date) do update set rate = excluded.rate
            """)
    void saveRate(long owner, String source, String target, LocalDate date, BigDecimal rate);

    @Query(nativeQuery = true, value = """
            select source, target, effective_date as date, rate from exchange_rates
            where user_id = :owner order by effective_date desc, id desc
            """)
    List<Observation> rates(long owner);

    @Query(nativeQuery = true, value = """
            select rate from exchange_rates where user_id = :owner and source = :source
                and target = :target and effective_date <= :date order by effective_date desc limit 1
            """)
    // A quote lookup during a ledger edit must not flush the partially revised event.
    @org.springframework.data.jpa.repository.QueryHints(
            @jakarta.persistence.QueryHint(name = "org.hibernate.flushMode", value = "COMMIT"))
    Optional<BigDecimal> latest(long owner, String source, String target, LocalDate date);

    @Query("""
            select t from TransactionEvent t where t.userId = :owner and t.status = 'POSTED'
                and (t.kind in ('INCOME','EXPENSE','REFUND') or t.cashInterest > 0) and t.transactionDate between :start and :end
            """)
    List<TransactionEvent> ordinary(long owner, LocalDate start, LocalDate end);
}
