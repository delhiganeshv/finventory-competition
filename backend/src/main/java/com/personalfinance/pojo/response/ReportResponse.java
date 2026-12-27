package com.personalfinance.pojo.response;

import com.personalfinance.pojo.response.DashboardResponse.Bucket;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

public record ReportResponse(com.personalfinance.service.CurrencyService.Summary converted, String currency, List<String> currencies, LocalDate from, LocalDate to,
                             String income, String grossExpenses, String refunds, String netExpenses, String netCashFlow,
                             List<Bucket> series, List<Category> categories, List<BudgetResponse> budgets) {
    @Schema(name = "ReportCategory")
    public record Category(long id, String name, String netExpenses,
                           @Schema(description = "Signed share, omitted when net expenses are zero or negative")
                           String percentage) {}
}
