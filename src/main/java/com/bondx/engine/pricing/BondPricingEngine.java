package com.bondx.engine.pricing;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.YieldCompounding;
import com.bondx.engine.cashflow.CashFlowScheduleGenerator;
import com.bondx.engine.daycount.DayCountEngine;
import com.bondx.engine.model.BondPriceResult;
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.util.BigDecimalMath;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic fixed-income bond pricing engine using BigDecimal (DECIMAL128 internal precision).
 */
@Component
public class BondPricingEngine {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;

    private final DayCountEngine dayCountEngine;
    private final CashFlowScheduleGenerator scheduleGenerator;

    public BondPricingEngine(DayCountEngine dayCountEngine, CashFlowScheduleGenerator scheduleGenerator) {
        this.dayCountEngine = dayCountEngine;
        this.scheduleGenerator = scheduleGenerator;
    }

    public BondPriceResult price(BondSpec spec, LocalDate settlementDate, BigDecimal annualYield) {
        return price(spec, settlementDate, annualYield, Collections.emptySet());
    }

    public BondPriceResult price(
            BondSpec spec,
            LocalDate settlementDate,
            BigDecimal annualYield,
            Set<LocalDate> holidays
    ) {
        Objects.requireNonNull(annualYield, "annualYield is required");
        PreparedValuation valuation = prepareValuation(spec, settlementDate, holidays);
        validateYieldBase(annualYield, valuation.compoundingPeriodsPerYear());

        BigDecimal rawPv = computePresentValue(valuation, annualYield);
        BigDecimal dirtyPrice = rawPv.setScale(spec.priceScale(), spec.roundingMode());
        BigDecimal accrued = valuation.accruedInterest();
        // Computing clean = dirty - accrued guarantees clean + accrued == dirty at output scale.
        BigDecimal cleanPrice = dirtyPrice.subtract(accrued);

        return new BondPriceResult(
                settlementDate,
                annualYield,
                cleanPrice,
                dirtyPrice,
                accrued,
                dirtyPrice,
                valuation.futureCashFlows().size()
        );
    }

    public BigDecimal computeAccruedInterest(BondSpec spec, LocalDate settlementDate) {
        return computeAccruedInterest(spec, settlementDate, Collections.emptySet());
    }

    public BigDecimal computeAccruedInterest(BondSpec spec, LocalDate settlementDate, Set<LocalDate> holidays) {
        return prepareValuation(spec, settlementDate, holidays).accruedInterest();
    }

    public PreparedValuation prepareValuation(BondSpec spec, LocalDate settlementDate, Set<LocalDate> holidays) {
        Objects.requireNonNull(spec, "BondSpec is required");
        Objects.requireNonNull(settlementDate, "settlementDate is required");

        if (settlementDate.isBefore(spec.issueDate())) {
            throw new InvalidFinancialInputException(
                    "Settlement date (" + settlementDate + ") cannot be before issue date (" + spec.issueDate() + ")");
        }
        if (!settlementDate.isBefore(spec.maturityDate())) {
            throw new InvalidFinancialInputException(
                    "Settlement date (" + settlementDate + ") must be strictly before maturity date (" + spec.maturityDate() + ")");
        }

        List<ScheduleCashFlow> schedule = scheduleGenerator.generate(spec, holidays);
        BigDecimal accrued = computeAccruedFromSchedule(spec, settlementDate, schedule);
        int m = spec.compoundingPeriodsPerYear();
        BigDecimal mBd = BigDecimal.valueOf(m);

        List<DiscountedCashFlowPoint> futureFlows = new ArrayList<>();
        BigDecimal cumulativePeriod = BigDecimal.ZERO;
        boolean firstFuture = true;

        for (ScheduleCashFlow cf : schedule) {
            if (!cf.accrualEndDate().isAfter(settlementDate)) {
                continue;
            }
            BigDecimal periodExponent;
            if (spec.bondType() == BondType.ZERO_COUPON || spec.yieldCompounding() == YieldCompounding.ANNUAL) {
                BigDecimal yearFrac = dayCountEngine.yearFraction(
                        spec.dayCountConvention(),
                        settlementDate,
                        cf.accrualEndDate(),
                        cf.referencePeriodStart(),
                        cf.referencePeriodEnd(),
                        m);
                periodExponent = yearFrac.multiply(mBd, MC);
            } else {
                if (firstFuture) {
                    BigDecimal remDcf = dayCountEngine.yearFraction(
                            spec.dayCountConvention(),
                            settlementDate,
                            cf.accrualEndDate(),
                            cf.referencePeriodStart(),
                            cf.referencePeriodEnd(),
                            spec.couponFrequency().periodsPerYear());
                    cumulativePeriod = remDcf.multiply(mBd, MC);
                    firstFuture = false;
                } else {
                    cumulativePeriod = cumulativePeriod.add(cf.dayCountFraction().multiply(mBd, MC), MC);
                }
                periodExponent = cumulativePeriod;
            }
            futureFlows.add(new DiscountedCashFlowPoint(cf.totalAmount(), periodExponent));
        }

        if (futureFlows.isEmpty()) {
            throw new InvalidFinancialInputException("No future cash flows remain after settlement date " + settlementDate);
        }

        return new PreparedValuation(accrued, Collections.unmodifiableList(futureFlows), m);
    }

    public BigDecimal computePresentValue(PreparedValuation valuation, BigDecimal annualYield) {
        int m = valuation.compoundingPeriodsPerYear();
        validateYieldBase(annualYield, m);
        BigDecimal base = BigDecimal.ONE.add(annualYield.divide(BigDecimal.valueOf(m), MC), MC);
        BigDecimal lnBase = BigDecimalMath.ln(base);
        BigDecimal baseInv = BigDecimal.ONE.divide(base, MC);

        BigDecimal pv = BigDecimal.ZERO;
        BigDecimal prevExp = null;
        BigDecimal prevDf = null;

        for (DiscountedCashFlowPoint point : valuation.futureCashFlows()) {
            BigDecimal t = point.periodExponent();
            BigDecimal discountFactor;
            if (prevExp != null && t.subtract(prevExp, MC).compareTo(BigDecimal.ONE) == 0) {
                discountFactor = prevDf.multiply(baseInv, MC);
            } else {
                discountFactor = BigDecimalMath.powFromLn(lnBase, t.negate(), MC);
            }
            pv = pv.add(point.cashFlowAmount().multiply(discountFactor, MC), MC);
            prevExp = t;
            prevDf = discountFactor;
        }
        return pv;
    }

    public void validateYieldBase(BigDecimal annualYield, int periodsPerYear) {
        BigDecimal periodicRate = annualYield.divide(BigDecimal.valueOf(periodsPerYear), MC);
        if (BigDecimal.ONE.add(periodicRate, MC).signum() <= 0) {
            throw new InvalidFinancialInputException(
                    "Yield " + annualYield + " results in non-positive compounding base (1 + y/" + periodsPerYear + ")");
        }
    }

    private BigDecimal computeAccruedFromSchedule(
            BondSpec spec,
            LocalDate settlementDate,
            List<ScheduleCashFlow> schedule
    ) {
        if (spec.bondType() == BondType.ZERO_COUPON) {
            return BigDecimal.ZERO.setScale(spec.priceScale(), spec.roundingMode());
        }

        for (ScheduleCashFlow cf : schedule) {
            if (!settlementDate.isBefore(cf.accrualStartDate()) && settlementDate.isBefore(cf.accrualEndDate())) {
                if (settlementDate.equals(cf.accrualStartDate())) {
                    return BigDecimal.ZERO.setScale(spec.priceScale(), spec.roundingMode());
                }
                BigDecimal accruedDcf = dayCountEngine.yearFraction(
                        spec.dayCountConvention(),
                        cf.accrualStartDate(),
                        settlementDate,
                        cf.referencePeriodStart(),
                        cf.referencePeriodEnd(),
                        spec.couponFrequency().periodsPerYear());
                return spec.faceValue()
                        .multiply(spec.couponRate(), MC)
                        .multiply(accruedDcf, MC)
                        .setScale(spec.priceScale(), spec.roundingMode());
            }
        }
        return BigDecimal.ZERO.setScale(spec.priceScale(), spec.roundingMode());
    }

    public record DiscountedCashFlowPoint(BigDecimal cashFlowAmount, BigDecimal periodExponent) {
    }

    public record PreparedValuation(
            BigDecimal accruedInterest,
            List<DiscountedCashFlowPoint> futureCashFlows,
            int compoundingPeriodsPerYear
    ) {
    }
}
