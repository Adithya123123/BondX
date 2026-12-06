package com.bondx.marketdata;

import com.bondx.domain.entity.MarketObservationEntity;
import com.bondx.domain.enums.QuoteType;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.exception.MarketDataUnavailableException;
import com.bondx.repository.MarketObservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * MySQL-backed MarketDataProvider with validation and configurable staleness detection.
 */
@Service
public class DatabaseMarketDataProvider implements MarketDataProvider {

    private static final Logger log = LoggerFactory.getLogger(DatabaseMarketDataProvider.class);
    private static final BigDecimal MIN_VALID_YIELD = new BigDecimal("-0.50");

    private final MarketObservationRepository repository;
    private final long staleThresholdMinutes;

    public DatabaseMarketDataProvider(
            MarketObservationRepository repository,
            @Value("${bondx.market-data.stale-threshold-minutes:60}") long staleThresholdMinutes
    ) {
        this.repository = repository;
        this.staleThresholdMinutes = staleThresholdMinutes;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MarketDataQuote> findLatestQuote(String instrumentCode, QuoteType quoteType, Instant asOf) {
        Instant refTime = asOf == null ? Instant.now() : asOf;
        return repository.findFirstByInstrumentCodeAndQuoteTypeOrderByObservedAtDesc(instrumentCode, quoteType)
                .map(entity -> toQuote(entity, refTime));
    }

    @Override
    @Transactional(readOnly = true)
    public MarketDataQuote requireFreshQuote(String instrumentCode, QuoteType quoteType, Instant asOf, boolean allowStale) {
        Instant refTime = asOf == null ? Instant.now() : asOf;
        MarketDataQuote quote = findLatestQuote(instrumentCode, quoteType, refTime)
                .orElseThrow(() -> new MarketDataUnavailableException(
                        "No market observation found for instrument " + instrumentCode + " and quoteType " + quoteType));

        if (quote.stale() && !allowStale) {
            throw new MarketDataUnavailableException(
                    "Market observation for " + instrumentCode + " (" + quoteType + ") is stale: observed "
                            + quote.ageMinutes() + " minutes ago (threshold=" + staleThresholdMinutes + "m)");
        }
        return quote;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarketDataQuote> findQuotesForInstrument(String instrumentCode, Instant asOf) {
        Instant refTime = asOf == null ? Instant.now() : asOf;
        return repository.findByInstrumentCodeOrderByObservedAtDesc(instrumentCode)
                .stream()
                .map(entity -> toQuote(entity, refTime))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarketDataQuote> findAllLatestQuotes(Instant asOf) {
        Instant refTime = asOf == null ? Instant.now() : asOf;
        return repository.findLatestPerInstrumentAndQuoteType()
                .stream()
                .map(entity -> toQuote(entity, refTime))
                .toList();
    }

    @Override
    @Transactional
    public MarketDataQuote recordObservation(
            String instrumentCode,
            QuoteType quoteType,
            BigDecimal quoteValue,
            String currency,
            Instant observedAt,
            String sourceName,
            boolean simulated,
            String notes
    ) {
        Objects.requireNonNull(instrumentCode, "instrumentCode is required");
        Objects.requireNonNull(quoteType, "quoteType is required");
        Objects.requireNonNull(quoteValue, "quoteValue is required");

        if ((quoteType == QuoteType.CLEAN_PRICE || quoteType == QuoteType.DIRTY_PRICE) && quoteValue.signum() <= 0) {
            throw new InvalidFinancialInputException("Price market quotes must be strictly positive");
        }
        if (quoteType == QuoteType.YIELD && quoteValue.compareTo(MIN_VALID_YIELD) <= 0) {
            throw new InvalidFinancialInputException("Yield quote below -50% is rejected as implausible");
        }

        Instant timestamp = observedAt == null ? Instant.now() : observedAt;
        if (timestamp.isAfter(Instant.now().plus(Duration.ofMinutes(5)))) {
            throw new InvalidFinancialInputException("Market observation timestamp cannot be in the future");
        }

        MarketObservationEntity entity = new MarketObservationEntity();
        entity.setInstrumentCode(instrumentCode.trim().toUpperCase());
        entity.setQuoteType(quoteType);
        entity.setQuoteValue(quoteValue);
        entity.setCurrency(currency == null || currency.isBlank() ? "INR" : currency.trim().toUpperCase());
        entity.setObservedAt(timestamp);
        entity.setSourceName(sourceName == null || sourceName.isBlank() ? "MANUAL_INPUT" : sourceName.trim());
        entity.setSimulated(simulated);
        entity.setNotes(notes);

        MarketObservationEntity saved = repository.save(entity);
        log.info("Recorded market observation id={} instrument={} type={} value={} simulated={}",
                saved.getId(), saved.getInstrumentCode(), saved.getQuoteType(), saved.getQuoteValue(), saved.isSimulated());
        return toQuote(saved, Instant.now());
    }

    private MarketDataQuote toQuote(MarketObservationEntity entity, Instant asOf) {
        long ageMinutes = Math.max(0L, Duration.between(entity.getObservedAt(), asOf).toMinutes());
        boolean stale = ageMinutes > staleThresholdMinutes;
        return new MarketDataQuote(
                entity.getId(),
                entity.getInstrumentCode(),
                entity.getQuoteType(),
                entity.getQuoteValue(),
                entity.getCurrency(),
                entity.getObservedAt(),
                entity.getSourceName(),
                entity.isSimulated(),
                stale,
                ageMinutes,
                entity.getNotes()
        );
    }
}
