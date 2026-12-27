package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

public record CreateTransactionRequest(
        @NotNull @Pattern(regexp = "INCOME|EXPENSE|TRANSFER|CREDIT_CARD_REPAYMENT") String type,
        @NotBlank @Size(max = 120) @Pattern(regexp = "[^\\p{Cc}]+") String title,
        @NotNull @Pattern(regexp = "[0-9]{1,15}(\\.[0-9]{1,4})?")
        @JsonDeserialize(using = DecimalStringDeserializer.class) String amount,
        @NotNull @Positive Long accountId,
        @Positive Long categoryId,
        @Positive Long destinationAccountId,
        @Pattern(regexp = MarketRequest.RATE) @JsonDeserialize(using = DecimalStringDeserializer.class) String rate,
        @Pattern(regexp = PlanRequest.MONEY) @JsonDeserialize(using = DecimalStringDeserializer.class) String destinationAmount,
        @Pattern(regexp = "[0-9]{4}-[0-9]{2}-[0-9]{2}") String date,
        @Pattern(regexp = "[0-9]{4}-[0-9]{2}-[0-9]{2}") String expectedDate,
        @Pattern(regexp = "UPCOMING|PENDING|POSTED") String status,
        @Min(0) Long version,
        @Size(max = 1000) @Pattern(regexp = "[^\\p{Cc}&&[^\\r\\n\\t]]*") String notes,
        List<@NotNull @Positive Long> tagIds) {

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown transaction property");
    }
}
