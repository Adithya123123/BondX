# BondX — High-Precision Bond Pricing Engine

## 1. Project Title
**BondX — Deterministic High-Precision Fixed-Income Valuation & Risk Analytics Engine**

## 2. Project Overview
BondX is a production-structured Java 21 / Spring Boot financial backend and interactive analytics terminal built for the Yubi Engineering Campus Challenge. It delivers deterministic `BigDecimal` fixed-income valuation, day-count fraction calculation, irregular-stub cash-flow scheduling, YTM root-finding, duration/convexity sensitivity analysis, market-data staleness monitoring, and price elasticity of demand modeling backed by MySQL 8.4 LTS.

## 3. Selected Yubi Problem Statement
**Problem 1 — High-Precision Bond Pricing Engine:**
Construct a deterministic, high-throughput bond pricing engine that handles:
1. Market data
2. Complex term-sheet conventions
3. Day-count fractions
4. Cash-flow schedules
5. Price elasticity of demand

## 4. Problem Definition
Fixed-income valuation requires strict numerical determinism and convention fidelity across heterogeneous debt instruments (sovereign/corporate fixed-rate bonds, zero-coupon bonds, irregular first/last coupon stubs, and diverse business-day/day-count rules). Binary floating-point (`double`/`float`) introduces representation drift that breaks `clean + accrued == dirty` accounting invariants and produces non-reproducible risk sensitivities. BondX solves this by isolating a stateless `BigDecimal` (`DECIMAL128`) quantitative kernel behind RESTful APIs and a Flyway-managed MySQL 8.4 schema.

## 5. Implemented Features
- **High-Precision Bond Pricing:** Dirty price, accrued interest, clean price (`clean = dirty - accrued`), PV of future cash flows, fixed-rate and zero-coupon bonds, periodic and annual yield compounding.
- **Cash-Flow Schedule Engine:** Annual, semiannual, quarterly, monthly, and zero-coupon schedules; EOM preservation across leap years; short/long front and back stubs; `UNADJUSTED`, `FOLLOWING`, `MODIFIED_FOLLOWING`, and `PRECEDING` business-day adjustments.
- **Day-Count Engine:** `ACT/ACT (ICMA)` (with Rule 251 quasi-coupon stub periods), `ACT/ACT (ISDA)`, `ACT/360`, `ACT/365F`, `30/360 US (Bond Basis)`, and `30E/360 (Eurobond)`.
- **Yield Calculation Engine:** Analytical-derivative Newton-Raphson solver with automatic bracketed Bisection fallback, supporting negative yields, configurable tolerances (`1E-12` default), and explicit `YieldConvergenceException` handling.
- **Price Sensitivity Engine:** Macaulay Duration, Modified Duration, DV01, Convexity, and multi-shift yield scenario analysis comparing exact revaluation against 1st-order Duration and 2nd-order Duration+Convexity Taylor approximations.
- **Market Data Module:** `MarketDataProvider` abstraction, timestamped observations, missing/stale quote rejection (`stale-threshold-minutes`), and clearly labeled `SIMULATED_SAMPLE` seed observations.
- **Price Elasticity of Demand:** Configurable `CONSTANT_ELASTICITY` and `LINEAR` demand models with implied YTM solving, regime classification, and explicit simulated-assumption disclosures.
- **Analytics Dashboard:** Responsive HTML5/CSS3/JS + Chart.js 4.4.8 terminal displaying pricing KPIs, sensitivity curves, cash-flow tables, market-data freshness, elasticity charts, bond creation, and calculation audit history.

## 6. Technology Stack
- **Backend:** Java 21 (Temurin), Spring Boot 3.4.3, Spring Web, Spring Data JPA, Hibernate 6, Bean Validation
- **Database:** MySQL 8.4 LTS (`mysql:8.4.4` in Compose), MySQL Connector/J 9.2.0, Flyway 11.3.4, HikariCP
- **Math & Dates:** `java.math.BigDecimal` (`MathContext.DECIMAL128`), custom pure-`BigDecimal` `BigDecimalMath`, `java.time`
- **Docs & Testing:** SpringDoc OpenAPI 2.8.5, JUnit 5, Mockito, Spring Boot Test, H2 (MySQL mode for non-Docker unit slices), Testcontainers 1.20.6
- **Frontend:** HTML5, CSS3, Vanilla JS, Chart.js 4.4.8
- **Build & DevOps:** Maven 3.9.9 + Maven Wrapper, Docker, Docker Compose

## 7. System Architecture
```
[HTML5/JS + Chart.js Dashboard]
              │ REST/JSON (DTOs only)
              ▼
[Spring Web Controllers + @RestControllerAdvice + OpenAPI]
              │
              ▼
[Service Layer: BondService / PricingOrchestrationService / DatabaseMarketDataProvider]
       │                                      │
       ▼                                      ▼
[Pure Stateless Financial Kernel]      [MySQL 8.4 LTS + Flyway + HikariCP]
 ├── engine/daycount (6 conventions)    ├── bonds & bond_conventions
 ├── engine/cashflow (stubs + BDC)      ├── cash_flow_schedules
 ├── engine/pricing  (DECIMAL128 PV)    ├── market_observations
 ├── engine/yield    (NR + Bisection)   └── pricing_calculations
 ├── engine/sensitivity (Dur/Conv/DV01)
 └── elasticity      (Isoelastic/Linear)
```

## 8. Repository Structure
```
BondX/
├── README.md
├── SUBMISSION.md
├── Dockerfile
├── src/
│   ├── main/java/com/bondx/
│   │   ├── BondXApplication.java
│   │   ├── config/ controller/ service/ domain/ dto/ repository/
│   │   ├── engine/{pricing,cashflow,yield,daycount,sensitivity,model}/
│   │   ├── marketdata/ elasticity/ exception/ util/
│   └── main/resources/
│       ├── application.yml
│       ├── db/migration/{V1__init_schema.sql,V2__seed_sample_data.sql}
│       └── static/{index.html,styles.css,app.js}
│   └── test/java/com/bondx/{engine,service,controller,integration,performance}/
└── tests/
    ├── fixtures/
    ├── sample-data/
    ├── benchmark/
    └── README.md
```
*(Root also includes `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/`, `docker-compose.yml`, `Makefile`, `.env.example`, `DEVELOPMENT_LOG.md`, `TECHNICAL_DEFENSE.md`, and the original prompt reference `sample.txt`.)*

## 9. Financial Calculation Methodology
- **Dirty Price / PV:** $P_{\text{dirty}} = \sum_{i=1}^{N} CF_i (1 + y/m)^{-t_i}$ where $t_i$ is measured in compounding periods ($m$ per year) via `BigDecimalMath.powFromLn` (42-digit internal precision, `DECIMAL128` output).
- **Accrued & Clean Invariant:** `dirtyPrice` and `accruedInterest` are rounded at `priceScale` (`HALF_EVEN`), then `cleanPrice = dirtyPrice - accruedInterest`, guaranteeing `clean + accrued == dirty` with zero rounding drift.
- **YTM Solver:** Safeguarded Newton-Raphson using analytical $P'(y)$ bounded inside $[y_{\text{low}}, y_{\text{high}}]$ with automatic Bisection fallback; converges to $10^{-12}$ within 150 iterations.
- **Duration & Convexity:** Analytical Macaulay Duration, Modified Duration $= D_{\text{Mac}} / (1 + y/m)$, DV01 $= D_{\text{Mod}} \cdot P_{\text{dirty}} \cdot 10^{-4}$, and Convexity $= P''(y) / P(y)$.
- **Demand Elasticity:** Isoelastic $Q(P) = Q_0 (P/P_0)^{\varepsilon_d}$ and Linear $Q(P) = \max(0, Q_0[1 + \varepsilon_d (P-P_0)/P_0])$. Sample $Q_0$ and $\varepsilon_d$ are explicitly marked simulated.

## 10. Day-Count Conventions
- `ACT_ACT_ICMA`: Actual days / (`frequency * actualDays(quasiCouponPeriod)`), supporting short/long stubs.
- `ACT_ACT_ISDA`: Splits `[start, end)` at Jan 1 boundaries, dividing leap-year days by 366 and non-leap days by 365.
- `ACT_360`: Actual days / 360.
- `ACT_365F`: Actual days / 365.
- `THIRTY_360_US`: US Bond Basis (Feb EOM rule + $D_1=31 \to 30$, $D_2=31$ if $D_1 \ge 30 \to 30$).
- `THIRTY_E_360`: Eurobond 30E/360 ($D_1 = \min(D_1, 30)$, $D_2 = \min(D_2, 30)$).

## 11. Database Design Overview
Flyway migration `V1__init_schema.sql` creates 5 normalized InnoDB tables using fixed-point `DECIMAL` columns only:
- `bonds` (`DECIMAL(20,6)` face value, `DECIMAL(12,8)` coupon rate, `CHECK` constraints, unique `isin`)
- `bond_conventions` (1:1 FK to `bonds` storing day-count, business-day, compounding, rounding, scale, stub type)
- `market_observations` (`DECIMAL(20,8)` quote value, `observed_at`, `is_simulated`, composite index `(instrument_code, quote_type, observed_at DESC)`)
- `pricing_calculations` (audit history FK to `bonds` and nullable FK to `market_observations`)
- `cash_flow_schedules` (unique `(bond_id, sequence_number)`, `DECIMAL(16,10)` DCF, `DECIMAL(20,6)` cash flows)

`V2__seed_sample_data.sql` seeds 4 simulated sample bonds and 5 simulated market observations (including 1 aged quote to demonstrate stale-data detection).

## 12. Prerequisites
- **Docker path (recommended):** Docker + Docker Compose v2
- **Native path:** JDK 21, Maven 3.9+ (or included `./mvnw`), MySQL 8.4 LTS

## 13. Installation Instructions
```bash
git clone <your-repo-url>
cd BondX
cp .env.example .env
```

## 14. Environment Variables
| Variable | Description | Default |
|---|---|---|
| `SPRING_DATASOURCE_URL` | MySQL JDBC URL | `jdbc:mysql://localhost:3306/bondx?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
| `SPRING_DATASOURCE_USERNAME` | MySQL username | `bondx_user` |
| `SPRING_DATASOURCE_PASSWORD` | MySQL password (set via env, never committed) | *(empty)* |
| `BONDX_MARKETDATA_STALE_MINUTES` | Quote staleness threshold (minutes) | `60` |
| `BONDX_DB_PORT` / `BONDX_APP_PORT` | Compose host port mappings | `3307` / `8080` |

## 15. MySQL Setup
When running natively against an existing MySQL 8.4 instance:
```sql
CREATE DATABASE IF NOT EXISTS bondx;
CREATE USER IF NOT EXISTS 'bondx_user'@'localhost' IDENTIFIED BY '<your_password>';
GRANT ALL PRIVILEGES ON bondx.* TO 'bondx_user'@'localhost';
FLUSH PRIVILEGES;
```
Flyway automatically runs `V1__init_schema.sql` and `V2__seed_sample_data.sql` on application startup.

## 16. One-Command Execution
```bash
docker compose up --build
```
Or via Makefile:
```bash
make run
```
Once healthy, open:
- **Analytics Dashboard:** http://localhost:8080/
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **Health Check:** http://localhost:8080/actuator/health

*(Note: Because Docker is not installed on the local development host used during authoring, `docker compose up --build` and Testcontainers MySQL execution have been structurally verified against `mysql:8.4.4` and `eclipse-temurin:21.0.6_7`, while all unit, API, concurrency, and benchmark runs were executed natively on JDK 21.0.6 + Maven 3.9.9.)*

## 17. API Documentation
Interactive OpenAPI specification is served at `/swagger-ui.html` and `/v3/api-docs`.
Key endpoints:
- `POST /api/v1/bonds`, `GET /api/v1/bonds`, `GET /api/v1/bonds/{id}`, `GET /api/v1/bonds/isin/{isin}`, `PUT /api/v1/bonds/{id}`, `GET /api/v1/bonds/{id}/cash-flows`
- `POST /api/v1/pricing/calculate`, `POST /api/v1/pricing/accrued-interest`, `POST /api/v1/pricing/cash-flows`, `POST /api/v1/pricing/yield`, `POST /api/v1/pricing/sensitivity`, `GET /api/v1/pricing/history`
- `GET /api/v1/market-data`, `GET /api/v1/market-data/{instrumentCode}`, `GET /api/v1/market-data/{instrumentCode}/latest`, `POST /api/v1/market-data`
- `POST /api/v1/elasticity/analyze`

## 18. Sample API Requests
```bash
curl -X POST http://localhost:8080/api/v1/pricing/calculate \
  -H "Content-Type: application/json" \
  -d '{
    "bondId": 1,
    "settlementDate": "2026-06-15",
    "annualYield": 0.0705,
    "useMarketData": false,
    "persistResult": true
  }'
```

## 19. Sample API Responses
```json
{
  "calculationId": 1,
  "bondId": 1,
  "isin": "IN0020250011",
  "settlementDate": "2026-06-15",
  "yieldUsed": 0.0705,
  "cleanPrice": 1007.123456,
  "dirtyPrice": 1031.255678,
  "accruedInterest": 24.132222,
  "presentValue": 1031.255678,
  "remainingCashFlowCount": 15
}
```
*(Illustrative response structure; exact values depend on term sheet and settlement date.)*

## 20. Automated Testing Commands
```bash
./mvnw test -B
```
Runs all 26 JUnit 5 tests (unit math, day-count, schedules, pricing/yield, sensitivity, invariant/adversarial matrix, 16-thread concurrency, Mockito market-data/elasticity, Spring Boot MockMvc integration, and benchmark). Testcontainers `MySqlTestcontainersIT` automatically runs when Docker is available.

## 21. Performance Benchmarking Instructions
```bash
./mvnw test -Dtest=BondXPerformanceBenchmarkTest -B
```
Measured results on JDK 21.0.6 (`Windows 11 amd64`, 4 cores, 10Y Semiannual `ACT/ACT ICMA` bond) are saved to `tests/benchmark/benchmark-results.txt`:
- **Baseline Single-Thread Full Pricing:** `1,431.8 req/s` (`Avg: 698.13 us`, `P50: 626.70 us`, `P99: 1,746.90 us`)
- **Optimized Single-Thread Full Pricing (hoisted `ln(base)` + unit recurrence):** `4,659.9 req/s` (`Avg: 214.25 us`, `P50: 155.00 us`, `P99: 778.50 us`) — **3.25x speedup**
- **Optimized `PreparedValuation` PV:** `11,157.7 req/s` (`Avg: 89.50 us`, `P50: 81.60 us`, `P99: 201.40 us`) — **7.56x speedup**
- **Concurrent Full Pricing (4 threads):** `11,819.7 req/s` (`Avg: 326.34 us`, `P50: 268.00 us`, `P99: 2,036.30 us`)
- **Concurrent YTM Solver (4 threads):** `2,671.4 req/s` (`Avg: 1,468.83 us`, `P50: 1,257.60 us`)

## 22. Known Limitations
1. Business-day calendar defaults to weekend adjustment unless explicit `holidays` dates are supplied in the API request.
2. Market observations and elasticity demand parameters seeded in `V2__seed_sample_data.sql` are simulated sample data, not live exchange feeds.
3. Docker Compose / Testcontainers `mysql:8.4.4` execution was not run on the local authoring machine because Docker is not installed locally.
