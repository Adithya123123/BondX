package com.bondx.engine.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SensitivityResult(
        LocalDate settlementDate,
        BigDecimal baseYield,
        BigDecimal baseDirtyPrice,
        BigDecimal baseCleanPrice,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
        List<YieldScenarioPoint> scenarios
) {
}
