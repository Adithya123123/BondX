package com.bondx.marketdata;

import com.bondx.domain.enums.QuoteType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Provider abstraction decoupling market-data sourcing (database sample feeds,
 * simulated curves, or future external vendor adapters) from pricing consumers.
 */
public interface MarketDataProvider {

    Optional<MarketDataQuote> findLatestQuote(String instrumentCode, QuoteType quoteType, Instant asOf);

    MarketDataQuote requireFreshQuote(String instrumentCode, QuoteType quoteType, Instant asOf, boolean allowStale);

    List<MarketDataQuote> findQuotesForInstrument(String instrumentCode, Instant asOf);

    List<MarketDataQuote> findAllLatestQuotes(Instant asOf);

    MarketDataQuote recordObservation(
            String instrumentCode,
            QuoteType quoteType,
            BigDecimal quoteValue,
            String currency,
            Instant observedAt,
            String sourceName,
            boolean simulated,
            String notes
    );
}
