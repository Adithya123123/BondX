package com.bondx.dto;

import com.bondx.domain.enums.QuoteType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record MarketObservationRequest(
        @NotBlank @Size(max = 32) String instrumentCode,
        @NotNull QuoteType quoteType,
        @NotNull BigDecimal quoteValue,
        @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code") String currency,
        Instant observedAt,
        @Size(max = 64) String sourceName,
        Boolean simulated,
        @Size(max = 255) String notes
) {
}
