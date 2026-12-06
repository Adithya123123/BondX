# BondX Development Log

Chronological engineering log for **BondX — High-Precision Bond Pricing Engine** (Yubi Engineering Campus Challenge, Problem 1).

---

## Phase 1 — Requirements Analysis
- **Workspace & Spec Inspection:** Read `sample.txt` and Master Project Prompt. Confirmed 5 mandatory problem pillars: Market data, complex term-sheet conventions, day-count fractions, cash-flow schedules, and price elasticity of demand.
- **Environment Audit:** Verified Java `21.0.6` (Temurin), Maven `3.9.9`, Git `2.45.1`, and local `MySQL80` (`8.0.46`) running. Observed Docker is **not** installed locally; authored pinned `Dockerfile` and `docker-compose.yml` (`mysql:8.4.4`) for clean evaluator container execution while executing tests and benchmarks directly on JDK 21 + Maven.

## Phase 2 — Architecture Design
- Separated pure stateless `com.bondx.engine.*` packages from Spring Data JPA persistence (`domain`, `repository`) and thin REST controllers (`controller`, `dto`).
- Chose `BigDecimal` (`DECIMAL128` internally, explicit `RoundingMode.HALF_EVEN` at output) and custom pure-`BigDecimal` `BigDecimalMath` for fractional period exponents without `double` fallback.

## Phase 3 — Project Setup
- Initialized `pom.xml` with pinned Spring Boot `3.4.3`, Java `21`, MySQL Connector/J `9.2.0`, Flyway `11.3.4`, SpringDoc `2.8.5`, Testcontainers `1.20.6`.
- **Tooling Issue Encountered & Fixed:** Running `mvn -N wrapper:wrapper -Dmaven=3.9.9` unquoted in PowerShell split `.9.9` as a separate Maven lifecycle phase, producing `maven-wrapper.properties` with version `3` (404 on download). Fixed by quoting `"-Dmaven=3.9.9"` and verified `.\mvnw.cmd compile -B`.

## Phase 4 — Financial Engine & Real AI Bug Caught
- Implemented `BigDecimalMath`, `DayCountEngine` (`ACT_ACT_ICMA`, `ACT_ACT_ISDA`, `ACT_360`, `ACT_365F`, `THIRTY_360_US`, `THIRTY_E_360`), `CashFlowScheduleGenerator`, `BondPricingEngine`, `YieldCalculationEngine`, and `PriceSensitivityEngine`.
- **Actual AI-Generated Error Caught & Fixed:** During initial unit testing of `BigDecimalMathTest.fractionalPowerMatchesKnownRootsAndLnExp`, the test failed on line 35 (`1.04^2.5`). Diagnosis showed the AI-authored test hard-coded an inaccurate mental product (`1.1030198967...` instead of `1.0816 * sqrt(1.04) = 1.10301990118...`), while `BigDecimalMath.pow()` was actually correct. Fixed by replacing the hand-typed decimal constant with independent programmatic closed-form checks using Java's `BigDecimal.sqrt(MC)` and verifying `(1.04^2.5)^2 == 1.04^5` to `1E-28`.
- **Unit Test Verification:** All 16 engine tests passed (`BUILD SUCCESS`).

## Phase 5 & 6 — Market Data, Elasticity, Persistence, REST APIs & Full Testing
- Implemented `DatabaseMarketDataProvider`, `ElasticityEngine`, 5 JPA entities, 4 Spring Data repositories, `BondService`, `PricingOrchestrationService`, `GlobalExceptionHandler`, and 4 REST controllers.
- Added `AdversarialAndInvariantTest`, `ConcurrencySafetyTest` (1,000 concurrent tasks across 16 threads), `MarketDataAndElasticityTest`, `BondXApiIntegrationTest` (H2 MySQL mode), and `MySqlTestcontainersIT` (`@Testcontainers(disabledWithoutDocker = true)`).
- All 25 unit + API integration tests passed.

## Phase 7 — Frontend Dashboard
- Retrieved Modern Web Guidance (`responsive-table`, `forms`, `validate-input-after-interaction`, `tabs`) and built `src/main/resources/static/{index.html,styles.css,app.js}` with Chart.js `4.4.8` and zero client-side pricing math.

## Phase 8 — Empirical Benchmarking & Bottleneck Optimization
- **Baseline Benchmark (`BondXPerformanceBenchmarkTest`, JDK 21.0.6, Windows 11, 4 cores, 10Y Semiannual `ACT/ACT ICMA`):**
  - `SingleFullPrice`: `1,431.8 req/s` (`Avg: 698.13 us`, `P50: 626.70 us`, `P99: 1,746.90 us`)
  - `PreparedPV`: `1,475.5 req/s` (`Avg: 677.41 us`)
  - `ConcurrentFullPrice` (4 threads): `2,569.4 req/s`
  - `ConcurrentYTM` (4 threads): `417.5 req/s`
  - `ConcurrentSensitivity` (4 threads): `245.8 req/s`
- **Bottleneck Diagnosis:** `PreparedPV` barely beat `SingleFullPrice` because `BigDecimalMath.pow(base, -t_i)` recomputed `ln(base)` and `exp(...)` 20 separate times per bond valuation.
- **Fix Applied:** Added `BigDecimalMath.powFromLn(lnBase, exponent, mc)` to hoist `ln(base)` once per valuation and added an exact unit-step multiplicative recurrence (`df_k = df_{k-1} * (1/base)`) across `BondPricingEngine`, `YieldCalculationEngine`, and `PriceSensitivityEngine`.
- **Optimized Benchmark Results (26/26 tests passing):**
  - `SingleFullPrice`: `4,659.9 req/s` (`Avg: 214.25 us`, `P50: 155.00 us`, `P99: 778.50 us`) — **3.25x faster**
  - `PreparedPV`: `11,157.7 req/s` (`Avg: 89.50 us`, `P50: 81.60 us`, `P99: 201.40 us`) — **7.56x faster**
  - `ConcurrentFullPrice` (4 threads): `11,819.7 req/s` (`Avg: 326.34 us`, `P50: 268.00 us`) — **4.60x faster**
  - `ConcurrentYTM` (4 threads): `2,671.4 req/s` (`Avg: 1,468.83 us`, `P50: 1,257.60 us`) — **6.40x faster**
  - `ConcurrentSensitivity` (4 threads): `1,445.5 req/s` (`Avg: 2,734.26 us`, `P50: 1,837.50 us`) — **5.88x faster**

## Remaining Limitations
- Docker Compose & Testcontainers `mysql:8.4.4` runtime could not be executed locally due to missing Docker installation.
- Holiday calendar relies on explicit request holiday dates beyond standard weekend adjustment.
