package com.bondx.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PricingRequest(
        Long bondId,
        @Valid CreateBondRequest inlineBond,
        @NotNull LocalDate settlementDate,
        BigDecimal annualYield,
        boolean useMarketData,
        boolean allowStaleMarketData,
        boolean persistResult,
        List<LocalDate> holidays
) {
}
