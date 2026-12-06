package com.bondx.dto;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.CouponFrequency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateBondRequest(
        @NotBlank @Size(min = 6, max = 12) String isin,
        @NotBlank @Size(max = 120) String issuer,
        @NotBlank @Size(max = 150) String bondName,
        @NotNull BondType bondType,
        @NotNull @DecimalMin(value = "0.01") BigDecimal faceValue,
        @NotNull @DecimalMin(value = "0.0") BigDecimal couponRate,
        @NotNull CouponFrequency couponFrequency,
        @NotNull LocalDate issueDate,
        LocalDate firstCouponDate,
        LocalDate penultimateCouponDate,
        @NotNull LocalDate maturityDate,
        @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code") String currency,
        @Valid BondConventionDto conventions
) {
}
