package com.bondx.dto;

import com.bondx.elasticity.ElasticityModelType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ElasticityRequest(
        Long bondId,
        @Valid CreateBondRequest inlineBond,
        LocalDate settlementDate,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal basePrice,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal baseDemandUnits,
        @NotNull BigDecimal elasticityCoefficient,
        @NotNull ElasticityModelType modelType,
        List<BigDecimal> priceShocksPct,
        Boolean simulatedAssumption
) {
}
