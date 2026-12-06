package com.bondx.service;

import com.bondx.domain.entity.MarketObservationEntity;
import com.bondx.domain.enums.QuoteType;
import com.bondx.elasticity.ElasticityEngine;
import com.bondx.elasticity.ElasticityModelType;
import com.bondx.engine.cashflow.BusinessDayAdjuster;
import com.bondx.engine.cashflow.CashFlowScheduleGenerator;
import com.bondx.engine.daycount.DayCountEngine;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.yield.YieldCalculationEngine;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.exception.MarketDataUnavailableException;
import com.bondx.marketdata.DatabaseMarketDataProvider;
import com.bondx.marketdata.MarketDataQuote;
import com.bondx.repository.MarketObservationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MarketDataAndElasticityTest {

    @Mock
    private MarketObservationRepository observationRepository;

    @Test
    void detectsStaleAndMissingMarketDataCorrectly() {
        DatabaseMarketDataProvider provider = new DatabaseMarketDataProvider(observationRepository, 60L);
        Instant now = Instant.parse("2026-06-01T12:00:00Z");

        MarketObservationEntity fresh = new MarketObservationEntity();
        fresh.setInstrumentCode("IN0020250011");
        fresh.setQuoteType(QuoteType.YIELD);
        fresh.setQuoteValue(new BigDecimal("0.0705"));
        fresh.setCurrency("INR");
        fresh.setObservedAt(now.minus(15, ChronoUnit.MINUTES));
        fresh.setSourceName("SIMULATED_SAMPLE");
        fresh.setSimulated(true);

        when(observationRepository.findFirstByInstrumentCodeAndQuoteTypeOrderByObservedAtDesc("IN0020250011", QuoteType.YIELD))
                .thenReturn(Optional.of(fresh));

        MarketDataQuote quote = provider.requireFreshQuote("IN0020250011", QuoteType.YIELD, now, false);
        assertFalse(quote.stale());
        assertEquals(15, quote.ageMinutes());

        MarketObservationEntity stale = new MarketObservationEntity();
        stale.setInstrumentCode("US912828ZT04");
        stale.setQuoteType(QuoteType.YIELD);
        stale.setQuoteValue(new BigDecimal("0.0435"));
        stale.setCurrency("USD");
        stale.setObservedAt(now.minus(180, ChronoUnit.MINUTES));
        stale.setSourceName("SIMULATED_SAMPLE");
        stale.setSimulated(true);

        when(observationRepository.findFirstByInstrumentCodeAndQuoteTypeOrderByObservedAtDesc("US912828ZT04", QuoteType.YIELD))
                .thenReturn(Optional.of(stale));

        assertThrows(MarketDataUnavailableException.class,
                () -> provider.requireFreshQuote("US912828ZT04", QuoteType.YIELD, now, false));

        MarketDataQuote allowed = provider.requireFreshQuote("US912828ZT04", QuoteType.YIELD, now, true);
        assertTrue(allowed.stale());

        when(observationRepository.findFirstByInstrumentCodeAndQuoteTypeOrderByObservedAtDesc("MISSING", QuoteType.YIELD))
                .thenReturn(Optional.empty());
        assertThrows(MarketDataUnavailableException.class,
                () -> provider.requireFreshQuote("MISSING", QuoteType.YIELD, now, true));
    }

    @Test
    void validatesMarketDataInputsBeforeSaving() {
        DatabaseMarketDataProvider provider = new DatabaseMarketDataProvider(observationRepository, 60L);
        assertThrows(InvalidFinancialInputException.class, () -> provider.recordObservation(
                "TEST", QuoteType.CLEAN_PRICE, new BigDecimal("-10"), "INR", Instant.now(), "TEST", true, null));
        assertThrows(InvalidFinancialInputException.class, () -> provider.recordObservation(
                "TEST", QuoteType.YIELD, new BigDecimal("0.05"), "INR", Instant.now().plus(2, ChronoUnit.HOURS), "TEST", true, null));
    }

    @Test
    void verifiesConstantElasticityUnitElasticRevenueInvarianceAndLinearFloor() {
        DayCountEngine dce = new DayCountEngine();
        BondPricingEngine pe = new BondPricingEngine(dce, new CashFlowScheduleGenerator(dce, new BusinessDayAdjuster()));
        ElasticityEngine elasticityEngine = new ElasticityEngine(new YieldCalculationEngine(pe));

        // For unit elasticity (epsilon = -1.0), Q(P) = Q0 * (P/P0)^(-1), so P * Q(P) == P0 * Q0 identically!
        var unitElastic = elasticityEngine.analyze(
                null, null,
                new BigDecimal("1000"), new BigDecimal("5000"), new BigDecimal("-1.0"),
                ElasticityModelType.CONSTANT_ELASTICITY,
                List.of(new BigDecimal("-5.0"), BigDecimal.ZERO, new BigDecimal("10.0")),
                true);

        assertEquals("UNIT_ELASTIC", unitElastic.elasticityRegime());
        assertTrue(unitElastic.simulatedBaseline());
        for (var pt : unitElastic.scenarios()) {
            assertEquals(0, BigDecimal.ZERO.compareTo(pt.revenueChangePct().stripTrailingZeros()),
                    "Revenue change must be 0% under constant unit elasticity");
        }

        // Linear model with elastic -25 and +5% price shock -> clamped at 0 demand
        var linearFloor = elasticityEngine.analyze(
                null, null,
                new BigDecimal("1000"), new BigDecimal("100"), new BigDecimal("-25"),
                ElasticityModelType.LINEAR,
                List.of(new BigDecimal("5.0")),
                true);
        assertEquals(0, BigDecimal.ZERO.compareTo(linearFloor.scenarios().get(0).estimatedDemandUnits()));
    }
}
