package com.personalfinance.pojo.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.ZoneId;
import java.util.Currency;
import java.util.Set;
import java.util.stream.Collectors;

public record PreferencesRequest(
        @Schema(description = "ISO 4217 currency code", example = "INR")
        @NotNull @Pattern(regexp = "[A-Z]{3}") String reportingCurrency,
        @Schema(description = "IANA zone ID", example = "Asia/Kolkata")
        @NotNull String timezone,
        @Schema(allowableValues = {"LIGHT", "DARK", "SYSTEM"})
        @NotNull @Pattern(regexp = "LIGHT|DARK|SYSTEM") String appearance,
        @Schema(description = "Six-digit hex accent. #005151 selects adaptive deep teal.", example = "#005151")
        @NotNull @Pattern(regexp = "#[0-9A-Fa-f]{6}") String accent) {

    private static final Set<String> ZONES = ZoneId.getAvailableZoneIds();
    private static final Set<String> CURRENCIES = Currency.getAvailableCurrencies().stream()
            .filter(currency -> currency.getDefaultFractionDigits() >= 0)
            .map(Currency::getCurrencyCode)
            .collect(Collectors.toUnmodifiableSet());

    @AssertTrue
    @JsonIgnore
    public boolean isReportingCurrencySupported() {
        return reportingCurrency == null || CURRENCIES.contains(reportingCurrency);
    }

    @AssertTrue
    @JsonIgnore
    public boolean isTimezoneSupported() {
        return timezone == null || ZONES.contains(timezone);
    }

    @JsonAnySetter
    public void rejectUnknownProperty(String name, Object value) {
        throw new IllegalArgumentException("Unexpected preference field.");
    }
}
