package com.bondx.engine.yield;

import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.YieldResult;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.pricing.BondPricingEngine.DiscountedCashFlowPoint;
import com.bondx.engine.pricing.BondPricingEngine.PreparedValuation;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.exception.YieldConvergenceException;
import com.bondx.util.BigDecimalMath;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * Computes Yield to Maturity (YTM) via bracketed Newton-Raphson with automatic bisection fallback.
 */
@Component
public class YieldCalculationEngine {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;
    private static final BigDecimal DEFAULT_TOLERANCE = new BigDecimal("1E-12");
    private static final BigDecimal DERIVATIVE_FLOOR = new BigDecimal("1E-18");
    private static final BigDecimal HALF = new BigDecimal("0.5");
    private static final int MAX_ITERATIONS = 150;
    private static final int YIELD_OUTPUT_SCALE = 8;

    private final BondPricingEngine pricingEngine;

    public YieldCalculationEngine(BondPricingEngine pricingEngine) {
        this.pricingEngine = pricingEngine;
    }

    public YieldResult solveYtmFromCleanPrice(BondSpec spec, LocalDate settlementDate, BigDecimal cleanPrice) {
        return solveYtmFromCleanPrice(spec, settlementDate, cleanPrice, Collections.emptySet(), MAX_ITERATIONS, DEFAULT_TOLERANCE);
    }

    public YieldResult solveYtmFromCleanPrice(
            BondSpec spec,
            LocalDate settlementDate,
            BigDecimal cleanPrice,
            Set<LocalDate> holidays,
            int maxIterations,
            BigDecimal tolerance
    ) {
        Objects.requireNonNull(cleanPrice, "cleanPrice is required");
        if (cleanPrice.signum() <= 0) {
            throw new InvalidFinancialInputException("Target clean price must be strictly positive");
        }
        PreparedValuation valuation = pricingEngine.prepareValuation(spec, settlementDate, holidays);
        BigDecimal targetDirty = cleanPrice.add(valuation.accruedInterest());
        return solveInternal(spec, settlementDate, valuation, targetDirty, maxIterations, tolerance);
    }

    public YieldResult solveYtmFromDirtyPrice(
            BondSpec spec,
            LocalDate settlementDate,
            BigDecimal dirtyPrice,
            Set<LocalDate> holidays,
            int maxIterations,
            BigDecimal tolerance
    ) {
        Objects.requireNonNull(dirtyPrice, "dirtyPrice is required");
        if (dirtyPrice.signum() <= 0) {
            throw new InvalidFinancialInputException("Target dirty price must be strictly positive");
        }
        PreparedValuation valuation = pricingEngine.prepareValuation(spec, settlementDate, holidays);
        return solveInternal(spec, settlementDate, valuation, dirtyPrice, maxIterations, tolerance);
    }

    private YieldResult solveInternal(
            BondSpec spec,
            LocalDate settlementDate,
            PreparedValuation valuation,
            BigDecimal targetDirty,
            int maxIterations,
            BigDecimal tolerance
    ) {
        if (maxIterations <= 0) {
            throw new InvalidFinancialInputException("maxIterations must be positive");
        }
        if (tolerance == null || tolerance.signum() <= 0) {
            throw new InvalidFinancialInputException("tolerance must be positive");
        }

        int m = valuation.compoundingPeriodsPerYear();
        // Lower bound sits just above the singularity y = -m where 1 + y/m = 0.
        BigDecimal low = BigDecimal.valueOf(-m).add(new BigDecimal("0.0001"), MC);
        BigDecimal high = BigDecimal.ONE;

        BigDecimal fLow = evaluateObjective(valuation, targetDirty, low);
        BigDecimal fHigh = evaluateObjective(valuation, targetDirty, high);

        int expandSteps = 0;
        while (fHigh.signum() > 0 && expandSteps < 20) {
            high = high.multiply(BigDecimal.valueOf(2), MC);
            fHigh = evaluateObjective(valuation, targetDirty, high);
            expandSteps++;
        }

        if (fLow.signum() < 0 || fHigh.signum() > 0) {
            throw new YieldConvergenceException(
                    "Unable to bracket YTM root for target dirty price " + targetDirty);
        }

        // Initial guess: coupon rate if positive, else midpoint.
        BigDecimal guess = spec.couponRate().signum() > 0 ? spec.couponRate() : new BigDecimal("0.05");
        if (guess.compareTo(low) <= 0 || guess.compareTo(high) >= 0) {
            guess = low.add(high, MC).multiply(HALF, MC);
        }

        boolean usedBisection = false;
        BigDecimal priceScaleTolerance = tolerance.multiply(spec.faceValue().max(BigDecimal.ONE), MC);

        for (int iter = 1; iter <= maxIterations; iter++) {
            EvalResult eval = evaluatePriceAndDerivative(valuation, guess);
            BigDecimal fVal = eval.price().subtract(targetDirty, MC);

            if (fVal.abs().compareTo(priceScaleTolerance) <= 0) {
                return buildResult(settlementDate, guess, iter,
                        usedBisection ? "NEWTON_BISECTION_HYBRID" : "NEWTON_RAPHSON",
                        fVal.abs(), targetDirty, valuation.accruedInterest());
            }

            if (fVal.signum() > 0) {
                low = guess;
            } else {
                high = guess;
            }

            BigDecimal next;
            boolean newtonAcceptable = eval.derivative().abs().compareTo(DERIVATIVE_FLOOR) > 0;
            if (newtonAcceptable) {
                BigDecimal newtonCandidate = guess.subtract(fVal.divide(eval.derivative(), MC), MC);
                if (newtonCandidate.compareTo(low) > 0 && newtonCandidate.compareTo(high) < 0) {
                    next = newtonCandidate;
                } else {
                    next = low.add(high, MC).multiply(HALF, MC);
                    usedBisection = true;
                }
            } else {
                next = low.add(high, MC).multiply(HALF, MC);
                usedBisection = true;
            }

            if (next.subtract(guess, MC).abs().compareTo(tolerance) <= 0
                    && fVal.abs().compareTo(priceScaleTolerance.multiply(BigDecimal.TEN, MC)) <= 0) {
                return buildResult(settlementDate, next, iter,
                        usedBisection ? "NEWTON_BISECTION_HYBRID" : "NEWTON_RAPHSON",
                        fVal.abs(), targetDirty, valuation.accruedInterest());
            }

            guess = next;
        }

        throw new YieldConvergenceException(
                "YTM solver did not converge within " + maxIterations + " iterations (last residual="
                        + evaluateObjective(valuation, targetDirty, guess).abs() + ")");
    }

    private BigDecimal evaluateObjective(PreparedValuation valuation, BigDecimal targetDirty, BigDecimal yield) {
        return pricingEngine.computePresentValue(valuation, yield).subtract(targetDirty, MC);
    }

    private EvalResult evaluatePriceAndDerivative(PreparedValuation valuation, BigDecimal yield) {
        int m = valuation.compoundingPeriodsPerYear();
        BigDecimal mBd = BigDecimal.valueOf(m);
        BigDecimal base = BigDecimal.ONE.add(yield.divide(mBd, MC), MC);
        BigDecimal lnBase = BigDecimalMath.ln(base);
        BigDecimal baseInv = BigDecimal.ONE.divide(base, MC);
        BigDecimal mTimesBase = mBd.multiply(base, MC);

        BigDecimal price = BigDecimal.ZERO;
        BigDecimal derivative = BigDecimal.ZERO;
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
            BigDecimal pvTerm = point.cashFlowAmount().multiply(df, MC);
            price = price.add(pvTerm, MC);

            // d/dy [ CF * (1 + y/m)^(-t) ] = -(t / m) * CF * (1 + y/m)^(-t - 1)
            BigDecimal dTerm = pvTerm.multiply(t, MC)
                    .divide(mTimesBase, MC)
                    .negate();
            derivative = derivative.add(dTerm, MC);

            prevExp = t;
            prevDf = df;
        }
        return new EvalResult(price, derivative);
    }

    private YieldResult buildResult(
            LocalDate settlementDate,
            BigDecimal ytm,
            int iterations,
            String methodUsed,
            BigDecimal residualError,
            BigDecimal targetDirty,
            BigDecimal accrued
    ) {
        return new YieldResult(
                settlementDate,
                ytm.setScale(YIELD_OUTPUT_SCALE, RoundingMode.HALF_EVEN),
                iterations,
                methodUsed,
                residualError.setScale(10, RoundingMode.HALF_EVEN),
                targetDirty,
                accrued
        );
    }

    private record EvalResult(BigDecimal price, BigDecimal derivative) {
    }
}
