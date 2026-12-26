package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record TransactionActionRequest(
        @NotNull @Min(0) Long version,
        @Pattern(regexp = "[0-9]{4}-[0-9]{2}-[0-9]{2}") String date) {
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown action property");
    }
}
