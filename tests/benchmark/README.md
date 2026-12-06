# BondX Performance Benchmarks

The empirical benchmark suite (`com.bondx.performance.BondXPerformanceBenchmarkTest`) measures:

1. **Baseline Single-Thread Full Pricing:** Full cash-flow generation + `ACT/ACT (ICMA)` day-count calculation + `BigDecimal (DECIMAL128)` discounting across a 10-year semiannual bond (20 periods).
2. **Optimized `PreparedValuation` Reuse:** Precomputing period exponents once per term-sheet/settlement pair before evaluating present value.
3. **Concurrent Full Pricing / YTM Root-Finding / 9-Point Sensitivity Curve:** Multi-threaded `ExecutorService` execution across up to 8 threads.

Run locally with:
```bash
./mvnw test -Dtest=BondXPerformanceBenchmarkTest
```

Latest measured output is written to `tests/benchmark/benchmark-results.txt`.
