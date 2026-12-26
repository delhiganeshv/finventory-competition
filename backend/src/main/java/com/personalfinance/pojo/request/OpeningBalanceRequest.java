package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.LocalDate;

public record OpeningBalanceRequest(
        @NotNull @PositiveOrZero Long version,
        @NotNull @Size(max = 21) @JsonDeserialize(using = DecimalStringDeserializer.class) String openingBalance,
        @NotNull LocalDate openingDate) {
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown opening property");
    }
}
