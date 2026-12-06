package com.bondx.controller;

import com.bondx.dto.ElasticityRequest;
import com.bondx.elasticity.ElasticityEngine.ElasticityAnalysisResult;
import com.bondx.service.PricingOrchestrationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/elasticity")
public class ElasticityController {

    private final PricingOrchestrationService pricingService;

    public ElasticityController(PricingOrchestrationService pricingService) {
        this.pricingService = pricingService;
    }

    @PostMapping("/analyze")
    public ElasticityAnalysisResult analyzeElasticity(@Valid @RequestBody ElasticityRequest request) {
        return pricingService.analyzeElasticity(request);
    }
}
