package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.personalfinance.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.LocalDate;

public record CreateAccountRequest(
        @NotBlank @Size(max = 80) @Pattern(regexp = "[^\\p{Cc}]+") String name,
        @NotNull AccountType type,
        @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
        @Pattern(regexp = "bank|cash|wallet|card|chart") String icon,
        @Pattern(regexp = "#[0-9A-Fa-f]{6}") String color,
        @NotNull @Size(max = 21) @JsonDeserialize(using = DecimalStringDeserializer.class) String openingBalance,
        @NotNull LocalDate openingDate,
        @Size(max = 20) @JsonDeserialize(using = DecimalStringDeserializer.class) String creditLimit) {

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown account property");
    }
}
