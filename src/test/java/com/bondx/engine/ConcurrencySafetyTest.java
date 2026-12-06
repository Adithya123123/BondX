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
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.sensitivity.PriceSensitivityEngine;
import com.bondx.engine.yield.YieldCalculationEngine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrencySafetyTest {

    @Test
    void concurrentPricingYieldAndSensitivityPreserveExactDeterminism() throws Exception {
        DayCountEngine dayCountEngine = new DayCountEngine();
        CashFlowScheduleGenerator scheduleGenerator = new CashFlowScheduleGenerator(dayCountEngine, new BusinessDayAdjuster());
        BondPricingEngine pricingEngine = new BondPricingEngine(dayCountEngine, scheduleGenerator);
        YieldCalculationEngine yieldEngine = new YieldCalculationEngine(pricingEngine);
        PriceSensitivityEngine sensitivityEngine = new PriceSensitivityEngine(pricingEngine);

        BondSpec specA = new BondSpec(
                "CONC_A", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.0718"),
                CouponFrequency.SEMIANNUAL, LocalDate.of(2023, 8, 14), null, null, LocalDate.of(2033, 8, 14),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.MODIFIED_FOLLOWING,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);
        BondSpec specB = new BondSpec(
                "CONC_B", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.0845"),
                CouponFrequency.QUARTERLY, LocalDate.of(2024, 3, 15), null, null, LocalDate.of(2029, 3, 15),
                DayCountConvention.ACT_365F, BusinessDayConvention.FOLLOWING,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        LocalDate settle = LocalDate.of(2025, 6, 10);
        BondPriceResult expectedA = pricingEngine.price(specA, settle, new BigDecimal("0.0705"));
        BondPriceResult expectedB = pricingEngine.price(specB, settle, new BigDecimal("0.0860"));
        BigDecimal expectedYtmA = yieldEngine.solveYtmFromCleanPrice(specA, settle, expectedA.cleanPrice()).ytm();
        BigDecimal expectedDurB = sensitivityEngine.analyze(specB, settle, new BigDecimal("0.0860")).modifiedDuration();

        int tasks = 1000;
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            List<Callable<Void>> callables = new ArrayList<>(tasks);
            for (int i = 0; i < tasks; i++) {
                final int idx = i;
                callables.add(() -> {
                    if (idx % 2 == 0) {
                        BondPriceResult actual = pricingEngine.price(specA, settle, new BigDecimal("0.0705"));
                        assertEquals(expectedA, actual);
                        BigDecimal solved = yieldEngine.solveYtmFromCleanPrice(specA, settle, actual.cleanPrice()).ytm();
                        assertEquals(0, expectedYtmA.compareTo(solved));
                    } else {
                        BondPriceResult actual = pricingEngine.price(specB, settle, new BigDecimal("0.0860"));
                        assertEquals(expectedB, actual);
                        BigDecimal dur = sensitivityEngine.analyze(specB, settle, new BigDecimal("0.0860")).modifiedDuration();
                        assertEquals(0, expectedDurB.compareTo(dur));
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(callables);
            for (Future<Void> f : futures) {
                f.get();
            }
        }
    }
}
