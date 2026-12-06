package com.bondx.dto;

import com.bondx.engine.model.SensitivityResult;
import com.bondx.marketdata.MarketDataQuote;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PricingResponse(
        Long calculationId,
        Long bondId,
        String isin,
        LocalDate settlementDate,
        BigDecimal yieldUsed,
        BigDecimal cleanPrice,
        BigDecimal dirtyPrice,
        BigDecimal accruedInterest,
        BigDecimal presentValue,
        int remainingCashFlowCount,
        SensitivityResult riskMetrics,
        MarketDataQuote marketDataUsed
) {
}
