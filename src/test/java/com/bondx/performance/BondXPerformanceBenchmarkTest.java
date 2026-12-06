package com.bondx.performance;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.BusinessDayConvention;
import com.bondx.domain.enums.CouponFrequency;
import com.bondx.domain.enums.DayCountConvention;
import com.bondx.domain.enums.StubType;
import com.bondx.domain.enums.YieldCompounding;
import com.bondx.engine.cashflow.BusinessDayAdjuster;
import com.bondx.engine.cashflow.CashFlowScheduleGenerator;
import com.bondx.engine.daycount.DayCountEngine;
import com.bondx.engine.model.BondPriceResult;
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.pricing.BondPricingEngine;
import com.bondx.engine.pricing.BondPricingEngine.PreparedValuation;
import com.bondx.engine.sensitivity.PriceSensitivityEngine;
import com.bondx.engine.yield.YieldCalculationEngine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reproducible empirical microbenchmark measuring baseline vs. concurrent/prepared
 * BigDecimal pricing, YTM solving, and sensitivity analysis throughput and latency percentiles.
 */
class BondXPerformanceBenchmarkTest {

    private final DayCountEngine dayCountEngine = new DayCountEngine();
    private final CashFlowScheduleGenerator scheduleGenerator =
            new CashFlowScheduleGenerator(dayCountEngine, new BusinessDayAdjuster());
    private final BondPricingEngine pricingEngine = new BondPricingEngine(dayCountEngine, scheduleGenerator);
    private final YieldCalculationEngine yieldEngine = new YieldCalculationEngine(pricingEngine);
    private final PriceSensitivityEngine sensitivityEngine = new PriceSensitivityEngine(pricingEngine);

    @Test
    void measureBaselineAndConcurrentThroughput() throws Exception {
        BondSpec tenYearSemi = new BondSpec(
                "BENCH_10Y", BondType.FIXED_RATE, new BigDecimal("1000"), new BigDecimal("0.0718"),
                CouponFrequency.SEMIANNUAL, LocalDate.of(2023, 8, 14), null, null, LocalDate.of(2033, 8, 14),
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.MODIFIED_FOLLOWING,
                YieldCompounding.PERIODIC, RoundingMode.HALF_EVEN, 6, StubType.NONE);

        LocalDate settle = LocalDate.of(2026, 6, 15);
        BigDecimal yield = new BigDecimal("0.0705");

        // JIT warmup
        for (int i = 0; i < 2000; i++) {
            pricingEngine.price(tenYearSemi, settle, yield);
            yieldEngine.solveYtmFromCleanPrice(tenYearSemi, settle, new BigDecimal("1008.25"));
        }

        // 1. Baseline: Single-threaded full pricing (schedule + day-count + BigDecimal PV)
        int singleIterations = 5000;
        long[] singleLatenciesNs = new long[singleIterations];
        long t0 = System.nanoTime();
        for (int i = 0; i < singleIterations; i++) {
            long s = System.nanoTime();
            BondPriceResult res = pricingEngine.price(tenYearSemi, settle, yield);
            assertTrue(res.dirtyPrice().signum() > 0);
            singleLatenciesNs[i] = System.nanoTime() - s;
        }
        long singleTotalNs = System.nanoTime() - t0;

        // 2. Optimized reuse: Pre-prepared valuation across yield evaluations (5000 ops)
        PreparedValuation prepared = pricingEngine.prepareValuation(tenYearSemi, settle, Collections.emptySet());
        long[] preparedLatenciesNs = new long[singleIterations];
        long tp0 = System.nanoTime();
        for (int i = 0; i < singleIterations; i++) {
            long s = System.nanoTime();
            BigDecimal pv = pricingEngine.computePresentValue(prepared, yield);
            assertTrue(pv.signum() > 0);
            preparedLatenciesNs[i] = System.nanoTime() - s;
        }
        long preparedTotalNs = System.nanoTime() - tp0;

        // 3. Concurrent full pricing across 8 threads (10,000 requests)
        int threads = Math.min(8, Math.max(2, Runtime.getRuntime().availableProcessors()));
        int concurrentRequests = 10000;
        long[] concLatenciesNs = runConcurrentPricing(tenYearSemi, settle, yield, threads, concurrentRequests);

        // 4. Concurrent YTM root-finding across 8 threads (2,000 requests)
        long[] ytmLatenciesNs = runConcurrentYtm(tenYearSemi, settle, new BigDecimal("1008.25"), threads, 2000);

        // 5. Concurrent full 9-point sensitivity curve across 8 threads (2,000 requests)
        long[] sensLatenciesNs = runConcurrentSensitivity(tenYearSemi, settle, yield, threads, 2000);

        Runtime rt = Runtime.getRuntime();
        rt.gc();
        double usedHeapMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);

        String report = String.format("""
                === BondX Empirical Benchmark Report ===
                Java Version: %s (%s)
                OS / Arch: %s %s
                Available CPU Cores: %d
                Used Heap (post-GC): %.2f MB
                Bond Workload: 10Y Semiannual Fixed-Rate (ACT/ACT ICMA, 20 periods, BigDecimal DECIMAL128)

                1) Baseline Single-Thread Full Pricing (N=%d):
                   %s
                2) PreparedValuation Reuse Single-Thread PV (N=%d):
                   %s
                3) Concurrent Full Pricing (%d threads, N=%d):
                   %s
                4) Concurrent YTM Newton-Bisection Solver (%d threads, N=2000):
                   %s
                5) Concurrent 9-Point Sensitivity + Convexity (%d threads, N=2000):
                   %s
                """,
                System.getProperty("java.version"),
                System.getProperty("java.vm.name"),
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                rt.availableProcessors(),
                usedHeapMb,
                singleIterations, summarize("SingleFullPrice", singleLatenciesNs, singleTotalNs),
                singleIterations, summarize("PreparedPV", preparedLatenciesNs, preparedTotalNs),
                threads, concurrentRequests, summarizeConcurrent("ConcurrentFullPrice", concLatenciesNs),
                threads, summarizeConcurrent("ConcurrentYTM", ytmLatenciesNs),
                threads, summarizeConcurrent("ConcurrentSensitivity", sensLatenciesNs)
        );

        System.out.println(report);
        Path outDir = Path.of("tests", "benchmark");
        Files.createDirectories(outDir);
        Files.writeString(outDir.resolve("benchmark-results.txt"), report);
    }

    private long[] runConcurrentPricing(
            BondSpec spec, LocalDate settle, BigDecimal yield, int threads, int count) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Long>> tasks = new ArrayList<>(count);
            long wallStart = System.nanoTime();
            for (int i = 0; i < count; i++) {
                tasks.add(() -> {
                    long s = System.nanoTime();
                    pricingEngine.price(spec, settle, yield);
                    return System.nanoTime() - s;
                });
            }
            List<Future<Long>> futures = pool.invokeAll(tasks);
            long wallNs = System.nanoTime() - wallStart;
            long[] lats = new long[count + 1];
            for (int i = 0; i < count; i++) {
                lats[i] = futures.get(i).get();
            }
            lats[count] = wallNs;
            return lats;
        }
    }

    private long[] runConcurrentYtm(
            BondSpec spec, LocalDate settle, BigDecimal cleanPrice, int threads, int count) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Long>> tasks = new ArrayList<>(count);
            long wallStart = System.nanoTime();
            for (int i = 0; i < count; i++) {
                tasks.add(() -> {
                    long s = System.nanoTime();
                    yieldEngine.solveYtmFromCleanPrice(spec, settle, cleanPrice);
                    return System.nanoTime() - s;
                });
            }
            List<Future<Long>> futures = pool.invokeAll(tasks);
            long wallNs = System.nanoTime() - wallStart;
            long[] lats = new long[count + 1];
            for (int i = 0; i < count; i++) {
                lats[i] = futures.get(i).get();
            }
            lats[count] = wallNs;
            return lats;
        }
    }

    private long[] runConcurrentSensitivity(
            BondSpec spec, LocalDate settle, BigDecimal yield, int threads, int count) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Long>> tasks = new ArrayList<>(count);
            long wallStart = System.nanoTime();
            for (int i = 0; i < count; i++) {
                tasks.add(() -> {
                    long s = System.nanoTime();
                    sensitivityEngine.analyze(spec, settle, yield);
                    return System.nanoTime() - s;
                });
            }
            List<Future<Long>> futures = pool.invokeAll(tasks);
            long wallNs = System.nanoTime() - wallStart;
            long[] lats = new long[count + 1];
            for (int i = 0; i < count; i++) {
                lats[i] = futures.get(i).get();
            }
            lats[count] = wallNs;
            return lats;
        }
    }

    private String summarize(String label, long[] latenciesNs, long totalWallNs) {
        long[] sorted = Arrays.copyOf(latenciesNs, latenciesNs.length);
        Arrays.sort(sorted);
        double avgUs = Arrays.stream(sorted).average().orElse(0) / 1000.0;
        double p50Us = percentile(sorted, 0.50) / 1000.0;
        double p95Us = percentile(sorted, 0.95) / 1000.0;
        double p99Us = percentile(sorted, 0.99) / 1000.0;
        double rps = latenciesNs.length / (totalWallNs / 1_000_000_000.0);
        return String.format("%s -> Throughput: %.1f req/s | Avg: %.2f us | P50: %.2f us | P95: %.2f us | P99: %.2f us",
                label, rps, avgUs, p50Us, p95Us, p99Us);
    }

    private String summarizeConcurrent(String label, long[] latenciesWithWall) {
        int n = latenciesWithWall.length - 1;
        long wallNs = latenciesWithWall[n];
        long[] onlyLat = Arrays.copyOf(latenciesWithWall, n);
        return summarize(label, onlyLat, wallNs);
    }

    private long percentile(long[] sorted, double pct) {
        int idx = Math.min(sorted.length - 1, Math.max(0, (int) Math.ceil(pct * sorted.length) - 1));
        return sorted[idx];
    }
}
