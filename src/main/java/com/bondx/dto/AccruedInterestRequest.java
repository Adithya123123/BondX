package com.bondx.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record AccruedInterestRequest(
        Long bondId,
        @Valid CreateBondRequest inlineBond,
        @NotNull LocalDate settlementDate,
        List<LocalDate> holidays
) {
}
