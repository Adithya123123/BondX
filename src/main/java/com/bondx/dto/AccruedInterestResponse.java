package com.bondx.dto;

import com.bondx.domain.enums.DayCountConvention;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AccruedInterestResponse(
        Long bondId,
        String isin,
        LocalDate settlementDate,
        DayCountConvention dayCountConvention,
        BigDecimal accruedInterest
) {
}
