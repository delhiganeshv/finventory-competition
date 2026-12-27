package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RefundRequest(
        @NotNull @Min(0) Long version,
        @NotNull @Pattern(regexp = "[0-9]{1,15}(\\.[0-9]{1,4})?")
        @JsonDeserialize(using = DecimalStringDeserializer.class) String amount,
        @NotNull @Pattern(regexp = "[0-9]{4}-[0-9]{2}-[0-9]{2}") String date,
        @Size(max = 1000) @Pattern(regexp = "[^\\p{Cc}&&[^\\r\\n\\t]]*") String notes) {

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("Unknown refund property");
    }
}
