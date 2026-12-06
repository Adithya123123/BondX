package com.bondx.engine.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record YieldResult(
        LocalDate settlementDate,
        BigDecimal ytm,
        int iterations,
        String methodUsed,
        BigDecimal residualPriceError,
        BigDecimal targetDirtyPrice,
        BigDecimal accruedInterest
) {
}
