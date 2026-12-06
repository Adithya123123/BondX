package com.bondx.domain.enums;

public enum YieldCompounding {
    /** Periodic street compounding at the bond's coupon frequency (semiannual for zero-coupon bonds). */
    PERIODIC,
    /** Effective annual compounding: (1 + y)^(-t_years). */
    ANNUAL
}
