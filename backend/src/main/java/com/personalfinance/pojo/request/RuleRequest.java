package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.personalfinance.exception.InvalidFieldException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record RuleRequest(@NotNull @Valid CreateTransactionRequest transaction,
                          @NotNull Frequency frequency, LocalDate endDate,
                          Boolean automatic, @PositiveOrZero Long version) {
    public RuleRequest {
        if (automatic == null && version == null) automatic = false;
    }

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown recurring rule property");
    }

    public enum Frequency {
        DAILY, WEEKLY, MONTHLY, YEARLY;

        // Always calculate from the original day, even after a short month.
        public LocalDate occurrence(LocalDate start, long index) {
            return switch (this) {
                case DAILY -> start.plusDays(index);
                case WEEKLY -> start.plusWeeks(index);
                case MONTHLY -> start.plusMonths(index);
                case YEARLY -> start.plusYears(index);
            };
        }
    }

    public void validateOptions() {
        if (automatic == null) throw new InvalidFieldException("automatic");
        var t = transaction;
        if (t.type().equals("CREDIT_CARD_REPAYMENT") || t.status() != null || t.version() != null
                || t.rate() != null || t.destinationAmount() != null || t.date() != null
                || t.notes() != null || t.tagIds() != null) throw new InvalidFieldException("transaction");
        if (t.expectedDate() == null) throw new InvalidFieldException("expectedDate");
    }
}
