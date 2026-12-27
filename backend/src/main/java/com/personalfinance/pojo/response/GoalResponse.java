package com.personalfinance.pojo.response;

import com.personalfinance.model.GoalEntry;
import com.personalfinance.model.SavingsGoal;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

public record GoalResponse(long id, long version, String name, String description, String currency,
                           String target, LocalDate targetDate, String saved, String remaining,
                           String percentage, boolean completed, boolean archived) {
    public static GoalResponse from(SavingsGoal goal, BigDecimal accumulated) {
        var saved = accumulated == null ? BigDecimal.ZERO : accumulated;
        var target = goal.getTarget();
        return new GoalResponse(goal.getId(), goal.getVersion(), goal.getName(), goal.getDescription(), goal.getCurrency(),
                decimal(target), goal.getTargetDate(), decimal(saved), decimal(target.subtract(saved).max(BigDecimal.ZERO)),
                BudgetResponse.percentage(saved, target), saved.compareTo(target) >= 0, goal.isArchived());
    }

    @Schema(name = "GoalPage")
    public record Overview(List<GoalResponse> items, int page, int size, long totalElements) {}

    @Schema(name = "GoalEntryResponse")
    public record Entry(long id, String kind, String amount, LocalDate date) {
        public static Entry from(GoalEntry entry) {
            return new Entry(entry.getId(), entry.getKind(), decimal(entry.getAmount()), entry.getEntryDate());
        }
    }

    @Schema(name = "GoalHistory")
    public record History(List<Entry> items, int page, int size, long totalElements) {}
}
