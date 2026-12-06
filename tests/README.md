# BondX Test & Benchmark Suite

Automated JUnit 5 tests live under `src/test/java/com/bondx/` following Maven conventions:

- `engine/`: Mathematical formula verification (`BigDecimalMathTest`, `DayCountEngineTest`, `CashFlowScheduleGeneratorTest`, `BondPricingAndYieldEngineTest`, `PriceSensitivityEngineTest`), invariant/adversarial matrix (`AdversarialAndInvariantTest`), and 16-thread concurrency verification (`ConcurrencySafetyTest`).
- `service/`: Market data staleness/validation and elasticity invariants (`MarketDataAndElasticityTest`).
- `controller/`: End-to-end REST API & persistence integration tests (`BondXApiIntegrationTest`).
- `integration/`: MySQL 8.4 LTS Flyway + Hibernate schema verification via Testcontainers (`MySqlTestcontainersIT`, automatically runs when Docker is available).
- `performance/`: Empirical throughput & latency percentile benchmarks (`BondXPerformanceBenchmarkTest`).

## Commands

Run the full automated unit + API test suite:
```bash
./mvnw test
```

Run the empirical benchmark suite:
```bash
./mvnw test -Dtest=BondXPerformanceBenchmarkTest
```
