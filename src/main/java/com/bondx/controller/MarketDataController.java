package com.bondx.controller;

import com.bondx.domain.enums.QuoteType;
import com.bondx.dto.MarketObservationRequest;
import com.bondx.marketdata.MarketDataProvider;
import com.bondx.marketdata.MarketDataQuote;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/market-data")
public class MarketDataController {

    private final MarketDataProvider marketDataProvider;

    public MarketDataController(MarketDataProvider marketDataProvider) {
        this.marketDataProvider = marketDataProvider;
    }

    @GetMapping
    public List<MarketDataQuote> getLatestMarketData() {
        return marketDataProvider.findAllLatestQuotes(Instant.now());
    }

    @GetMapping("/{instrumentCode}")
    public List<MarketDataQuote> getInstrumentQuotes(@PathVariable String instrumentCode) {
        return marketDataProvider.findQuotesForInstrument(instrumentCode.trim().toUpperCase(), Instant.now());
    }

    @GetMapping("/{instrumentCode}/latest")
    public MarketDataQuote getRequiredFreshQuote(
            @PathVariable String instrumentCode,
            @RequestParam(defaultValue = "YIELD") QuoteType quoteType,
            @RequestParam(defaultValue = "false") boolean allowStale) {
        return marketDataProvider.requireFreshQuote(
                instrumentCode.trim().toUpperCase(), quoteType, Instant.now(), allowStale);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MarketDataQuote recordObservation(@Valid @RequestBody MarketObservationRequest request) {
        boolean simulated = request.simulated() == null || request.simulated();
        return marketDataProvider.recordObservation(
                request.instrumentCode(),
                request.quoteType(),
                request.quoteValue(),
                request.currency(),
                request.observedAt(),
                request.sourceName(),
                simulated,
                request.notes()
        );
    }
}
