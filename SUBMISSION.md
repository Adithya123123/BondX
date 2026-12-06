Submission Header: Problem 1 — High-Precision Bond Pricing Engine

Candidate Name: V Jaya Naga Adithya

Institution & Roll Identifier: VIT-AP University | 23BCE9371

GitHub Repository Link: https://github.com/Adithya123123/BondX

Target Commit Hash: See coordinator submission / `git rev-parse HEAD` at codebase freeze

## 1. PROBLEM DEFINITION
Institutional fixed-income systems must value bonds deterministically across term-sheet conventions, day-count rules, irregular coupon stubs, stale or missing market feeds, and price-demand sensitivity. Binary floating-point (`double`) introduces base-10 drift that breaks accounting identities (`clean + accrued == dirty`) and produces irreproducible sensitivities. BondX addresses all five official dimensions—market data, complex term sheets, day-count fractions, cash-flow schedules, and demand elasticity—using pure `BigDecimal` arithmetic in Java 21 backed by MySQL 8.4 LTS.

## 2. SOLUTION APPROACH WITH USE CASE
An analyst selects or registers a bond (fixed-rate or zero-coupon, annual/semiannual/quarterly/monthly, optional stubs, day-count/business-day rules) via the dashboard or REST API, enters a settlement date, and chooses direct yield pricing, market-data lookup, or YTM solving from clean price. The backend builds the cash-flow schedule, computes `BigDecimal` valuation and risk metrics, optionally persists audit rows to MySQL, and plots sensitivity and elasticity curves via Chart.js.

**Trade-Off:** We selected 34-digit `BigDecimal` (`DECIMAL128`) over `double` for base-10 determinism, accepting slower raw arithmetic for exactness, then recovered throughput by hoisting `ln(base)` outside cash-flow loops.

## 3. USER INTERFACE DESIGN
A responsive dark-themed HTML5/CSS3/JS terminal (Chart.js 4.4.8) with five WAI-ARIA tabs: Pricing & Sensitivity (KPI cards + exact vs. Taylor curves), Cash-Flow Schedule, Market Data Feed (fresh/stale/simulated badges + ingestion), Demand Elasticity (scenario bars + limitations), and Bond Master & Audit History. Zero pricing math runs in JavaScript.

## 4. SYSTEM ARCHITECTURE & TECHNICAL APPROACH
BondX isolates a stateless quantitative kernel (`com.bondx.engine.*`, `elasticity`) from Spring Web controllers, DTO validation, services, and Flyway-managed MySQL 8.4 persistence (`DECIMAL(20,6)` / `DECIMAL(14,10)` columns).
- **Discounting:** $P_{\text{dirty}} = \sum CF_i (1 + y/m)^{-t_i}$ via 42-digit `BigDecimalMath.powFromLn` (integer fast-path + $\exp(x \ln a)$ for fractional periods).
- **Day-Count & Schedules:** `ACT/ACT (ICMA)` (Rule 251 quasi-coupon stubs), `ACT/ACT (ISDA)`, `ACT/360`, `ACT/365F`, `30/360 US`, and `30E/360`, plus EOM-preserving stub generation and weekend/holiday adjustment.
- **YTM & Risk:** Analytical-derivative Newton-Raphson with bracketed Bisection fallback ($10^{-12}$ tolerance, 150-iteration cap), plus closed-form Macaulay/Modified Duration, DV01, and Convexity.
- **Elasticity & Market Data:** `MarketDataProvider` enforces freshness thresholds on `SIMULATED_SAMPLE` quotes; `ElasticityEngine` models isoelastic $Q_0(P/P_0)^{\varepsilon_d}$ and linear demand curves.

## 5. INVARIANTS, CONCURRENCY & EDGE CONDITIONS
- **Invariants:** `cleanPrice + accruedInterest == dirtyPrice` (exact at `priceScale` via `clean = dirty - accrued`), deterministic outputs, strictly ascending non-duplicate cash-flow schedules, and DTO-only REST boundaries.
- **Concurrency:** Stateless engine beans and immutable Java 21 `record`s verified across 1,000 concurrent 16-thread tasks (`ConcurrencySafetyTest`).
- **Edge & Adversarial Tests:** Leap-day EOM (`2024-02-29`), short/long stubs, 30-year monthly schedules, 100-crore and `0.50` face values, negative yields, iteration-cap `YieldConvergenceException`, and stale/missing quote rejections (26/26 JUnit 5 tests passing).

## 6. EMPIRICAL BENCHMARKS & PERFORMANCE METRICS
Measured on JDK 21.0.6 (`Windows 11 amd64`, 4 cores, 44.20 MB post-GC heap, 10Y semiannual `ACT/ACT ICMA` bond, 20 periods):
- **Baseline Single-Thread Full Pricing (N=5,000):** `1,431.8 req/s` | Avg `698.13 us` | P50 `626.70 us` | P99 `1,746.90 us`
- **Optimized Single-Thread Full Pricing (N=5,000):** `4,659.9 req/s` | Avg `214.25 us` | P50 `155.00 us` | P99 `778.50 us` (**3.25x**)
- **Optimized `PreparedValuation` PV (N=5,000):** `11,157.7 req/s` | Avg `89.50 us` | P50 `81.60 us` | P99 `201.40 us` (**7.56x**)
- **Concurrent Full Pricing (4 threads, N=10,000):** `11,819.7 req/s` | Avg `326.34 us` | P50 `268.00 us` | P99 `2,036.30 us`
- **Concurrent YTM Solver (4 threads, N=2,000):** `2,671.4 req/s` | Avg `1,468.83 us` | P50 `1,257.60 us`

*(Docker Compose / MySQL Testcontainers were not executed locally because Docker is absent on the authoring host.)*

## 7. TRADE-OFF ANALYSIS & SCALABILITY LIMITS
`BigDecimal` exponentiation trades CPU cycles for decimal exactness, while synchronous JPA writes create MySQL IOPS contention at 10x scale. At 10x load, repeated schedule construction becomes CPU/GC-bound and audit inserts bottleneck storage. Remediation: cache `PreparedValuation` in Caffeine/Redis by `(bondId, updatedAt, settlementDate)`, stream audit logs asynchronously via Kafka/JDBC batching, and scale stateless pricing pods horizontally.

## 8. AI ASSISTANCE AUDIT LOG — MANDATORY
- **Tools Used:** Antigravity agentic coding assistant (Gemini, Google DeepMind).
- **Actual Bug Identified & Fixed:** In Phase 4, `BigDecimalMathTest.fractionalPowerMatchesKnownRootsAndLnExp` failed on `1.04^2.5` (`< 1E-28`). Diagnosis revealed the AI-authored test hardcoded an inaccurate hand-multiplied expected literal (`1.1030198967...`) for `1.0816 * sqrt(1.04)`, while `BigDecimalMath.pow` computed the true value (`1.10301990118...`). Fixed by verifying against Java's independent `BigDecimal.sqrt(MC)` and checking `(1.04^2.5)^2 == 1.04^5`.
