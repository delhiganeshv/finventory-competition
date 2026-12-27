package com.personalfinance.repository;

import com.personalfinance.model.Investment;
import com.personalfinance.model.TransactionEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InvestmentRepository extends Repository<Investment, Long> {
    Investment save(Investment asset);
    void flush();

    List<Investment> findByUserIdOrderByNameAscIdAsc(long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Investment> findByUserIdAndId(long userId, long id);

    @Query("""
            select t from TransactionEvent t where t.userId = :owner and t.investmentId = :asset
            order by t.transactionDate, t.id
            """)
    List<TransactionEvent> trades(long owner, long asset);

    @Query("""
            select e from AccountEffect e join fetch e.transaction t join fetch e.account
            where e.userId = :owner and t.investmentId is not null
            order by t.transactionDate, t.id
            """)
    List<com.personalfinance.model.AccountEffect> history(long owner);

    @Modifying
    @Query(nativeQuery = true, value = """
            insert into investment_prices(user_id, investment_id, price_date, price)
            values (:owner, :asset, :date, :price)
            on conflict(user_id, investment_id, price_date) do update set price = excluded.price
            """)
    void price(long owner, long asset, LocalDate date, BigDecimal price);

    interface Price {
        long getAsset();
        BigDecimal getPrice();
        LocalDate getDate();
    }

    @Query(nativeQuery = true, value = """
            select distinct on (investment_id) investment_id as asset, price, price_date as date
            from investment_prices where user_id = :owner and price_date <= :today
            order by investment_id, price_date desc
            """)
    List<Price> latest(long owner, LocalDate today);
}
