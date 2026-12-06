package com.bondx.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SensitivityRequest(
        Long bondId,
        @Valid CreateBondRequest inlineBond,
        @NotNull LocalDate settlementDate,
        @NotNull BigDecimal baseYield,
        List<Integer> yieldShiftsBps,
        List<LocalDate> holidays
) {
}
