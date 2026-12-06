package com.bondx.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record YieldRequest(
        Long bondId,
        @Valid CreateBondRequest inlineBond,
        @NotNull LocalDate settlementDate,
        @DecimalMin(value = "0.0001") BigDecimal cleanPrice,
        @DecimalMin(value = "0.0001") BigDecimal dirtyPrice,
        Integer maxIterations,
        BigDecimal tolerance,
        List<LocalDate> holidays
) {
}
