package com.bondx.engine.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BondPriceResult(
        LocalDate settlementDate,
        BigDecimal yieldUsed,
        BigDecimal cleanPrice,
        BigDecimal dirtyPrice,
        BigDecimal accruedInterest,
        BigDecimal presentValue,
        int remainingCashFlowCount
) {
}
