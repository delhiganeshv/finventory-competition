package com.personalfinance.model;

import java.math.BigDecimal;
import java.util.Currency;

public final class MonetaryAmount {
    private MonetaryAmount() {
    }

    public static void validate(BigDecimal amount, String currency) {
        int digits = Currency.getInstance(currency).getDefaultFractionDigits();
        if (digits < 0) {
            throw new IllegalArgumentException("Currency has no monetary units");
        }
        if (amount == null) {
            return; // Optional credit limit
        }
        if (amount.scale() > Math.min(digits, 4) || (long) amount.precision() - amount.scale() > 15) {
            throw new IllegalArgumentException("Amount exceeds currency or storage precision");
        }
    }
}
