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
import com.bondx.engine.model.ScheduleCashFlow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CashFlowScheduleGeneratorTest {

    private final CashFlowScheduleGenerator generator =
            new CashFlowScheduleGenerator(new DayCountEngine(), new BusinessDayAdjuster());

    @Test
    void generatesOrderedUniqueCouponsAcrossAllFrequencies() {
        for (CouponFrequency freq : List.of(
                CouponFrequency.ANNUAL, CouponFrequency.SEMIANNUAL, CouponFrequency.QUARTERLY, CouponFrequency.MONTHLY)) {
            BondSpec spec = new BondSpec(
                    "TESTBOND001", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.06"),
                    freq, LocalDate.of(2024, 1, 15), null, null, LocalDate.of(2026, 1, 15),
                    DayCountConvention.THIRTY_360_US, BusinessDayConvention.MODIFIED_FOLLOWING,
                    YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

            List<ScheduleCashFlow> schedule = generator.generate(spec);
            assertEquals(2 * freq.periodsPerYear(), schedule.size());

            Set<LocalDate> seenEnds = new HashSet<>();
            for (int i = 0; i < schedule.size(); i++) {
                ScheduleCashFlow cf = schedule.get(i);
                assertEquals(i + 1, cf.sequenceNumber());
                assertTrue(seenEnds.add(cf.accrualEndDate()), "Duplicate accrual period end detected");
                assertTrue(cf.accrualEndDate().isAfter(cf.accrualStartDate()));
                assertFalse(cf.paymentDate().getDayOfWeek() == DayOfWeek.SATURDAY
                        || cf.paymentDate().getDayOfWeek() == DayOfWeek.SUNDAY);
                if (i == schedule.size() - 1) {
                    assertEquals(0, new BigDecimal("1000").compareTo(cf.principalAmount()));
                } else {
                    assertEquals(0, BigDecimal.ZERO.compareTo(cf.principalAmount()));
                }
            }
        }
    }

    @Test
    void handlesShortFirstStubAndModifiedFollowingAtMonthEnd() {
        // 2024-05-01 issue, first coupon 2024-08-15, maturity 2025-08-15 (semiannual) -> 3 periods, first is stub
        BondSpec spec = new BondSpec(
                "STUBTEST001", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.08"),
                CouponFrequency.SEMIANNUAL, LocalDate.of(2024, 5, 1), LocalDate.of(2024, 8, 15),
                null, LocalDate.of(2025, 8, 15),
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.MODIFIED_FOLLOWING,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.SHORT_FIRST);

        List<ScheduleCashFlow> schedule = generator.generate(spec);
        assertEquals(3, schedule.size());
        assertTrue(schedule.get(0).stub());
        assertFalse(schedule.get(1).stub());
        assertFalse(schedule.get(2).stub());

        // Modified following on Saturday 2026-01-31 should roll back to Friday 2026-01-30 (not Feb 2)
        LocalDate adjusted = new BusinessDayAdjuster()
                .adjust(LocalDate.of(2026, 1, 31), BusinessDayConvention.MODIFIED_FOLLOWING);
        assertEquals(LocalDate.of(2026, 1, 30), adjusted);
    }

    @Test
    void preservesEndOfMonthDatesAcrossLeapYears() {
        BondSpec spec = new BondSpec(
                "EOMLEAP001", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.05"),
                CouponFrequency.SEMIANNUAL, LocalDate.of(2024, 2, 29), null, null, LocalDate.of(2026, 2, 28),
                DayCountConvention.THIRTY_360_US, BusinessDayConvention.UNADJUSTED,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        List<ScheduleCashFlow> schedule = generator.generate(spec);
        assertEquals(4, schedule.size());
        assertEquals(LocalDate.of(2024, 8, 31), schedule.get(0).accrualEndDate());
        assertEquals(LocalDate.of(2025, 2, 28), schedule.get(1).accrualEndDate());
        assertEquals(LocalDate.of(2025, 8, 31), schedule.get(2).accrualEndDate());
        assertEquals(LocalDate.of(2026, 2, 28), schedule.get(3).accrualEndDate());
    }
}
