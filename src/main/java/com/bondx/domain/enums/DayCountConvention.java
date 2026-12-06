package com.bondx.domain.enums;

/**
 * Supported day-count conventions with explicit variant identification.
 */
public enum DayCountConvention {
    /** Actual/Actual (ICMA Rule 251): period-relative fraction = actualDays / (frequency * periodDays). */
    ACT_ACT_ICMA,
    /** Actual/Actual (ISDA 2006): splits calendar years into 365-day and 366-day portions. */
    ACT_ACT_ISDA,
    /** Actual/360 money-market convention. */
    ACT_360,
    /** Actual/365 Fixed convention (ignores leap day in denominator). */
    ACT_365F,
    /** US 30/360 Bond Basis (with Feb EOM and D1/D2=31 adjustments). */
    THIRTY_360_US,
    /** Eurobond 30E/360 (caps D1 and D2 independently at 30). */
    THIRTY_E_360
}
