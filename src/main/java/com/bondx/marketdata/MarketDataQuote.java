package com.bondx.marketdata;

import com.bondx.domain.enums.QuoteType;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Immutable market data observation enriched with freshness metadata.
 */
public record MarketDataQuote(
        Long id,
        String instrumentCode,
        QuoteType quoteType,
        BigDecimal quoteValue,
        String currency,
        Instant observedAt,
        String sourceName,
        boolean simulated,
        boolean stale,
        long ageMinutes,
        String notes
) {
}
