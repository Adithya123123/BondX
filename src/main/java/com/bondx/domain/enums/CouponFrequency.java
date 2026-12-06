package com.bondx.domain.enums;

public enum CouponFrequency {
    ANNUAL(1, 12),
    SEMIANNUAL(2, 6),
    QUARTERLY(4, 3),
    MONTHLY(12, 1),
    ZERO_COUPON(0, 0);

    private final int periodsPerYear;
    private final int monthsPerPeriod;

    CouponFrequency(int periodsPerYear, int monthsPerPeriod) {
        this.periodsPerYear = periodsPerYear;
        this.monthsPerPeriod = monthsPerPeriod;
    }

    public int periodsPerYear() {
        return periodsPerYear;
    }

    public int monthsPerPeriod() {
        return monthsPerPeriod;
    }
}
