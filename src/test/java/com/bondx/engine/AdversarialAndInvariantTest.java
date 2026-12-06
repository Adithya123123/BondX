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
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.engine.model.YieldResult;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.yield.YieldCalculationEngine;
import com.bondx.exception.InvalidFinancialInputException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdversarialAndInvariantTest {

    private final DayCountEngine dayCountEngine = new DayCountEngine();
    private final CashFlowScheduleGenerator scheduleGenerator =
            new CashFlowScheduleGenerator(dayCountEngine, new BusinessDayAdjuster());
    private final BondPricingEngine pricingEngine = new BondPricingEngine(dayCountEngine, scheduleGenerator);
    private final YieldCalculationEngine yieldEngine = new YieldCalculationEngine(pricingEngine);

    @Test
    void holdsCleanDirtyScheduleAndYtmRoundTripInvariantsAcrossAllConventions() {
        List<CouponFrequency> freqs = List.of(
                CouponFrequency.ANNUAL, CouponFrequency.SEMIANNUAL, CouponFrequency.QUARTERLY, CouponFrequency.MONTHLY);
        List<DayCountConvention> conventions = List.of(
                DayCountConvention.ACT_ACT_ICMA, DayCountConvention.ACT_ACT_ISDA,
                DayCountConvention.ACT_360, DayCountConvention.ACT_365F,
                DayCountConvention.THIRTY_360_US, DayCountConvention.THIRTY_E_360);

        LocalDate issue = LocalDate.of(2024, 2, 29);
        LocalDate settle = LocalDate.of(2025, 4, 17);
        LocalDate maturity = LocalDate.of(2030, 2, 28);
        BigDecimal testYield = new BigDecimal("0.0735");

        for (CouponFrequency freq : freqs) {
            for (DayCountConvention dcc : conventions) {
                BondSpec spec = new BondSpec(
                        "INV_" + freq + "_" + dcc, BondType.FIXED_RATE,
                        new BigDecimal("1000"), new BigDecimal("0.0685"),
                        freq, issue, null, null, maturity,
                        dcc, BusinessDayConvention.MODIFIED_FOLLOWING,
                        YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

                List<ScheduleCashFlow> schedule = scheduleGenerator.generate(spec);
                Set<LocalDate> endDates = new HashSet<>();
                LocalDate prevEnd = issue;
                for (ScheduleCashFlow cf : schedule) {
                    assertTrue(cf.accrualEndDate().isAfter(prevEnd), "Schedule must be strictly ascending");
                    assertTrue(endDates.add(cf.accrualEndDate()), "Duplicate accrual end date");
                    prevEnd = cf.accrualEndDate();
                }

                BondPriceResult p1 = pricingEngine.price(spec, settle, testYield);
                BondPriceResult p2 = pricingEngine.price(spec, settle, testYield);
                assertEquals(p1, p2, "Pricing must be deterministic");
                assertEquals(0, p1.cleanPrice().add(p1.accruedInterest()).compareTo(p1.dirtyPrice()),
                        "clean + accrued must equal dirty exactly");

                YieldResult ytm = yieldEngine.solveYtmFromCleanPrice(spec, settle, p1.cleanPrice());
                assertTrue(ytm.ytm().subtract(testYield).abs().compareTo(new BigDecimal("0.000002")) < 0,
                        "YTM round-trip drift for " + freq + " / " + dcc + ": " + ytm.ytm());
            }
        }
    }

    @Test
    void handlesExtremeFaceValuesLongThirtyYearScheduleAndStubs() {
        // 30-year monthly bond with 100-crore (1,000,000,000) notional and long front stub
        BondSpec megaBond = new BondSpec(
                "MEGA30Y", BondType.FIXED_RATE,
                new BigDecimal("1000000000.00"), new BigDecimal("0.075"),
                CouponFrequency.MONTHLY, LocalDate.of(2024, 1, 10),
                LocalDate.of(2024, 3, 15), LocalDate.of(2053, 12, 15), LocalDate.of(2054, 1, 10),
                DayCountConvention.ACT_365F, BusinessDayConvention.FOLLOWING,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 4, StubType.LONG_FIRST);

        List<ScheduleCashFlow> schedule = scheduleGenerator.generate(megaBond);
        assertTrue(schedule.size() >= 358);
        assertTrue(schedule.get(0).stub());
        assertTrue(schedule.get(schedule.size() - 1).stub());

        BondPriceResult priced = pricingEngine.price(megaBond, LocalDate.of(2024, 5, 20), new BigDecimal("0.082"));
        assertTrue(priced.dirtyPrice().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(0, priced.cleanPrice().add(priced.accruedInterest()).compareTo(priced.dirtyPrice()));

        // Small monetary value (0.50 face value)
        BondSpec microBond = new BondSpec(
                "MICRO01", BondType.FIXED_RATE,
                new BigDecimal("0.50"), new BigDecimal("0.05"),
                CouponFrequency.ANNUAL, LocalDate.of(2024, 1, 1), null, null, LocalDate.of(2026, 1, 1),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);
        BondPriceResult microPrice = pricingEngine.price(microBond, LocalDate.of(2024, 7, 1), new BigDecimal("0.05"));
        assertEquals(0, microPrice.cleanPrice().add(microPrice.accruedInterest()).compareTo(microPrice.dirtyPrice()));
    }

    @Test
    void rejectsBoundaryViolationsAndInvalidTermSheets() {
        assertThrows(InvalidFinancialInputException.class, () -> new BondSpec(
                "BAD01", BondType.FIXED_RATE, BigDecimal.ZERO, new BigDecimal("0.05"),
                CouponFrequency.ANNUAL, LocalDate.of(2024, 1, 1), null, null, LocalDate.of(2026, 1, 1),
                DayCountConvention.ACT_365F, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE));

        BondSpec valid = new BondSpec(
                "VALID01", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.05"),
                CouponFrequency.ANNUAL, LocalDate.of(2024, 1, 1), null, null, LocalDate.of(2026, 1, 1),
                DayCountConvention.ACT_365F, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        assertThrows(InvalidFinancialInputException.class,
                () -> pricingEngine.price(valid, LocalDate.of(2023, 12, 31), new BigDecimal("0.05")));
        assertThrows(InvalidFinancialInputException.class,
                () -> pricingEngine.price(valid, LocalDate.of(2026, 1, 1), new BigDecimal("0.05")));
        assertThrows(InvalidFinancialInputException.class,
                () -> pricingEngine.price(valid, LocalDate.of(2024, 6, 1), new BigDecimal("-1.05")));
    }
}
