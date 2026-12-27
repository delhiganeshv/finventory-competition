package com.personalfinance.repository;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.model.TransactionEvent;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface DashboardRepository extends Repository<TransactionEvent, Long> {
    interface Flow {
        LocalDate getBucket();
        TransactionKind getKind();
        Long getCategoryId();
        String getName();
        BigDecimal getAmount();
    }

    // Aggregate logical events, never both sides of a movement. One set of rows feeds every flow widget.
    @Query(nativeQuery = true, value = """
            select cast(date_trunc(:unit, cast(t.transaction_date as timestamp)) as date) as bucket,
                   case when t.debt_id is null then t.kind else t.category_type end as kind,
                   c.id as "categoryId", c.name, sum(coalesce(t.cash_interest, t.amount)) as amount
            from transaction_events t left join categories c on c.id = t.category_id and c.user_id = t.user_id
            where t.user_id = :userId and t.currency = :currency and t.status = 'POSTED'
              and t.transaction_date between :start and :end and (t.kind in ('INCOME','EXPENSE','REFUND') or t.cash_interest > 0)
            group by 1, 2, 3, 4 order by 1, 3
            """)
    List<Flow> flows(long userId, String currency, LocalDate start, LocalDate end, String unit);

    interface Preview {
        long getId();
        String getTitle();
        TransactionKind getKind();
        TransactionStatus getStatus();
        LocalDate getDate();
        BigDecimal getAmount();
    }

    String PREVIEW = """
            select t.id as id, t.title as title, t.kind as kind, t.status as status,
                   coalesce(t.transactionDate, t.expectedDate) as date, t.amount as amount
            from TransactionEvent t where t.userId = :userId and t.currency = :currency
            """;

    @Query(PREVIEW + """
              and t.status = 'POSTED' and t.kind <> 'OPENING_BALANCE'
            order by t.transactionDate desc, t.id desc limit 5
            """)
    List<Preview> recent(long userId, String currency);

    @Query(PREVIEW + """
              and t.status in ('UPCOMING','PENDING')
            order by t.expectedDate asc nulls last, t.id desc
            """)
    List<Preview> outstanding(long userId, String currency);
}
