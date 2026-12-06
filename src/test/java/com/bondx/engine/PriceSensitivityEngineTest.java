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
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.SensitivityResult;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.sensitivity.PriceSensitivityEngine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceSensitivityEngineTest {

    private final DayCountEngine dayCountEngine = new DayCountEngine();
    private final CashFlowScheduleGenerator scheduleGenerator =
            new CashFlowScheduleGenerator(dayCountEngine, new BusinessDayAdjuster());
    private final BondPricingEngine pricingEngine = new BondPricingEngine(dayCountEngine, scheduleGenerator);
    private final PriceSensitivityEngine sensitivityEngine = new PriceSensitivityEngine(pricingEngine);

    @Test
    void verifiesZeroCouponDurationAndConvexityAgainstClosedForm() {
        // 5-year zero-coupon bond at 8% semiannual yield:
        // Macaulay Duration = exactly 5.0 years
        // Modified Duration = 5 / 1.04 = 4.807692...
        // Convexity = (10 * 11) / (4 * 1.04^2) = 110 / 4.3264 = 25.425296...
        BondSpec zcb = new BondSpec(
                "ZCB_SENS_1", BondType.ZERO_COUPON, new BigDecimal("1000"), BigDecimal.ZERO,
                CouponFrequency.ZERO_COUPON, LocalDate.of(2024, 1, 15), null, null, LocalDate.of(2029, 1, 15),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        SensitivityResult result = sensitivityEngine.analyze(zcb, LocalDate.of(2024, 1, 15), new BigDecimal("0.08"));

        assertEquals(0, new BigDecimal("5.000000").compareTo(result.macaulayDuration()));
        assertTrue(result.modifiedDuration().subtract(new BigDecimal("4.807692")).abs()
                .compareTo(new BigDecimal("0.000002")) < 0);
        assertTrue(result.convexity().subtract(new BigDecimal("25.425296")).abs()
                .compareTo(new BigDecimal("0.000002")) < 0);
        assertEquals(9, result.scenarios().size());

        // Convexity Taylor approximation must beat linear duration approximation at +200 bps
        var plus200 = result.scenarios().stream().filter(s -> s.shiftBps() == 200).findFirst().orElseThrow();
        BigDecimal linearErr = plus200.exactCleanPrice().subtract(plus200.durationApproxCleanPrice()).abs();
        BigDecimal convErr = plus200.exactCleanPrice().subtract(plus200.durationConvexityApproxCleanPrice()).abs();
        assertTrue(convErr.compareTo(linearErr) < 0);
    }
}
