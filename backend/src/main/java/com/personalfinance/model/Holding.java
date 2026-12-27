package com.personalfinance.model;

import com.personalfinance.exception.BusinessConflictException;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static java.math.BigDecimal.ZERO;

/** Replay only posted trades in business-date and event-ID order. */
public class Holding {
    private BigDecimal units = ZERO;
    private BigDecimal cost = ZERO;
    private BigDecimal realized = ZERO;

    public void buy(BigDecimal quantity, BigDecimal acquisition) {
        units = units.add(quantity);
        cost = cost.add(acquisition);
    }

    public void sell(BigDecimal quantity, BigDecimal proceeds) {
        if (quantity.compareTo(units) > 0) throw new BusinessConflictException();
        // Allocate from the unrounded pool. The last disposal consumes every residual digit.
        var disposed = quantity.compareTo(units) == 0 ? cost
                : cost.multiply(quantity).divide(units, 40, RoundingMode.HALF_EVEN);
        cost = cost.subtract(disposed);
        units = units.subtract(quantity);
        realized = realized.add(proceeds.subtract(disposed));
    }

    public BigDecimal quantity() { return units; }
    public BigDecimal cost() { return cost; }
    public BigDecimal realized() { return realized; }
    public BigDecimal average() {
        return units.signum() == 0 ? ZERO : cost.divide(units, 12, RoundingMode.HALF_UP);
    }
}
