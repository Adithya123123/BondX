package com.bondx.elasticity;

import com.bondx.engine.model.BondSpec;
import com.bondx.engine.yield.YieldCalculationEngine;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.util.BigDecimalMath;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic Price Elasticity of Demand engine for fixed-income primary/secondary demand scenarios.
 * <p>
 * Note: Baseline reference demand (Q0) and elasticity coefficients (epsilon) used in sample runs are
 * clearly flagged as simulated institutional demand assumptions rather than empirical order-book fits.
 */
@Component
public class ElasticityEngine {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final List<BigDecimal> DEFAULT_PRICE_SHOCKS_PCT = List.of(
            new BigDecimal("-5.0"),
            new BigDecimal("-2.5"),
            new BigDecimal("-1.0"),
            BigDecimal.ZERO,
            new BigDecimal("1.0"),
            new BigDecimal("2.5"),
            new BigDecimal("5.0")
    );

    private final YieldCalculationEngine yieldEngine;

    public ElasticityEngine(YieldCalculationEngine yieldEngine) {
        this.yieldEngine = yieldEngine;
    }

    public ElasticityAnalysisResult analyze(
            BondSpec bondSpec,
            LocalDate settlementDate,
            BigDecimal basePrice,
            BigDecimal baseDemandUnits,
            BigDecimal elasticityCoefficient,
            ElasticityModelType modelType,
            List<BigDecimal> priceShocksPct,
            boolean simulatedAssumption
    ) {
        Objects.requireNonNull(basePrice, "basePrice is required");
        Objects.requireNonNull(baseDemandUnits, "baseDemandUnits is required");
        Objects.requireNonNull(elasticityCoefficient, "elasticityCoefficient is required");
        Objects.requireNonNull(modelType, "modelType is required");

        if (basePrice.signum() <= 0) {
            throw new InvalidFinancialInputException("Base price P0 must be strictly positive");
        }
        if (baseDemandUnits.signum() <= 0) {
            throw new InvalidFinancialInputException("Base demand Q0 must be strictly positive");
        }

        List<BigDecimal> shocks = (priceShocksPct == null || priceShocksPct.isEmpty())
                ? DEFAULT_PRICE_SHOCKS_PCT
                : priceShocksPct;

        BigDecimal baseNotionalDemand = basePrice.multiply(baseDemandUnits, MC);
        String regime = classifyRegime(elasticityCoefficient);

        List<ElasticityScenarioPoint> points = new ArrayList<>(shocks.size());
        for (BigDecimal shockPct : shocks) {
            BigDecimal relativeDelta = shockPct.divide(HUNDRED, MC);
            BigDecimal priceRatio = BigDecimal.ONE.add(relativeDelta, MC);
            if (priceRatio.signum() <= 0) {
                throw new InvalidFinancialInputException(
                        "Price shock " + shockPct + "% produces non-positive bond price");
            }

            BigDecimal scenarioPrice = basePrice.multiply(priceRatio, MC);
            BigDecimal estimatedDemand = computeDemand(
                    baseDemandUnits, priceRatio, relativeDelta, elasticityCoefficient, modelType);

            BigDecimal demandChangePct = estimatedDemand.subtract(baseDemandUnits, MC)
                    .divide(baseDemandUnits, MC)
                    .multiply(HUNDRED, MC);
            BigDecimal scenarioRevenue = scenarioPrice.multiply(estimatedDemand, MC);
            BigDecimal revenueChangePct = scenarioRevenue.subtract(baseNotionalDemand, MC)
                    .divide(baseNotionalDemand, MC)
                    .multiply(HUNDRED, MC);

            BigDecimal impliedYtm = null;
            if (bondSpec != null && settlementDate != null) {
                impliedYtm = yieldEngine.solveYtmFromCleanPrice(
                        bondSpec, settlementDate, scenarioPrice.setScale(bondSpec.priceScale(), bondSpec.roundingMode()))
                        .ytm();
            }

            points.add(new ElasticityScenarioPoint(
                    shockPct.setScale(2, RoundingMode.HALF_EVEN),
                    scenarioPrice.setScale(6, RoundingMode.HALF_EVEN),
                    impliedYtm,
                    estimatedDemand.setScale(4, RoundingMode.HALF_EVEN),
                    scenarioRevenue.setScale(4, RoundingMode.HALF_EVEN),
                    demandChangePct.setScale(4, RoundingMode.HALF_EVEN),
                    revenueChangePct.setScale(4, RoundingMode.HALF_EVEN)
            ));
        }

        String dataClassification = simulatedAssumption
                ? "SIMULATED_DEMAND_ASSUMPTION"
                : "USER_SUPPLIED_EMPIRICAL_ESTIMATE";

        return new ElasticityAnalysisResult(
                modelType,
                basePrice.setScale(6, RoundingMode.HALF_EVEN),
                baseDemandUnits.setScale(4, RoundingMode.HALF_EVEN),
                elasticityCoefficient.setScale(4, RoundingMode.HALF_EVEN),
                regime,
                dataClassification,
                simulatedAssumption,
                Collections.unmodifiableList(points),
                buildInterpretation(elasticityCoefficient, regime),
                List.of(
                        "Assumes ceteris paribus liquidity, credit spread, and macro benchmark curve.",
                        "Single-factor elasticity does not capture discrete institutional lot-size cliffs or auction bid caps.",
                        "Sample demand baseline (Q0) and elasticity (epsilon) are simulated unless calibrated from empirical book-building data."
                )
        );
    }

    private BigDecimal computeDemand(
            BigDecimal baseDemand,
            BigDecimal priceRatio,
            BigDecimal relativePriceChange,
            BigDecimal elasticity,
            ElasticityModelType modelType
    ) {
        return switch (modelType) {
            case CONSTANT_ELASTICITY -> baseDemand.multiply(BigDecimalMath.pow(priceRatio, elasticity, MC), MC);
            case LINEAR -> {
                BigDecimal factor = BigDecimal.ONE.add(elasticity.multiply(relativePriceChange, MC), MC);
                yield factor.signum() <= 0 ? BigDecimal.ZERO : baseDemand.multiply(factor, MC);
            }
        };
    }

    private String classifyRegime(BigDecimal elasticity) {
        int cmp = elasticity.abs().compareTo(BigDecimal.ONE);
        if (cmp > 0) {
            return "ELASTIC";
        }
        if (cmp == 0) {
            return "UNIT_ELASTIC";
        }
        return "INELASTIC";
    }

    private String buildInterpretation(BigDecimal elasticity, String regime) {
        if (elasticity.signum() < 0) {
            return String.format(
                    "%s demand (epsilon=%s): a +1%% bond price increase (lower yield) reduces estimated demand by ~%s%%.",
                    regime, elasticity.toPlainString(), elasticity.abs().toPlainString());
        }
        return String.format(
                "%s positive-slope demand (epsilon=%s): momentum/crowding regime where higher price associates with higher demand.",
                regime, elasticity.toPlainString());
    }

    public record ElasticityScenarioPoint(
            BigDecimal priceShockPct,
            BigDecimal scenarioCleanPrice,
            BigDecimal impliedYtm,
            BigDecimal estimatedDemandUnits,
            BigDecimal projectedMarketValue,
            BigDecimal demandChangePct,
            BigDecimal revenueChangePct
    ) {
    }

    public record ElasticityAnalysisResult(
            ElasticityModelType modelType,
            BigDecimal basePrice,
            BigDecimal baseDemandUnits,
            BigDecimal elasticityCoefficient,
            String elasticityRegime,
            String dataClassification,
            boolean simulatedBaseline,
            List<ElasticityScenarioPoint> scenarios,
            String interpretation,
            List<String> modelLimitations
    ) {
    }
}
