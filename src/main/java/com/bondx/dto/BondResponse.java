package com.bondx.dto;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.CouponFrequency;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BondResponse(
        Long id,
        String isin,
        String issuer,
        String bondName,
        BondType bondType,
        BigDecimal faceValue,
        BigDecimal couponRate,
        CouponFrequency couponFrequency,
        LocalDate issueDate,
        LocalDate firstCouponDate,
        LocalDate penultimateCouponDate,
        LocalDate maturityDate,
        String currency,
        String status,
        BondConventionDto conventions,
        Instant createdAt,
        Instant updatedAt
) {
}
