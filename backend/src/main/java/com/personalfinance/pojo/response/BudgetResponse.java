package com.personalfinance.pojo.response;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

public record BudgetResponse(long id, long version, String month, Long categoryId, String categoryName,
                             String currency, String amount, String utilized, String remaining,
                             String overspent, String percentage) {
    public record BudgetPage(List<BudgetResponse> items, int page, int size, long totalElements) {}

    public static String percentage(BigDecimal actual, BigDecimal target) {
        return decimal(actual.movePointRight(2).divide(target, 2, RoundingMode.HALF_UP));
    }
}
