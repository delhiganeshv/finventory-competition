package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.personalfinance.exception.InvalidFieldException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record TagRequest(@NotBlank @Pattern(regexp = "[^\\p{Cc}]+") String name) {
    public String normalized() {
        var value = name.strip();
        if (value.length() > 60) throw new InvalidFieldException("name");
        return value;
    }

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown tag property");
    }
}
