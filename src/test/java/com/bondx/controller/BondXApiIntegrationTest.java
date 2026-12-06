package com.bondx.controller;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.BusinessDayConvention;
import com.bondx.domain.enums.CouponFrequency;
import com.bondx.domain.enums.DayCountConvention;
import com.bondx.domain.enums.QuoteType;
import com.bondx.domain.enums.StubType;
import com.bondx.domain.enums.YieldCompounding;
import com.bondx.dto.BondConventionDto;
import com.bondx.dto.CreateBondRequest;
import com.bondx.dto.MarketObservationRequest;
import com.bondx.dto.UpdateBondRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BondXApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void exercisesFullBondLifecyclePricingMarketDataAndElasticityApis() throws Exception {
        CreateBondRequest createReq = new CreateBondRequest(
                "IN0099990001",
                "Test Sovereign",
                "7.00% Test Bond 2029",
                BondType.FIXED_RATE,
                new BigDecimal("1000.00"),
                new BigDecimal("0.0700"),
                CouponFrequency.SEMIANNUAL,
                LocalDate.of(2024, 1, 15),
                null,
                null,
                LocalDate.of(2029, 1, 15),
                "INR",
                new BondConventionDto(
                        DayCountConvention.THIRTY_360_US,
                        BusinessDayConvention.MODIFIED_FOLLOWING,
                        YieldCompounding.PERIODIC,
                        RoundingMode.HALF_EVEN,
                        6,
                        StubType.NONE
                )
        );

        MvcResult created = mockMvc.perform(post("/api/v1/bonds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isin", is("IN0099990001")))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(created.getResponse().getContentAsString());
        long bondId = createdJson.get("id").asLong();

        // Duplicate ISIN returns 409 Conflict
        mockMvc.perform(post("/api/v1/bonds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode", is("DUPLICATE_RESOURCE")));

        // Get & update bond
        mockMvc.perform(get("/api/v1/bonds/{id}", bondId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bondName", is("7.00% Test Bond 2029")));

        UpdateBondRequest updateReq = new UpdateBondRequest(
                "Test Sovereign Updated", "7.00% Test Bond 2029", "ACTIVE", null);
        mockMvc.perform(put("/api/v1/bonds/{id}", bondId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer", is("Test Sovereign Updated")));

        // Cash-flow schedule (10 semiannual coupons)
        mockMvc.perform(get("/api/v1/bonds/{id}/cash-flows", bondId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)));

        // Calculate & persist pricing
        String pricingJson = """
                {
                  "bondId": %d,
                  "settlementDate": "2025-04-15",
                  "annualYield": 0.0700,
                  "useMarketData": false,
                  "persistResult": true
                }
                """.formatted(bondId);
        mockMvc.perform(post("/api/v1/pricing/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pricingJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calculationId").isNumber())
                .andExpect(jsonPath("$.accruedInterest", is(17.500000)))
                .andExpect(jsonPath("$.riskMetrics.modifiedDuration", greaterThan(3.0)));

        // History returns persisted row
        mockMvc.perform(get("/api/v1/pricing/history").param("bondId", String.valueOf(bondId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Accrued interest endpoint
        mockMvc.perform(post("/api/v1/pricing/accrued-interest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bondId\":" + bondId + ",\"settlementDate\":\"2025-04-15\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accruedInterest", is(17.500000)));

        // YTM solver endpoint (coupon=7% at par clean=1000 on coupon date => ytm=0.07)
        mockMvc.perform(post("/api/v1/pricing/yield")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bondId\":" + bondId + ",\"settlementDate\":\"2025-01-15\",\"cleanPrice\":1000.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ytm", is(0.07000000)));

        // Sensitivity endpoint
        mockMvc.perform(post("/api/v1/pricing/sensitivity")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bondId\":" + bondId + ",\"settlementDate\":\"2025-01-15\",\"baseYield\":0.07}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenarios", hasSize(9)));

        // Record stale observation -> rejected unless allowStale=true
        MarketObservationRequest staleObs = new MarketObservationRequest(
                "IN0099990001", QuoteType.YIELD, new BigDecimal("0.0715"),
                "INR", Instant.now().minus(180, ChronoUnit.MINUTES),
                "SIMULATED_SAMPLE", true, "Stale test quote");
        mockMvc.perform(post("/api/v1/market-data")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staleObs)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/market-data/IN0099990001/latest").param("quoteType", "YIELD"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode", is("MARKET_DATA_UNAVAILABLE")));

        // Record fresh observation -> pricing via market data succeeds
        MarketObservationRequest freshObs = new MarketObservationRequest(
                "IN0099990001", QuoteType.YIELD, new BigDecimal("0.0715"),
                "INR", Instant.now(), "SIMULATED_SAMPLE", true, "Fresh test quote");
        mockMvc.perform(post("/api/v1/market-data")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(freshObs)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/pricing/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bondId\":" + bondId + ",\"settlementDate\":\"2025-04-15\",\"useMarketData\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marketDataUsed.simulated", is(true)));

        // Elasticity analysis endpoint
        String elasticityJson = """
                {
                  "bondId": %d,
                  "settlementDate": "2025-04-15",
                  "basePrice": 1000.00,
                  "baseDemandUnits": 5000.00,
                  "elasticityCoefficient": -1.45,
                  "modelType": "CONSTANT_ELASTICITY",
                  "simulatedAssumption": true
                }
                """.formatted(bondId);
        mockMvc.perform(post("/api/v1/elasticity/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(elasticityJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elasticityRegime", is("ELASTIC")))
                .andExpect(jsonPath("$.simulatedBaseline", is(true)))
                .andExpect(jsonPath("$.scenarios", hasSize(7)));
    }

    @Test
    void returnsStructuredErrorForInvalidValidationAndMissingBond() throws Exception {
        mockMvc.perform(get("/api/v1/bonds/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode", is("RESOURCE_NOT_FOUND")));

        mockMvc.perform(post("/api/v1/bonds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isin\":\"BAD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode", is("VALIDATION_FAILED")));
    }
}
