package com.personalfinance.pojo.response;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.repository.DashboardRepository.Preview;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

public record DashboardResponse(com.personalfinance.service.CurrencyService.Summary converted, String currency, List<String> currencies, LocalDate from, LocalDate to,
                                String grouping, String assets, String liabilities, String netWorth,
                                String income, String grossExpenses, String refunds, String netExpenses, String netIncome,
                                List<Bucket> series, List<Category> categories, List<Balance> accounts,
                                List<Activity> recent, List<Activity> outstanding) {
    @Schema(name = "DashboardBucket")
    public record Bucket(LocalDate start, String income, String netExpenses) {}

    @Schema(name = "DashboardCategory")
    public record Category(long id, String name, String netExpenses) {}

    @Schema(name = "DashboardBalance")
    public record Balance(long id, String name, boolean archived, String balance, String projectedBalance) {}

    @Schema(name = "DashboardActivity")
    public record Activity(long id, String title, TransactionKind type, TransactionStatus status,
                           LocalDate date, String amount) {
        public static Activity from(Preview row) {
            return new Activity(row.getId(), row.getTitle(), row.getKind(), row.getStatus(),
                    row.getDate(), decimal(row.getAmount()));
        }
    }
}
