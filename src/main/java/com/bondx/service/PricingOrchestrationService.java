package com.bondx.service;

import com.bondx.domain.entity.BondEntity;
import com.bondx.domain.entity.MarketObservationEntity;
import com.bondx.domain.entity.PricingCalculationEntity;
import com.bondx.domain.enums.QuoteType;
import com.bondx.dto.AccruedInterestRequest;
import com.bondx.dto.AccruedInterestResponse;
import com.bondx.dto.CreateBondRequest;
import com.bondx.dto.ElasticityRequest;
import com.bondx.dto.PricingHistoryResponse;
import com.bondx.dto.PricingRequest;
import com.bondx.dto.PricingResponse;
import com.bondx.dto.SensitivityRequest;
import com.bondx.dto.YieldRequest;
import com.bondx.dto.YieldResponse;
import com.bondx.elasticity.ElasticityEngine;
import com.bondx.elasticity.ElasticityEngine.ElasticityAnalysisResult;
import com.bondx.engine.cashflow.CashFlowScheduleGenerator;
import com.bondx.engine.model.BondPriceResult;
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.engine.model.SensitivityResult;
import com.bondx.engine.model.YieldResult;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.sensitivity.PriceSensitivityEngine;
import com.bondx.engine.yield.YieldCalculationEngine;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.marketdata.MarketDataProvider;
import com.bondx.marketdata.MarketDataQuote;
import com.bondx.repository.MarketObservationRepository;
import com.bondx.repository.PricingCalculationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class PricingOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(PricingOrchestrationService.class);
    private static final BigDecimal DEFAULT_TOLERANCE = new BigDecimal("1E-12");
    private static final int DEFAULT_MAX_ITERATIONS = 150;

    private final BondService bondService;
    private final BondPricingEngine pricingEngine;
    private final YieldCalculationEngine yieldEngine;
    private final PriceSensitivityEngine sensitivityEngine;
    private final CashFlowScheduleGenerator scheduleGenerator;
    private final MarketDataProvider marketDataProvider;
    private final MarketObservationRepository marketObservationRepository;
    private final PricingCalculationRepository pricingCalculationRepository;
    private final ElasticityEngine elasticityEngine;

    public PricingOrchestrationService(
            BondService bondService,
            BondPricingEngine pricingEngine,
            YieldCalculationEngine yieldEngine,
            PriceSensitivityEngine sensitivityEngine,
            CashFlowScheduleGenerator scheduleGenerator,
            MarketDataProvider marketDataProvider,
            MarketObservationRepository marketObservationRepository,
            PricingCalculationRepository pricingCalculationRepository,
            ElasticityEngine elasticityEngine
    ) {
        this.bondService = bondService;
        this.pricingEngine = pricingEngine;
        this.yieldEngine = yieldEngine;
        this.sensitivityEngine = sensitivityEngine;
        this.scheduleGenerator = scheduleGenerator;
        this.marketDataProvider = marketDataProvider;
        this.marketObservationRepository = marketObservationRepository;
        this.pricingCalculationRepository = pricingCalculationRepository;
        this.elasticityEngine = elasticityEngine;
    }

    @Transactional
    public PricingResponse calculatePrice(PricingRequest request) {
        BondEntity bondEntity = request.bondId() != null ? bondService.loadBondEntity(request.bondId()) : null;
        BondSpec spec = bondEntity != null
                ? bondService.toSpec(bondEntity)
                : bondService.resolveBondSpec(null, request.inlineBond());

        Set<LocalDate> holidays = toHolidaySet(request.holidays());
        BigDecimal yieldToUse = request.annualYield();
        MarketDataQuote quoteUsed = null;

        if (request.useMarketData()) {
            quoteUsed = marketDataProvider.requireFreshQuote(
                    spec.isin(), QuoteType.YIELD, Instant.now(), request.allowStaleMarketData());
            yieldToUse = quoteUsed.quoteValue();
        } else if (yieldToUse == null) {
            throw new InvalidFinancialInputException(
                    "annualYield must be provided when useMarketData is false");
        }

        BondPriceResult priceResult = pricingEngine.price(spec, request.settlementDate(), yieldToUse, holidays);
        SensitivityResult sensitivity = sensitivityEngine.analyze(
                spec, request.settlementDate(), yieldToUse, null, holidays);

        Long calcId = null;
        if (request.persistResult()) {
            if (bondEntity == null) {
                throw new InvalidFinancialInputException("persistResult=true requires a persisted bondId");
            }
            PricingCalculationEntity entity = new PricingCalculationEntity();
            entity.setBond(bondEntity);
            entity.setSettlementDate(request.settlementDate());
            entity.setInputYield(yieldToUse);
            entity.setCleanPrice(priceResult.cleanPrice());
            entity.setDirtyPrice(priceResult.dirtyPrice());
            entity.setAccruedInterest(priceResult.accruedInterest());
            entity.setPresentValue(priceResult.presentValue());
            entity.setYtm(yieldToUse);
            entity.setMacaulayDuration(sensitivity.macaulayDuration());
            entity.setModifiedDuration(sensitivity.modifiedDuration());
            entity.setConvexity(sensitivity.convexity());
            entity.setDv01(sensitivity.dv01());
            if (quoteUsed != null && quoteUsed.id() != null) {
                MarketObservationEntity obsRef = marketObservationRepository.getReferenceById(quoteUsed.id());
                entity.setMarketObservation(obsRef);
            }
            calcId = pricingCalculationRepository.save(entity).getId();
            log.info("Persisted pricing calculation id={} bondId={} cleanPrice={}",
                    calcId, bondEntity.getId(), priceResult.cleanPrice());
        }

        return new PricingResponse(
                calcId,
                bondEntity != null ? bondEntity.getId() : null,
                spec.isin(),
                priceResult.settlementDate(),
                priceResult.yieldUsed(),
                priceResult.cleanPrice(),
                priceResult.dirtyPrice(),
                priceResult.accruedInterest(),
                priceResult.presentValue(),
                priceResult.remainingCashFlowCount(),
                sensitivity,
                quoteUsed
        );
    }

    @Transactional(readOnly = true)
    public AccruedInterestResponse calculateAccruedInterest(AccruedInterestRequest request) {
        BondSpec spec = bondService.resolveBondSpec(request.bondId(), request.inlineBond());
        BigDecimal accrued = pricingEngine.computeAccruedInterest(
                spec, request.settlementDate(), toHolidaySet(request.holidays()));
        return new AccruedInterestResponse(
                request.bondId(),
                spec.isin(),
                request.settlementDate(),
                spec.dayCountConvention(),
                accrued
        );
    }

    @Transactional(readOnly = true)
    public List<ScheduleCashFlow> generateAdHocSchedule(CreateBondRequest inlineBond, List<LocalDate> holidays) {
        BondSpec spec = bondService.resolveBondSpec(null, inlineBond);
        return scheduleGenerator.generate(spec, toHolidaySet(holidays));
    }

    @Transactional(readOnly = true)
    public YieldResponse calculateYield(YieldRequest request) {
        if (request.cleanPrice() == null && request.dirtyPrice() == null) {
            throw new InvalidFinancialInputException("Either cleanPrice or dirtyPrice must be provided");
        }
        BondSpec spec = bondService.resolveBondSpec(request.bondId(), request.inlineBond());
        Set<LocalDate> holidays = toHolidaySet(request.holidays());
        int maxIter = request.maxIterations() != null ? request.maxIterations() : DEFAULT_MAX_ITERATIONS;
        BigDecimal tol = request.tolerance() != null ? request.tolerance() : DEFAULT_TOLERANCE;

        YieldResult result = request.cleanPrice() != null
                ? yieldEngine.solveYtmFromCleanPrice(spec, request.settlementDate(), request.cleanPrice(), holidays, maxIter, tol)
                : yieldEngine.solveYtmFromDirtyPrice(spec, request.settlementDate(), request.dirtyPrice(), holidays, maxIter, tol);

        return new YieldResponse(
                request.bondId(),
                spec.isin(),
                result.settlementDate(),
                result.ytm(),
                result.iterations(),
                result.methodUsed(),
                result.residualPriceError(),
                result.targetDirtyPrice(),
                result.accruedInterest()
        );
    }

    @Transactional(readOnly = true)
    public SensitivityResult calculateSensitivity(SensitivityRequest request) {
        BondSpec spec = bondService.resolveBondSpec(request.bondId(), request.inlineBond());
        return sensitivityEngine.analyze(
                spec,
                request.settlementDate(),
                request.baseYield(),
                request.yieldShiftsBps(),
                toHolidaySet(request.holidays()));
    }

    @Transactional(readOnly = true)
    public ElasticityAnalysisResult analyzeElasticity(ElasticityRequest request) {
        BondSpec spec = (request.bondId() != null || request.inlineBond() != null)
                ? bondService.resolveBondSpec(request.bondId(), request.inlineBond())
                : null;
        boolean simulated = request.simulatedAssumption() == null || request.simulatedAssumption();
        return elasticityEngine.analyze(
                spec,
                request.settlementDate(),
                request.basePrice(),
                request.baseDemandUnits(),
                request.elasticityCoefficient(),
                request.modelType(),
                request.priceShocksPct(),
                simulated
        );
    }

    @Transactional(readOnly = true)
    public List<PricingHistoryResponse> getPricingHistory(Long bondId, int limit) {
        int clamped = Math.min(Math.max(limit, 1), 100);
        List<PricingCalculationEntity> rows = bondId != null
                ? pricingCalculationRepository.findByBondIdOrderByCalculatedAtDesc(bondId, PageRequest.of(0, clamped))
                : pricingCalculationRepository.findAllByOrderByCalculatedAtDesc(PageRequest.of(0, clamped));

        return rows.stream().map(r -> new PricingHistoryResponse(
                r.getId(),
                r.getBond().getId(),
                r.getBond().getIsin(),
                r.getSettlementDate(),
                r.getCleanPrice(),
                r.getDirtyPrice(),
                r.getAccruedInterest(),
                r.getYtm(),
                r.getMacaulayDuration(),
                r.getModifiedDuration(),
                r.getConvexity(),
                r.getDv01(),
                r.getCalculatedAt()
        )).toList();
    }

    private Set<LocalDate> toHolidaySet(List<LocalDate> holidays) {
        return holidays == null ? Collections.emptySet() : new HashSet<>(holidays);
    }
}
