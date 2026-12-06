package com.bondx.engine.model;

import java.math.BigDecimal;

public record YieldScenarioPoint(
        int shiftBps,
        BigDecimal shiftedYield,
        BigDecimal exactDirtyPrice,
        BigDecimal exactCleanPrice,
        BigDecimal durationApproxCleanPrice,
        BigDecimal durationConvexityApproxCleanPrice,
        BigDecimal exactPriceChange,
        BigDecimal percentageChange
) {
}
