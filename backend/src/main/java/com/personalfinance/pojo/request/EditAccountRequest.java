package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record EditAccountRequest(
        @NotNull @PositiveOrZero Long version,
        @NotBlank @Size(max = 80) @Pattern(regexp = "[^\\p{Cc}]+") String name,
        @Pattern(regexp = "bank|cash|wallet|card|chart") String icon,
        @Pattern(regexp = "#[0-9A-Fa-f]{6}") String color,
        @Size(max = 20) @JsonDeserialize(using = DecimalStringDeserializer.class) String creditLimit) {

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Only display fields and credit limit are editable");
    }
}
