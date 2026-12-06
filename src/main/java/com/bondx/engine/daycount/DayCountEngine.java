package com.bondx.engine.daycount;

import com.bondx.domain.enums.DayCountConvention;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.util.BigDecimalMath;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Stateless, thread-safe day-count fraction calculator supporting major fixed-income conventions.
 */
@Component
public class DayCountEngine {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;
    private static final BigDecimal BD_360 = BigDecimal.valueOf(360);
    private static final BigDecimal BD_365 = BigDecimal.valueOf(365);
    private static final BigDecimal BD_366 = BigDecimal.valueOf(366);
    private static final BigDecimal BD_30 = BigDecimal.valueOf(30);

    public BigDecimal yearFraction(
            DayCountConvention convention,
            LocalDate startDate,
            LocalDate endDate
    ) {
        return yearFraction(convention, startDate, endDate, null, null, 1);
    }

    public BigDecimal yearFraction(
            DayCountConvention convention,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate refPeriodStart,
            LocalDate refPeriodEnd,
            int periodsPerYear
    ) {
        Objects.requireNonNull(convention, "dayCountConvention is required");
        Objects.requireNonNull(startDate, "startDate is required");
        Objects.requireNonNull(endDate, "endDate is required");

        if (endDate.isBefore(startDate)) {
            throw new InvalidFinancialInputException(
                    "Day-count endDate (" + endDate + ") cannot precede startDate (" + startDate + ")");
        }
        if (startDate.equals(endDate)) {
            return BigDecimal.ZERO;
        }

        return switch (convention) {
            case ACT_360 -> actualDays(startDate, endDate).divide(BD_360, MC);
            case ACT_365F -> actualDays(startDate, endDate).divide(BD_365, MC);
            case ACT_ACT_ISDA -> actActIsda(startDate, endDate);
            case ACT_ACT_ICMA -> actActIcma(startDate, endDate, refPeriodStart, refPeriodEnd, periodsPerYear);
            case THIRTY_360_US -> thirty360Us(startDate, endDate);
            case THIRTY_E_360 -> thirtyE360(startDate, endDate);
        };
    }

    private BigDecimal actualDays(LocalDate start, LocalDate end) {
        return BigDecimal.valueOf(ChronoUnit.DAYS.between(start, end));
    }

    /**
     * ISDA 2006 Actual/Actual: splits [start, end) at Jan 1 boundaries and divides
     * days in each calendar year by 366 (leap year) or 365 (non-leap year).
     */
    private BigDecimal actActIsda(LocalDate start, LocalDate end) {
        BigDecimal total = BigDecimal.ZERO;
        for (int year = start.getYear(); year <= end.getYear(); year++) {
            LocalDate yearStart = LocalDate.of(year, 1, 1);
            LocalDate nextYearStart = LocalDate.of(year + 1, 1, 1);
            LocalDate segStart = start.isAfter(yearStart) ? start : yearStart;
            LocalDate segEnd = end.isBefore(nextYearStart) ? end : nextYearStart;
            long days = ChronoUnit.DAYS.between(segStart, segEnd);
            if (days > 0) {
                BigDecimal denom = Year.isLeap(year) ? BD_366 : BD_365;
                total = total.add(BigDecimal.valueOf(days).divide(denom, MC), MC);
            }
        }
        return total;
    }

    /**
     * ICMA Rule 251 Actual/Actual: divides actual days by (frequency * referencePeriodDays).
     * Handles long stubs by summing across quasi-coupon intervals when endDate exceeds refPeriodEnd,
     * and falls back to ISDA when no reference period is available.
     */
    private BigDecimal actActIcma(
            LocalDate start,
            LocalDate end,
            LocalDate refPeriodStart,
            LocalDate refPeriodEnd,
            int periodsPerYear
    ) {
        if (refPeriodStart == null || refPeriodEnd == null || !refPeriodEnd.isAfter(refPeriodStart) || periodsPerYear <= 0) {
            return actActIsda(start, end);
        }

        int monthsPerPeriod = Math.max(1, 12 / periodsPerYear);
        if (!start.isBefore(refPeriodStart) && !end.isAfter(refPeriodEnd)) {
            long numDays = ChronoUnit.DAYS.between(start, end);
            long denomDays = ChronoUnit.DAYS.between(refPeriodStart, refPeriodEnd);
            return BigDecimal.valueOf(numDays)
                    .divide(BigDecimal.valueOf((long) periodsPerYear * denomDays), MC);
        }

        // Walk quasi-coupon periods forward so long stubs and multi-period spans remain exact under ICMA.
        BigDecimal sum = BigDecimal.ZERO;
        LocalDate cursorStart = refPeriodStart;
        LocalDate cursorEnd = refPeriodEnd;
        while (cursorStart.isAfter(start)) {
            cursorEnd = cursorStart;
            cursorStart = cursorStart.minusMonths(monthsPerPeriod);
        }

        while (cursorStart.isBefore(end)) {
            LocalDate overlapStart = start.isAfter(cursorStart) ? start : cursorStart;
            LocalDate overlapEnd = end.isBefore(cursorEnd) ? end : cursorEnd;
            if (overlapEnd.isAfter(overlapStart)) {
                long overlapDays = ChronoUnit.DAYS.between(overlapStart, overlapEnd);
                long quasiDays = ChronoUnit.DAYS.between(cursorStart, cursorEnd);
                sum = sum.add(
                        BigDecimal.valueOf(overlapDays)
                                .divide(BigDecimal.valueOf((long) periodsPerYear * quasiDays), MC),
                        MC);
            }
            cursorStart = cursorEnd;
            cursorEnd = cursorEnd.plusMonths(monthsPerPeriod);
        }
        return sum;
    }

    /**
     * US 30/360 Bond Basis (ISDA 2006 Section 4.16(f)):
     * - If d1 and d2 are both last days of Feb -> d2 = 30.
     * - If d1 is last day of Feb -> d1 = 30.
     * - If d2 == 31 and d1 >= 30 -> d2 = 30.
     * - If d1 == 31 -> d1 = 30.
     */
    private BigDecimal thirty360Us(LocalDate start, LocalDate end) {
        int y1 = start.getYear();
        int m1 = start.getMonthValue();
        int d1 = start.getDayOfMonth();

        int y2 = end.getYear();
        int m2 = end.getMonthValue();
        int d2 = end.getDayOfMonth();

        boolean startLastFeb = (m1 == 2 && d1 == start.lengthOfMonth());
        boolean endLastFeb = (m2 == 2 && d2 == end.lengthOfMonth());

        if (startLastFeb && endLastFeb) {
            d2 = 30;
        }
        if (startLastFeb) {
            d1 = 30;
        }
        if (d2 == 31 && (d1 == 30 || d1 == 31)) {
            d2 = 30;
        }
        if (d1 == 31) {
            d1 = 30;
        }

        return compute30360Fraction(y1, m1, d1, y2, m2, d2);
    }

    /**
     * Eurobond 30E/360 (ISDA 2006 Section 4.16(g)): caps d1 and d2 independently at 30.
     */
    private BigDecimal thirtyE360(LocalDate start, LocalDate end) {
        int d1 = Math.min(start.getDayOfMonth(), 30);
        int d2 = Math.min(end.getDayOfMonth(), 30);
        return compute30360Fraction(
                start.getYear(), start.getMonthValue(), d1,
                end.getYear(), end.getMonthValue(), d2);
    }

    private BigDecimal compute30360Fraction(int y1, int m1, int d1, int y2, int m2, int d2) {
        BigDecimal days = BigDecimal.valueOf(360L * (y2 - y1))
                .add(BD_30.multiply(BigDecimal.valueOf(m2 - m1), MC), MC)
                .add(BigDecimal.valueOf(d2 - d1), MC);
        return days.divide(BD_360, MC);
    }
}
