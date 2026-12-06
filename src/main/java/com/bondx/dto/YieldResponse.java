package com.bondx.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record YieldResponse(
        Long bondId,
        String isin,
        LocalDate settlementDate,
        BigDecimal ytm,
        int iterations,
        String methodUsed,
        BigDecimal residualPriceError,
        BigDecimal targetDirtyPrice,
        BigDecimal accruedInterest
) {
}
