package com.bondx.engine;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.BusinessDayConvention;
import com.bondx.domain.enums.CouponFrequency;
import com.bondx.domain.enums.DayCountConvention;
import com.bondx.domain.enums.StubType;
import com.bondx.domain.enums.YieldCompounding;
import com.bondx.engine.cashflow.BusinessDayAdjuster;
import com.bondx.engine.cashflow.CashFlowScheduleGenerator;
import com.bondx.engine.daycount.DayCountEngine;
import com.bondx.engine.model.BondPriceResult;
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.YieldResult;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.yield.YieldCalculationEngine;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.exception.YieldConvergenceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BondPricingAndYieldEngineTest {

    private final DayCountEngine dayCountEngine = new DayCountEngine();
    private final CashFlowScheduleGenerator scheduleGenerator =
            new CashFlowScheduleGenerator(dayCountEngine, new BusinessDayAdjuster());
    private final BondPricingEngine pricingEngine = new BondPricingEngine(dayCountEngine, scheduleGenerator);
    private final YieldCalculationEngine yieldEngine = new YieldCalculationEngine(pricingEngine);

    private BondSpec semiannualParBond() {
        return new BondSpec(
                "IN0000000001", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.08"),
                CouponFrequency.SEMIANNUAL, LocalDate.of(2024, 1, 15), null, null, LocalDate.of(2029, 1, 15),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);
    }

    @Test
    void pricesAtExactParWhenYieldEqualsCouponOnCouponDate() {
        BondSpec spec = semiannualParBond();
        BondPriceResult result = pricingEngine.price(spec, LocalDate.of(2024, 1, 15), new BigDecimal("0.08"));

        assertEquals(0, new BigDecimal("1000.000000").compareTo(result.cleanPrice()));
        assertEquals(0, new BigDecimal("1000.000000").compareTo(result.dirtyPrice()));
        assertEquals(0, new BigDecimal("0.000000").compareTo(result.accruedInterest()));
    }

    @Test
    void pricesAgainstIndependentClosedFormAnnuityFormulaAndPreservesCleanDirtyInvariant() {
        // 5-year 6% semiannual bond, par 1000, y = 8% (r = 4% per period, n = 10 periods)
        // Closed form: PV = 30 * (1 - 1.04^-10)/0.04 + 1000 * 1.04^-10 = 918.891042...
        BondSpec spec = new BondSpec(
                "IN0000000002", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.06"),
                CouponFrequency.SEMIANNUAL, LocalDate.of(2024, 1, 15), null, null, LocalDate.of(2029, 1, 15),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        BondPriceResult onCoupon = pricingEngine.price(spec, LocalDate.of(2024, 1, 15), new BigDecimal("0.08"));
        assertTrue(onCoupon.cleanPrice().subtract(new BigDecimal("918.891042")).abs()
                .compareTo(new BigDecimal("0.000002")) < 0);

        // Mid-period settlement: 2024-04-15 (90/360 = 0.25 yrs = half of semiannual period)
        BondPriceResult midPeriod = pricingEngine.price(spec, LocalDate.of(2024, 4, 15), new BigDecimal("0.08"));
        assertEquals(0, new BigDecimal("15.000000").compareTo(midPeriod.accruedInterest()));
        assertEquals(0, midPeriod.cleanPrice().add(midPeriod.accruedInterest()).compareTo(midPeriod.dirtyPrice()));

        // Determinism check
        BondPriceResult repeated = pricingEngine.price(spec, LocalDate.of(2024, 4, 15), new BigDecimal("0.08"));
        assertEquals(midPeriod, repeated);
    }

    @Test
    void pricesZeroCouponBondAgainstClosedForm() {
        // 4-year zero-coupon, par 1000, y = 10% semiannual => 1000 / (1.05^8) = 676.839362...
        BondSpec zcb = new BondSpec(
                "ZCB00000001", BondType.ZERO_COUPON, new BigDecimal("1000"), BigDecimal.ZERO,
                CouponFrequency.ZERO_COUPON, LocalDate.of(2024, 1, 15), null, null, LocalDate.of(2028, 1, 15),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        BondPriceResult result = pricingEngine.price(zcb, LocalDate.of(2024, 1, 15), new BigDecimal("0.10"));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.accruedInterest()));
        assertEquals(0, result.cleanPrice().compareTo(result.dirtyPrice()));
        assertTrue(result.cleanPrice().subtract(new BigDecimal("676.839362")).abs()
                .compareTo(new BigDecimal("0.000002")) < 0);
    }

    @Test
    void solvesYieldToMaturityAcrossPremiumDiscountAndNegativeYields() {
        BondSpec spec = semiannualParBond();
        LocalDate settle = LocalDate.of(2024, 4, 15);

        for (String targetYieldStr : new String[]{"0.0250", "0.0800", "0.1450", "-0.0150"}) {
            BigDecimal expectedYtm = new BigDecimal(targetYieldStr);
            BondPriceResult priced = pricingEngine.price(spec, settle, expectedYtm);
            YieldResult solved = yieldEngine.solveYtmFromCleanPrice(spec, settle, priced.cleanPrice());
            assertTrue(solved.ytm().subtract(expectedYtm).abs().compareTo(new BigDecimal("0.000001")) < 0,
                    "Mismatch for yield " + expectedYtm + ": solved=" + solved.ytm());
        }
    }

    @Test
    void rejectsInvalidYieldInputsAndReportsConvergenceFailureWhenIterationsExhausted() {
        BondSpec spec = semiannualParBond();
        assertThrows(InvalidFinancialInputException.class,
                () -> yieldEngine.solveYtmFromCleanPrice(spec, LocalDate.of(2024, 1, 15), new BigDecimal("-10")));

        // Force failure with 1 iteration and ultra-tight tolerance on a non-coupon guess
        assertThrows(YieldConvergenceException.class,
                () -> yieldEngine.solveYtmFromCleanPrice(
                        spec, LocalDate.of(2024, 1, 15), new BigDecimal("720"),
                        Collections.emptySet(), 1, new BigDecimal("1E-12")));
    }
}
