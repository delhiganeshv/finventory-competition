package com.personalfinance.pojo.request;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.exception.InvalidFieldException;
import org.springframework.util.MultiValueMap;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

public record TransactionFilter(String search, LocalDate from, LocalDate to, List<Long> accountIds,
                                List<Long> categoryIds, List<Long> tagIds, List<String> types, List<String> statuses,
                                String sort, String direction) {
    private static final Set<String> MULTIPLE = Set.of("accountId", "categoryId", "tagId", "type", "status");
    private static final Set<String> SINGLE = Set.of("page", "size", "search", "from", "to", "sort", "direction");

    public static TransactionFilter parse(MultiValueMap<String, String> params) {
        params.forEach((field, values) -> {
            if (!MULTIPLE.contains(field) && (!SINGLE.contains(field) || values.size() != 1)) {
                throw new InvalidFieldException("query");
            }
            if (!field.equals("search") && values.stream().anyMatch(String::isBlank)) throw new InvalidFieldException(field);
        });
        var search = params.getFirst("search");
        if (search != null && search.length() > 1000) throw new InvalidFieldException("search");
        var from = date(params, "from");
        var to = date(params, "to");
        if (from != null && to != null && from.isAfter(to)) throw new InvalidFieldException("to");
        var sort = params.getFirst("sort");
        var direction = params.getFirst("direction");
        if (sort != null && !Set.of("date", "amount", "createdAt").contains(sort)) throw new InvalidFieldException("sort");
        if (direction != null && !Set.of("asc", "desc").contains(direction)) throw new InvalidFieldException("direction");
        return new TransactionFilter(search == null ? "" : search.strip(), from, to,
                ids(params, "accountId"), ids(params, "categoryId"), ids(params, "tagId"),
                choices(params, "type", TransactionKind.class), choices(params, "status", TransactionStatus.class),
                sort == null ? "date" : sort, direction == null ? "desc" : direction);
    }

    private static LocalDate date(MultiValueMap<String, String> params, String field) {
        String value = params.getFirst(field);
        if (value == null) return null;
        try {
            if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new InvalidFieldException(field);
            return LocalDate.parse(value);
        } catch (DateTimeParseException invalid) {
            throw new InvalidFieldException(field);
        }
    }

    private static List<Long> ids(MultiValueMap<String, String> params, String field) {
        try {
            return params.getOrDefault(field, List.of()).stream().map(value -> {
                long id = Long.parseLong(value);
                if (id <= 0) throw new InvalidFieldException(field);
                return id;
            }).distinct().toList();
        } catch (NumberFormatException invalid) {
            throw new InvalidFieldException(field);
        }
    }

    private static <E extends Enum<E>> List<String> choices(MultiValueMap<String, String> params, String field, Class<E> type) {
        var values = params.getOrDefault(field, List.of());
        try {
            for (String value : values) Enum.valueOf(type, value);
            return values;
        } catch (IllegalArgumentException invalid) {
            throw new InvalidFieldException(field);
        }
    }
}
