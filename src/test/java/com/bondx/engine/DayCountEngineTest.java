package com.bondx.engine;

import com.bondx.domain.enums.DayCountConvention;
import com.bondx.engine.daycount.DayCountEngine;
import com.bondx.exception.InvalidFinancialInputException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DayCountEngineTest {

    private final DayCountEngine engine = new DayCountEngine();

    @Test
    void act360AndAct365fHandleLeapYearBoundaryCorrectly() {
        LocalDate start = LocalDate.of(2024, 2, 28);
        LocalDate end = LocalDate.of(2024, 3, 2); // 3 days across Feb 29, 2024

        BigDecimal act360 = engine.yearFraction(DayCountConvention.ACT_360, start, end);
        BigDecimal act365 = engine.yearFraction(DayCountConvention.ACT_365F, start, end);

        assertEquals(new BigDecimal("0.0083333333"), act360.setScale(10, RoundingMode.HALF_EVEN));
        assertEquals(new BigDecimal("0.0082191781"), act365.setScale(10, RoundingMode.HALF_EVEN));
    }

    @Test
    void actActIsdaSplitsLeapAndNonLeapYears() {
        // 2023-07-01 to 2024-07-01: 184 days in 2023 (/365) + 182 days in 2024 (/366)
        LocalDate start = LocalDate.of(2023, 7, 1);
        LocalDate end = LocalDate.of(2024, 7, 1);
        BigDecimal expected = new BigDecimal("184").divide(new BigDecimal("365"), 12, RoundingMode.HALF_EVEN)
                .add(new BigDecimal("182").divide(new BigDecimal("366"), 12, RoundingMode.HALF_EVEN));

        BigDecimal actual = engine.yearFraction(DayCountConvention.ACT_ACT_ISDA, start, end);
        assertEquals(expected.setScale(10, RoundingMode.HALF_EVEN), actual.setScale(10, RoundingMode.HALF_EVEN));
    }

    @Test
    void actActIcmaUsesCouponPeriodDenominatorAndQuasiPeriodsForLongStubs() {
        // Semiannual coupon [2024-02-15, 2024-08-15] has 182 days. Full period = 182 / (2 * 182) = 0.5
        LocalDate pStart = LocalDate.of(2024, 2, 15);
        LocalDate pEnd = LocalDate.of(2024, 8, 15);
        BigDecimal full = engine.yearFraction(DayCountConvention.ACT_ACT_ICMA, pStart, pEnd, pStart, pEnd, 2);
        assertEquals(0, new BigDecimal("0.5").compareTo(full.stripTrailingZeros()));

        // Accrued 60 days into 182-day semiannual period => 60 / 364
        BigDecimal accrued = engine.yearFraction(
                DayCountConvention.ACT_ACT_ICMA, pStart, pStart.plusDays(60), pStart, pEnd, 2);
        assertEquals(new BigDecimal("0.1648351648"), accrued.setScale(10, RoundingMode.HALF_EVEN));
    }

    @Test
    void thirty360UsAndThirtyE360DifferOnMonthEnd31AndFebEom() {
        // 2024-01-31 to 2024-03-31: US 30/360 adjusts d1=30 and d2=30 -> 60/360
        // 2024-01-30 to 2024-03-31: US 30/360 d1=30 -> d2=30 -> 60/360; 2024-01-29 to 2024-03-31 -> 62/360 vs 30E/360 -> 61/360
        LocalDate d1 = LocalDate.of(2024, 1, 29);
        LocalDate d2 = LocalDate.of(2024, 3, 31);
        BigDecimal us = engine.yearFraction(DayCountConvention.THIRTY_360_US, d1, d2);
        BigDecimal euro = engine.yearFraction(DayCountConvention.THIRTY_E_360, d1, d2);

        assertEquals(new BigDecimal("0.1722222222"), us.setScale(10, RoundingMode.HALF_EVEN)); // 62 / 360
        assertEquals(new BigDecimal("0.1694444444"), euro.setScale(10, RoundingMode.HALF_EVEN)); // 61 / 360

        // Feb EOM under US 30/360: 2023-02-28 to 2024-02-29 => both Feb EOM -> d1=30, d2=30 => 360/360 = 1.0
        BigDecimal febEom = engine.yearFraction(
                DayCountConvention.THIRTY_360_US,
                LocalDate.of(2023, 2, 28),
                LocalDate.of(2024, 2, 29));
        assertEquals(0, BigDecimal.ONE.compareTo(febEom.stripTrailingZeros()));
    }

    @Test
    void rejectsReversedDates() {
        assertThrows(InvalidFinancialInputException.class, () ->
                engine.yearFraction(DayCountConvention.ACT_365F, LocalDate.of(2025, 5, 1), LocalDate.of(2025, 4, 1)));
    }
}
