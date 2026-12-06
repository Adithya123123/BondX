package com.bondx.engine.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ScheduleCashFlow(
        int sequenceNumber,
        LocalDate accrualStartDate,
        LocalDate accrualEndDate,
        LocalDate paymentDate,
        LocalDate referencePeriodStart,
        LocalDate referencePeriodEnd,
        BigDecimal dayCountFraction,
        BigDecimal couponAmount,
        BigDecimal principalAmount,
        BigDecimal totalAmount,
        boolean stub
) {
}
