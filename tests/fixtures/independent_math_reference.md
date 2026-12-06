# Independent Mathematical Verification Fixtures

These analytical test cases are verified independently of BondX code:

1. **Par Bond Parity:**
   - Face $F = 1000$, Coupon $c = 8\%$ semiannual, `30/360 US`, settlement on coupon date, $y = 8\%$.
   - Exact Clean = Dirty = `1000.000000`, Accrued = `0.000000`.

2. **Closed-Form Annuity Discount Bond:**
   - $F = 1000$, $c = 6\%$ semiannual ($C = 30$), $N = 10$ periods, $y = 8\%$ ($r = 0.04$).
   - $P = 30 \cdot \frac{1 - 1.04^{-10}}{0.04} + 1000 \cdot 1.04^{-10} = 243.326873 + 675.564169 = 918.891042$.

3. **Zero-Coupon Bond Duration & Convexity:**
   - $F = 1000$, 5-year maturity, semiannual compounding at $y = 8\%$ ($m=2, r=0.04, t=10$).
   - Macaulay Duration = $5.000000$ years.
   - Modified Duration = $5 / 1.04 = 4.807692$ years.
   - Convexity = $\frac{10 \times 11}{4 \times 1.04^2} = \frac{110}{4.3264} = 25.425296\text{ years}^2$.

4. **Unit Price Elasticity Revenue Invariance:**
   - Under $Q(P) = Q_0 (P/P_0)^{-1}$, total notional revenue $P \cdot Q(P) = P_0 \cdot Q_0$ is invariant ($0\%$ change) across all positive price shocks.
