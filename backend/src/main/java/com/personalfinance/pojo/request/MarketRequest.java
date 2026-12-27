package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.LocalDate;

public interface MarketRequest {
    String PRECISE = "[0-9]{1,15}(\\.[0-9]{1,12})?";
    String RATE = "[0-9]{1,15}(\\.[0-9]{1,15})?";

    record Quote(@NotNull @Pattern(regexp = "[A-Z]{3}") String source,
                 @NotNull @Pattern(regexp = "[A-Z]{3}") String target,
                 @NotNull LocalDate date,
                 @NotNull @Pattern(regexp = RATE) @JsonDeserialize(using = DecimalStringDeserializer.class) String rate)
            implements MarketRequest {}

    record Asset(@NotBlank @Size(max = 80) @Pattern(regexp = "[^\\p{Cc}]+") String name,
                 @Size(max = 20) @Pattern(regexp = "[^\\p{Cc}]*") String symbol,
                 @NotNull @Pattern(regexp = "STOCK|MUTUAL_FUND|ETF|CRYPTOCURRENCY|BOND|OTHER") String type,
                 @NotNull @Pattern(regexp = "[A-Z]{3}") String currency, @PositiveOrZero Long version) implements MarketRequest {}

    record Price(@NotNull LocalDate date,
                 @NotNull @Pattern(regexp = PRECISE) @JsonDeserialize(using = DecimalStringDeserializer.class) String price)
            implements MarketRequest {}

    record Trade(@NotNull @Positive Long accountId,
                 @NotNull @Pattern(regexp = "BUY|SELL") String side,
                 @NotNull LocalDate date,
                 @NotNull @Pattern(regexp = PRECISE) @JsonDeserialize(using = DecimalStringDeserializer.class) String quantity,
                 @NotNull @Pattern(regexp = PRECISE) @JsonDeserialize(using = DecimalStringDeserializer.class) String unitPrice,
                 @NotNull @Pattern(regexp = PlanRequest.MONEY) @JsonDeserialize(using = DecimalStringDeserializer.class) String fees,
                 @Pattern(regexp = RATE) @JsonDeserialize(using = DecimalStringDeserializer.class) String rate)
            implements MarketRequest {}

    @JsonAnySetter
    default void rejectUnknown(String key, Object value) {
        throw new IllegalArgumentException("Unexpected market field");
    }
}
