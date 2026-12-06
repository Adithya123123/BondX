package com.bondx.dto;

import com.bondx.domain.enums.BusinessDayConvention;
import com.bondx.domain.enums.DayCountConvention;
import com.bondx.domain.enums.StubType;
import com.bondx.domain.enums.YieldCompounding;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.RoundingMode;

public record BondConventionDto(
        @NotNull DayCountConvention dayCountConvention,
        @NotNull BusinessDayConvention businessDayConvention,
        @NotNull YieldCompounding yieldCompounding,
        @NotNull RoundingMode roundingMode,
        @Min(2) @Max(10) Integer priceScale,
        StubType stubType
) {
    public static BondConventionDto defaults() {
        return new BondConventionDto(
                DayCountConvention.THIRTY_360_US,
                BusinessDayConvention.MODIFIED_FOLLOWING,
                YieldCompounding.PERIODIC,
                RoundingMode.HALF_EVEN,
                6,
                StubType.NONE
        );
    }
}
