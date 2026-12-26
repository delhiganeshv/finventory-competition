package com.personalfinance.pojo.request;

import com.personalfinance.enums.CategoryType;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

public record CreateCategoryRequest(
        @NotNull CategoryType type,
        @NotBlank @Size(max = 80) @Pattern(regexp = "[^\\p{Cc}]+") String name,
        @Positive Long parentId,
        @Pattern(regexp = "briefcase|building|laptop|percent|gift|wallet|utensils|basket|car|house|bag|heart|book|film|plane|tag") String icon,
        @Pattern(regexp = "#[0-9A-Fa-f]{6}") String color) {
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown category property");
    }
}
