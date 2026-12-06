package com.bondx.engine.cashflow;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.CouponFrequency;
import com.bondx.domain.enums.StubType;
import com.bondx.engine.daycount.DayCountEngine;
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.util.BigDecimalMath;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Generates deterministic, chronologically ordered bond cash-flow schedules supporting
 * annual, semiannual, quarterly, monthly, zero-coupon, EOM preservation, irregular stubs,
 * and business-day payment adjustments.
 */
@Component
public class CashFlowScheduleGenerator {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;

    private final DayCountEngine dayCountEngine;
    private final BusinessDayAdjuster businessDayAdjuster;

    public CashFlowScheduleGenerator(DayCountEngine dayCountEngine, BusinessDayAdjuster businessDayAdjuster) {
        this.dayCountEngine = dayCountEngine;
        this.businessDayAdjuster = businessDayAdjuster;
    }

    public List<ScheduleCashFlow> generate(BondSpec spec) {
        return generate(spec, Collections.emptySet());
    }

    public List<ScheduleCashFlow> generate(BondSpec spec, Set<LocalDate> holidays) {
        if (spec.bondType() == BondType.ZERO_COUPON || spec.couponFrequency() == CouponFrequency.ZERO_COUPON) {
            LocalDate paymentDate = businessDayAdjuster.adjust(spec.maturityDate(), spec.businessDayConvention(), holidays);
            BigDecimal dcf = dayCountEngine.yearFraction(
                    spec.dayCountConvention(),
                    spec.issueDate(),
                    spec.maturityDate(),
                    spec.issueDate(),
                    spec.maturityDate(),
                    1);
            BigDecimal principal = spec.faceValue().setScale(spec.priceScale(), spec.roundingMode());
            return List.of(new ScheduleCashFlow(
                    1,
                    spec.issueDate(),
                    spec.maturityDate(),
                    paymentDate,
                    spec.issueDate(),
                    spec.maturityDate(),
                    dcf,
                    BigDecimal.ZERO.setScale(spec.priceScale(), spec.roundingMode()),
                    principal,
                    principal,
                    false
            ));
        }

        List<LocalDate> accrualBoundaries = buildAccrualBoundaries(spec);
        int freq = spec.couponFrequency().periodsPerYear();
        int monthsPerPeriod = spec.couponFrequency().monthsPerPeriod();
        boolean preserveEom = isEndOfMonth(spec.maturityDate());

        List<ScheduleCashFlow> cashFlows = new ArrayList<>(accrualBoundaries.size() - 1);
        for (int i = 0; i < accrualBoundaries.size() - 1; i++) {
            LocalDate periodStart = accrualBoundaries.get(i);
            LocalDate periodEnd = accrualBoundaries.get(i + 1);
            boolean isFirst = (i == 0);
            boolean isLast = (i == accrualBoundaries.size() - 2);

            LocalDate expectedRegularStart = stepMonths(periodEnd, -monthsPerPeriod, preserveEom);
            LocalDate expectedRegularEnd = stepMonths(periodStart, monthsPerPeriod, preserveEom);
            boolean isStub = isFirst
                    ? !periodStart.equals(expectedRegularStart)
                    : !periodEnd.equals(expectedRegularEnd);

            // ICMA reference period always reflects the notional regular coupon cycle.
            LocalDate refStart = isFirst ? expectedRegularStart : periodStart;
            LocalDate refEnd = isFirst ? periodEnd : expectedRegularEnd;

            BigDecimal dcf = dayCountEngine.yearFraction(
                    spec.dayCountConvention(),
                    periodStart,
                    periodEnd,
                    refStart,
                    refEnd,
                    freq);

            BigDecimal rawCoupon = spec.faceValue()
                    .multiply(spec.couponRate(), MC)
                    .multiply(dcf, MC);
            BigDecimal couponAmount = rawCoupon.setScale(spec.priceScale(), spec.roundingMode());
            BigDecimal principalAmount = isLast
                    ? spec.faceValue().setScale(spec.priceScale(), spec.roundingMode())
                    : BigDecimal.ZERO.setScale(spec.priceScale(), spec.roundingMode());
            BigDecimal totalAmount = couponAmount.add(principalAmount);

            LocalDate paymentDate = businessDayAdjuster.adjust(periodEnd, spec.businessDayConvention(), holidays);

            cashFlows.add(new ScheduleCashFlow(
                    i + 1,
                    periodStart,
                    periodEnd,
                    paymentDate,
                    refStart,
                    refEnd,
                    dcf,
                    couponAmount,
                    principalAmount,
                    totalAmount,
                    isStub
            ));
        }

        return Collections.unmodifiableList(cashFlows);
    }

    private List<LocalDate> buildAccrualBoundaries(BondSpec spec) {
        int months = spec.couponFrequency().monthsPerPeriod();
        LocalDate issue = spec.issueDate();
        LocalDate maturity = spec.maturityDate();
        LocalDate firstCoupon = spec.firstCouponDate();
        LocalDate penultimateCoupon = spec.penultimateCouponDate();

        List<LocalDate> boundaries = new ArrayList<>();
        boundaries.add(issue);

        if (firstCoupon != null && penultimateCoupon != null) {
            // Explicit front and back stub anchors.
            boolean eom = isEndOfMonth(firstCoupon);
            LocalDate cursor = firstCoupon;
            int step = 0;
            while (cursor.isBefore(penultimateCoupon)) {
                boundaries.add(cursor);
                step++;
                cursor = stepMonths(firstCoupon, step * months, eom);
            }
            boundaries.add(penultimateCoupon);
        } else if (firstCoupon != null) {
            boolean eom = isEndOfMonth(firstCoupon);
            LocalDate cursor = firstCoupon;
            int step = 0;
            while (cursor.isBefore(maturity)) {
                boundaries.add(cursor);
                step++;
                cursor = stepMonths(firstCoupon, step * months, eom);
            }
        } else if (penultimateCoupon != null) {
            boolean eom = isEndOfMonth(penultimateCoupon);
            List<LocalDate> backward = new ArrayList<>();
            LocalDate cursor = penultimateCoupon;
            int step = 0;
            while (cursor.isAfter(issue)) {
                backward.add(cursor);
                step++;
                cursor = stepMonths(penultimateCoupon, -step * months, eom);
            }
            Collections.reverse(backward);
            boundaries.addAll(backward);
        } else {
            // Standard backward generation from maturity preserves regular redemption schedule.
            boolean eom = isEndOfMonth(maturity);
            List<LocalDate> backward = new ArrayList<>();
            int step = 1;
            while (true) {
                LocalDate candidate = stepMonths(maturity, -step * months, eom);
                if (!candidate.isAfter(issue)) {
                    break;
                }
                backward.add(candidate);
                step++;
            }
            Collections.reverse(backward);
            if (spec.stubType() == StubType.LONG_FIRST && backward.size() >= 2) {
                backward.remove(0);
            }
            boundaries.addAll(backward);
        }

        if (!boundaries.get(boundaries.size() - 1).equals(maturity)) {
            boundaries.add(maturity);
        }
        return boundaries;
    }

    private LocalDate stepMonths(LocalDate anchor, int monthsOffset, boolean preserveEndOfMonth) {
        LocalDate shifted = anchor.plusMonths(monthsOffset);
        if (preserveEndOfMonth) {
            return shifted.withDayOfMonth(shifted.lengthOfMonth());
        }
        return shifted;
    }

    private boolean isEndOfMonth(LocalDate date) {
        return date.getDayOfMonth() == date.lengthOfMonth();
    }
}
