package com.bondx.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record PricingHistoryResponse(
        Long id,
        Long bondId,
        String isin,
        LocalDate settlementDate,
        BigDecimal cleanPrice,
        BigDecimal dirtyPrice,
        BigDecimal accruedInterest,
        BigDecimal ytm,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
        Instant calculatedAt
) {
}
