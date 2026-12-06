package com.bondx.engine.sensitivity;

import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.SensitivityResult;
import com.bondx.engine.model.YieldScenarioPoint;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.pricing.BondPricingEngine.DiscountedCashFlowPoint;
import com.bondx.engine.pricing.BondPricingEngine.PreparedValuation;
import com.bondx.util.BigDecimalMath;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Computes analytical Macaulay Duration, Modified Duration, Convexity, DV01,
 * and yield-shift scenario profiles comparing full revaluation with Taylor approximations.
 */
@Component
public class PriceSensitivityEngine {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;
    private static final BigDecimal BPS_DIVISOR = BigDecimal.valueOf(10_000);
    private static final BigDecimal HALF = new BigDecimal("0.5");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final List<Integer> DEFAULT_SHIFTS_BPS = List.of(-200, -100, -50, -25, 0, 25, 50, 100, 200);
    private static final int METRIC_SCALE = 6;

    private final BondPricingEngine pricingEngine;

    public PriceSensitivityEngine(BondPricingEngine pricingEngine) {
        this.pricingEngine = pricingEngine;
    }

    public SensitivityResult analyze(BondSpec spec, LocalDate settlementDate, BigDecimal baseYield) {
        return analyze(spec, settlementDate, baseYield, DEFAULT_SHIFTS_BPS, Collections.emptySet());
    }

    public SensitivityResult analyze(
            BondSpec spec,
            LocalDate settlementDate,
            BigDecimal baseYield,
            List<Integer> yieldShiftsBps,
            Set<LocalDate> holidays
    ) {
        Objects.requireNonNull(baseYield, "baseYield is required");
        List<Integer> shifts = (yieldShiftsBps == null || yieldShiftsBps.isEmpty())
                ? DEFAULT_SHIFTS_BPS
                : yieldShiftsBps;

        PreparedValuation valuation = pricingEngine.prepareValuation(spec, settlementDate, holidays);
        pricingEngine.validateYieldBase(baseYield, valuation.compoundingPeriodsPerYear());

        int m = valuation.compoundingPeriodsPerYear();
        BigDecimal mBd = BigDecimal.valueOf(m);
        BigDecimal base = BigDecimal.ONE.add(baseYield.divide(mBd, MC), MC);
        BigDecimal baseSquared = base.multiply(base, MC);
        BigDecimal mSquared = mBd.multiply(mBd, MC);

        BigDecimal rawDirty = BigDecimal.ZERO;
        BigDecimal weightedTimeYears = BigDecimal.ZERO;
        BigDecimal convexityNumerator = BigDecimal.ZERO;
        BigDecimal lnBase = BigDecimalMath.ln(base);
        BigDecimal baseInv = BigDecimal.ONE.divide(base, MC);
        BigDecimal prevExp = null;
        BigDecimal prevDf = null;

        for (DiscountedCashFlowPoint point : valuation.futureCashFlows()) {
            BigDecimal t = point.periodExponent();
            BigDecimal df;
            if (prevExp != null && t.subtract(prevExp, MC).compareTo(BigDecimal.ONE) == 0) {
                df = prevDf.multiply(baseInv, MC);
            } else {
                df = BigDecimalMath.powFromLn(lnBase, t.negate(), MC);
            }
            BigDecimal pv = point.cashFlowAmount().multiply(df, MC);
            rawDirty = rawDirty.add(pv, MC);

            BigDecimal timeYears = t.divide(mBd, MC);
            weightedTimeYears = weightedTimeYears.add(timeYears.multiply(pv, MC), MC);

            BigDecimal tTerm = t.multiply(t.add(BigDecimal.ONE, MC), MC);
            convexityNumerator = convexityNumerator.add(pv.multiply(tTerm, MC), MC);

            prevExp = t;
            prevDf = df;
        }

        BigDecimal macaulayDuration = weightedTimeYears.divide(rawDirty, MC);
        BigDecimal modifiedDuration = macaulayDuration.divide(base, MC);
        BigDecimal convexity = convexityNumerator.divide(rawDirty.multiply(mSquared, MC).multiply(baseSquared, MC), MC);
        BigDecimal dv01 = modifiedDuration.multiply(rawDirty, MC).divide(BPS_DIVISOR, MC);

        BigDecimal accrued = valuation.accruedInterest();
        BigDecimal baseDirty = rawDirty.setScale(spec.priceScale(), spec.roundingMode());
        BigDecimal baseClean = baseDirty.subtract(accrued);

        List<YieldScenarioPoint> scenarios = new ArrayList<>(shifts.size());
        for (int shiftBps : shifts) {
            BigDecimal dy = BigDecimal.valueOf(shiftBps).divide(BPS_DIVISOR, MC);
            BigDecimal shiftedYield = baseYield.add(dy, MC);
            pricingEngine.validateYieldBase(shiftedYield, m);

            BigDecimal shiftedRawDirty = pricingEngine.computePresentValue(valuation, shiftedYield);
            BigDecimal shiftedDirty = shiftedRawDirty.setScale(spec.priceScale(), spec.roundingMode());
            BigDecimal shiftedClean = shiftedDirty.subtract(accrued);

            BigDecimal durationDelta = modifiedDuration.negate()
                    .multiply(dy, MC)
                    .multiply(rawDirty, MC);
            BigDecimal convexityDelta = HALF.multiply(convexity, MC)
                    .multiply(dy.multiply(dy, MC), MC)
                    .multiply(rawDirty, MC);

            BigDecimal durApproxClean = rawDirty.add(durationDelta, MC)
                    .setScale(spec.priceScale(), spec.roundingMode())
                    .subtract(accrued);
            BigDecimal durConvApproxClean = rawDirty.add(durationDelta, MC).add(convexityDelta, MC)
                    .setScale(spec.priceScale(), spec.roundingMode())
                    .subtract(accrued);

            BigDecimal exactChange = shiftedClean.subtract(baseClean);
            BigDecimal pctChange = baseDirty.signum() == 0
                    ? BigDecimal.ZERO
                    : exactChange.divide(baseDirty, MC).multiply(HUNDRED, MC).setScale(4, RoundingMode.HALF_EVEN);

            scenarios.add(new YieldScenarioPoint(
                    shiftBps,
                    shiftedYield.setScale(8, RoundingMode.HALF_EVEN),
                    shiftedDirty,
                    shiftedClean,
                    durApproxClean,
                    durConvApproxClean,
                    exactChange,
                    pctChange
            ));
        }

        return new SensitivityResult(
                settlementDate,
                baseYield.setScale(8, RoundingMode.HALF_EVEN),
                baseDirty,
                baseClean,
                macaulayDuration.setScale(METRIC_SCALE, RoundingMode.HALF_EVEN),
                modifiedDuration.setScale(METRIC_SCALE, RoundingMode.HALF_EVEN),
                convexity.setScale(METRIC_SCALE, RoundingMode.HALF_EVEN),
                dv01.setScale(METRIC_SCALE, RoundingMode.HALF_EVEN),
                Collections.unmodifiableList(scenarios)
        );
    }
}
