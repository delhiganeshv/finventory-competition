package com.personalfinance.pojo.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import java.time.LocalDate;

public interface DebtRequest extends MarketRequest {
    record Details(@NotBlank @Size(max = 80) @Pattern(regexp = "[^\\p{Cc}]+") String title,
                   @Size(max = 60) @Pattern(regexp = "[^\\p{Cc}]*") String counterparty,
                   LocalDate dueDate, @PositiveOrZero Long version) implements DebtRequest {}

    record Opening(@Valid @NotNull Details details, @NotNull @Pattern(regexp = "BORROWED|LENT") String type,
                   @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
                   @NotNull @Valid Payment payment) implements DebtRequest {}

    record Payment(@Positive @NotNull Long accountId, @NotNull LocalDate date,
                   @NotNull @Pattern(regexp = PlanRequest.MONEY)
                   @JsonDeserialize(using = DecimalStringDeserializer.class) String principal,
                   @NotNull @Pattern(regexp = PlanRequest.MONEY)
                   @JsonDeserialize(using = DecimalStringDeserializer.class) String interest,
                   @Positive Long categoryId,
                   @Pattern(regexp = RATE) @JsonDeserialize(using = DecimalStringDeserializer.class) String rate)
            implements DebtRequest {}
}
