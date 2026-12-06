package com.bondx.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateBondRequest(
        @NotBlank @Size(max = 120) String issuer,
        @NotBlank @Size(max = 150) String bondName,
        @NotBlank @Size(max = 24) String status,
        @Valid BondConventionDto conventions
) {
}
