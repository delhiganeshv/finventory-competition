package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.model.MonetaryAmount;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface PlanRequest {
    String MONEY = "[0-9]{1,15}(\\.[0-9]{1,4})?";
    String MONTH = "(?!0000)[0-9]{4}-(0[1-9]|1[0-2])";

    @Schema(name = "MonthlyBudgetRequest")
    record Budget(@NotNull @Pattern(regexp = MONTH) String month, @Positive Long categoryId,
                  @NotNull @Pattern(regexp = MONEY) @JsonDeserialize(using = DecimalStringDeserializer.class) String amount,
                  @PositiveOrZero Long version) implements PlanRequest {}

    @Schema(name = "SavingsGoalRequest")
    record Goal(@NotBlank @Size(max = 100) @Pattern(regexp = "[^\\p{Cc}]+") String name,
                @Size(max = 500) @Pattern(regexp = "[^\\p{Cc}&&[^\\r\\n\\t]]*") String description,
                @NotNull @Pattern(regexp = MONEY) @JsonDeserialize(using = DecimalStringDeserializer.class) String amount,
                LocalDate targetDate, @PositiveOrZero Long version) implements PlanRequest {}

    @Schema(name = "GoalEntryRequest")
    record Entry(@NotNull @Pattern(regexp = "CONTRIBUTION|WITHDRAWAL") String kind,
                 @NotNull @Pattern(regexp = MONEY) @JsonDeserialize(using = DecimalStringDeserializer.class) String amount,
                 @NotNull LocalDate date, @NotNull @PositiveOrZero Long version) implements PlanRequest {}

    @Schema(name = "ArchiveGoalRequest")
    record Version(@NotNull @PositiveOrZero Long version) implements PlanRequest {}

    @JsonAnySetter
    default void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unexpected field");
    }

    static BigDecimal positive(String value, String currency) {
        var amount = new BigDecimal(value);
        try {
            MonetaryAmount.validate(amount, currency);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidFieldException("amount");
        }
        if (amount.signum() <= 0) throw new InvalidFieldException("amount");
        return amount;
    }
}
