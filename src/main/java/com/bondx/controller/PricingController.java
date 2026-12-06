package com.bondx.controller;

import com.bondx.dto.AccruedInterestRequest;
import com.bondx.dto.AccruedInterestResponse;
import com.bondx.dto.CreateBondRequest;
import com.bondx.dto.PricingHistoryResponse;
import com.bondx.dto.PricingRequest;
import com.bondx.dto.PricingResponse;
import com.bondx.dto.SensitivityRequest;
import com.bondx.dto.YieldRequest;
import com.bondx.dto.YieldResponse;
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.engine.model.SensitivityResult;
import com.bondx.service.PricingOrchestrationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/pricing")
public class PricingController {

    private final PricingOrchestrationService pricingService;

    public PricingController(PricingOrchestrationService pricingService) {
        this.pricingService = pricingService;
    }

    @PostMapping("/calculate")
    public PricingResponse calculatePrice(@Valid @RequestBody PricingRequest request) {
        return pricingService.calculatePrice(request);
    }

    @PostMapping("/accrued-interest")
    public AccruedInterestResponse calculateAccruedInterest(
            @Valid @RequestBody AccruedInterestRequest request) {
        return pricingService.calculateAccruedInterest(request);
    }

    @PostMapping("/cash-flows")
    public List<ScheduleCashFlow> generateAdHocCashFlows(
            @Valid @RequestBody CreateBondRequest request,
            @RequestParam(required = false) List<LocalDate> holidays) {
        return pricingService.generateAdHocSchedule(request, holidays);
    }

    @PostMapping("/yield")
    public YieldResponse calculateYield(@Valid @RequestBody YieldRequest request) {
        return pricingService.calculateYield(request);
    }

    @PostMapping("/sensitivity")
    public SensitivityResult calculateSensitivity(@Valid @RequestBody SensitivityRequest request) {
        return pricingService.calculateSensitivity(request);
    }

    @GetMapping("/history")
    public List<PricingHistoryResponse> getPricingHistory(
            @RequestParam(required = false) Long bondId,
            @RequestParam(defaultValue = "20") int limit) {
        return pricingService.getPricingHistory(bondId, limit);
    }
}
