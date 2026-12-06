package com.bondx.engine.model;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.BusinessDayConvention;
import com.bondx.domain.enums.CouponFrequency;
import com.bondx.domain.enums.DayCountConvention;
import com.bondx.domain.enums.StubType;
import com.bondx.domain.enums.YieldCompounding;
import com.bondx.exception.InvalidFinancialInputException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Immutable financial term-sheet and convention specification consumed by the pricing engine.
 */
public record BondSpec(
        String isin,
        BondType bondType,
        BigDecimal faceValue,
        BigDecimal couponRate,
        CouponFrequency couponFrequency,
        LocalDate issueDate,
        LocalDate firstCouponDate,
        LocalDate penultimateCouponDate,
        LocalDate maturityDate,
        DayCountConvention dayCountConvention,
        BusinessDayConvention businessDayConvention,
        YieldCompounding yieldCompounding,
        RoundingMode roundingMode,
        int priceScale,
        StubType stubType
) {
    public BondSpec {
        Objects.requireNonNull(bondType, "bondType is required");
        Objects.requireNonNull(faceValue, "faceValue is required");
        Objects.requireNonNull(couponRate, "couponRate is required");
        Objects.requireNonNull(couponFrequency, "couponFrequency is required");
        Objects.requireNonNull(issueDate, "issueDate is required");
        Objects.requireNonNull(maturityDate, "maturityDate is required");
        Objects.requireNonNull(dayCountConvention, "dayCountConvention is required");
        Objects.requireNonNull(businessDayConvention, "businessDayConvention is required");
        Objects.requireNonNull(yieldCompounding, "yieldCompounding is required");
        Objects.requireNonNull(roundingMode, "roundingMode is required");
        Objects.requireNonNull(stubType, "stubType is required");

        if (faceValue.signum() <= 0) {
            throw new InvalidFinancialInputException("Face value must be strictly positive");
        }
        if (couponRate.signum() < 0) {
            throw new InvalidFinancialInputException("Coupon rate cannot be negative");
        }
        if (!maturityDate.isAfter(issueDate)) {
            throw new InvalidFinancialInputException("Maturity date must be strictly after issue date");
        }
        if (bondType == BondType.ZERO_COUPON && couponRate.signum() != 0) {
            throw new InvalidFinancialInputException("Zero-coupon bond must have couponRate = 0");
        }
        if (bondType == BondType.FIXED_RATE && couponFrequency == CouponFrequency.ZERO_COUPON) {
            throw new InvalidFinancialInputException("Fixed-rate bond cannot use ZERO_COUPON frequency");
        }
        if (firstCouponDate != null && (!firstCouponDate.isAfter(issueDate) || firstCouponDate.isAfter(maturityDate))) {
            throw new InvalidFinancialInputException("firstCouponDate must lie strictly after issueDate and not after maturityDate");
        }
        if (penultimateCouponDate != null && (!penultimateCouponDate.isAfter(issueDate) || !penultimateCouponDate.isBefore(maturityDate))) {
            throw new InvalidFinancialInputException("penultimateCouponDate must lie strictly between issueDate and maturityDate");
        }
        if (firstCouponDate != null && penultimateCouponDate != null && !penultimateCouponDate.isAfter(firstCouponDate)) {
            throw new InvalidFinancialInputException("penultimateCouponDate must be after firstCouponDate");
        }
        if (priceScale < 2 || priceScale > 10) {
            throw new InvalidFinancialInputException("priceScale must be between 2 and 10");
        }
    }

    public int compoundingPeriodsPerYear() {
        if (yieldCompounding == YieldCompounding.ANNUAL) {
            return 1;
        }
        return couponFrequency == CouponFrequency.ZERO_COUPON ? 2 : couponFrequency.periodsPerYear();
    }
}
