package com.personalfinance.repository;

import com.personalfinance.pojo.request.TransactionFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;

@Repository
public class TransactionHistoryRepository {
    private final JdbcClient jdbc;

    public TransactionHistoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // Page the events first. Neither matching legs nor matching tags multiply rows or totals.
    public Page<Long> search(long userId, String timezone, TransactionFilter filter, PageRequest page) {
        var args = new HashMap<String, Object>();
        args.put("owner", userId);
        var where = new StringBuilder(" from transaction_events t where t.user_id = :owner");
        if (!filter.search().isEmpty()) {
            where.append("""
                     and (strpos(lower(t.title), lower(:term)) > 0 or strpos(lower(t.notes), lower(:term)) > 0)
                    """);
            args.put("term", filter.search());
        }
        if (filter.from() != null) {
            where.append(" and coalesce(t.transaction_date, t.expected_date) >= :start");
            args.put("start", filter.from());
        }
        if (filter.to() != null) {
            where.append(" and coalesce(t.transaction_date, t.expected_date) <= :endDate");
            args.put("endDate", filter.to());
        }
        if (!filter.accountIds().isEmpty()) {
            where.append("""
                     and exists (select 1 from account_effects e where e.user_id = t.user_id
                         and e.transaction_id = t.id and e.account_id in (:accounts))
                    """);
            args.put("accounts", filter.accountIds());
        }
        if (!filter.tagIds().isEmpty()) {
            where.append("""
                     and exists (select 1 from transaction_tags l where l.user_id = t.user_id
                         and l.transaction_id = t.id and l.tag_id in (:tags))
                    """);
            args.put("tags", filter.tagIds());
        }
        if (!filter.categoryIds().isEmpty()) {
            where.append(" and t.category_id in (:categories)");
            args.put("categories", filter.categoryIds());
        }
        if (!filter.types().isEmpty()) {
            where.append(" and t.kind in (:types)");
            args.put("types", filter.types());
        }
        if (!filter.statuses().isEmpty()) {
            where.append(" and t.status in (:statuses)");
            args.put("statuses", filter.statuses());
        }
        long count = jdbc.sql("select count(*)" + where).params(args).query(Long.class).single();
        if (page.getOffset() >= count) return new PageImpl<>(List.of(), page, count);

        String column = switch (filter.sort()) {
            case "amount" -> "t.amount";
            case "createdAt" -> "t.created_at";
            default -> {
                args.put("zone", timezone);
                yield "coalesce(t.transaction_date, t.expected_date, cast(t.created_at at time zone :zone as date))";
            }
        };
        String order = filter.direction().equals("asc") ? " asc" : " desc";
        var ids = jdbc.sql("select t.id" + where + " order by " + column + order + ", t.id" + order
                        + " limit :size offset :offset")
                .params(args).param("size", page.getPageSize()).param("offset", page.getOffset())
                .query(Long.class).list();
        return new PageImpl<>(ids, page, count);
    }
}
